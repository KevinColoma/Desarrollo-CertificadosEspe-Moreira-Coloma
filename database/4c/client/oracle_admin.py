"""Archivo: oracle_admin.py. Modulo certificados.
Cliente administrativo bifasico: SELECT/correlacion viva antes de generar secretos.
Solo gestiona RO/REG; sin ejecucion al importar ni autorizaciones heredadas.
"""
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
import os
import re
import secrets
import selectors
import string
import subprocess
import threading
import time

from channel_preflight import (
    CLOSED, COMMAND, TARGETS, ClientError, correlate, one, positive, require,
    validate_snapshot,
)

SETTINGS = """WHENEVER OSERROR EXIT FAILURE ROLLBACK
WHENEVER SQLERROR EXIT FAILURE ROLLBACK
SET DEFINE OFF
SET VERIFY OFF
SET ECHO OFF
SET FEEDBACK OFF
SET HEADING OFF
SET PAGESIZE 0
SET LINESIZE 1000
SET AUTOCOMMIT OFF
"""
SNAPSHOT = """SELECT 'CONTEXT|'||SYS_CONTEXT('USERENV','SESSION_USER')||'|'||SYS_CONTEXT('USERENV','CURRENT_SCHEMA')
 ||'|'||SYS_CONTEXT('USERENV','ISDBA')||'|'||SYS_CONTEXT('USERENV','AUTHENTICATION_METHOD')
 ||'|'||NVL(SYS_CONTEXT('USERENV','NETWORK_PROTOCOL'),'NULL')||'|'||SYS_CONTEXT('USERENV','DB_UNIQUE_NAME')
 ||'|'||SYS_CONTEXT('USERENV','CON_NAME')||'|'||SYS_CONTEXT('USERENV','CON_ID')
 ||'|'||CASE WHEN SYS_CONTEXT('USERENV','PROXY_USER') IS NULL THEN 'NO_PROXY'
 ELSE 'PROXY_PRESENT' END FROM DUAL;
SELECT 'PDB|'||CON_ID||'|'||DBID||'|'||RAWTOHEX(GUID)||'|'||OPEN_MODE
 FROM V$PDBS WHERE NAME='SIGI4C';
SELECT 'PROCESS_MAP|'||s.SID||'|'||s.SERIAL#||'|'||s.CON_ID||'|'||s.PROCESS||'|'||s.PORT
 ||'|'||s.SERVER||'|'||p.SPID||'|'||NVL(p.STID,'NULL')||'|'||p.EXECUTION_TYPE
 FROM V$SESSION s JOIN V$PROCESS p ON p.ADDR=s.PADDR
 WHERE s.SID=TO_NUMBER(SYS_CONTEXT('USERENV','SID')) AND s.CON_ID=4;
SELECT 'CONNECT_INFO|'||ci.SID||'|'||ci.SERIAL#||'|'||ci.AUTHENTICATION_TYPE
 ||'|'||REPLACE(REPLACE(ci.NETWORK_SERVICE_BANNER,CHR(10),' '),CHR(13),' ')
 ||'|'||ci.CLIENT_OCI_LIBRARY||'|'||ci.CLIENT_DRIVER
 FROM V$SESSION_CONNECT_INFO ci JOIN V$SESSION s ON s.SID=ci.SID AND s.SERIAL#=ci.SERIAL#
 WHERE s.SID=TO_NUMBER(SYS_CONTEXT('USERENV','SID')) AND s.CON_ID=4;
SELECT 'ACCOUNT|'||USERNAME||'|'||ACCOUNT_STATUS||'|'||AUTHENTICATION_TYPE
 FROM DBA_USERS WHERE COMMON='NO'
 AND USERNAME IN ('SIGI4C_RO','SIGI4C_REG','SIGI4C_OWNER','SIGI4C_IDENTITY') ORDER BY USERNAME;
SELECT 'LAB_SESSIONS|'||COUNT(*) FROM V$SESSION WHERE CON_ID=4
 AND USERNAME IN ('SIGI4C_RO','SIGI4C_REG','SIGI4C_OWNER','SIGI4C_IDENTITY');
SELECT 'OWN_TRACE|'||SQL_TRACE||'|'||SQL_TRACE_WAITS||'|'||SQL_TRACE_BINDS
 FROM V$SESSION WHERE SID=TO_NUMBER(SYS_CONTEXT('USERENV','SID'));
SELECT 'PARAMETER|'||NAME||'|'||CASE WHEN NAME='event' THEN
 CASE WHEN VALUE IS NULL THEN 'UNSET' ELSE 'CONFIGURED' END ELSE NVL(VALUE,'NULL') END
 FROM V$PARAMETER WHERE NAME IN ('sql_trace','event') ORDER BY NAME;
SELECT 'AUDIT_POLICY|'||POLICY_NAME||'|'||ENABLED_OPTION||'|'||ENTITY_NAME
 FROM AUDIT_UNIFIED_ENABLED_POLICIES WHERE POLICY_NAME='ORA_SECURECONFIG'
 AND ENTITY_NAME='ALL USERS';
SELECT 'AUDIT_ACTION|'||AUDIT_OPTION||'|'||AUDIT_CONDITION||'|'||ORACLE_SUPPLIED
 FROM AUDIT_UNIFIED_POLICIES WHERE POLICY_NAME='ORA_SECURECONFIG'
 AND AUDIT_OPTION='ALTER USER' AND ORACLE_SUPPLIED='YES';
"""


def validate_password(value):
    # Politica de 25 bytes reutilizada del cliente diagnosticado.
    require(isinstance(value, str) and bool(re.fullmatch(r"[A-Za-z][A-Za-z0-9]{24}", value)),
            "PASSWORD")
    require(any(c in string.ascii_uppercase for c in value)
            and any(c in string.ascii_lowercase for c in value)
            and any(c in string.digits for c in value), "PASSWORD")


def password():
    while True:
        value = secrets.choice(string.ascii_letters) + "".join(
            secrets.choice(string.ascii_letters + string.digits) for _ in range(24))
        if any(c.isupper() for c in value) and any(c.islower() for c in value) and any(c.isdigit() for c in value):
            validate_password(value)
            return value


@dataclass(frozen=True)
class Approval:
    reference: str
    phase: str
    active_until: datetime
    close_until: datetime
    accounts: frozenset
    audit_risk_accepted: bool = False
    tcp_lab_accepted: bool = False
    cleanup_reconnect: bool = False

    def check(self, cleanup=False):
        require(bool(self.reference.strip()) and self.phase in ("B", "C", "D"), "AUTHORIZATION")
        require(self.accounts in (frozenset(("SIGI4C_RO",)), frozenset(("SIGI4C_REG",)), TARGETS),
                "SCOPE")
        required = {"B": frozenset(("SIGI4C_RO",)), "C": frozenset(("SIGI4C_REG",)), "D": TARGETS}
        require(self.accounts == required[self.phase], "SCOPE")
        require(self.audit_risk_accepted and self.tcp_lab_accepted, "AUTHORIZATION")
        require(self.active_until.tzinfo is not None and self.close_until.tzinfo is not None
                and self.active_until <= self.close_until, "AUTHORIZATION")
        require(datetime.now(timezone.utc) < (self.close_until if cleanup else self.active_until),
                "EXPIRED")


class PrivateSqlPlus:
    """Proceso persistente; nunca registra entrada, salida bruta o excepciones privadas."""
    def __init__(self):
        self.process = None
        self.usable = False
        self.sequence = 0
        self.uncertain = False
        self.lock = threading.Lock()

    def open(self):
        require(self.process is None, "PROTOCOL")
        failed = False
        try:
            self.process = subprocess.Popen(COMMAND, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                            stderr=subprocess.PIPE, bufsize=0, close_fds=True)
            for stream in (self.process.stdin, self.process.stdout, self.process.stderr):
                os.set_blocking(stream.fileno(), False)
            self.usable = True
        except (OSError, ValueError):
            failed = True
        if failed:
            raise ClientError("IO")
        self.exchange(SETTINGS, expected=[])

    def exchange(self, sql, expected=None, timeout=15, mutation=False):
        require(self.usable and self.process is not None and self.process.poll() is None, "CLOSED")
        require(isinstance(sql, str) and sql.isascii(), "PROTOCOL")
        require(self.lock.acquire(blocking=False), "CONCURRENT")
        failure = None
        interrupted = None
        result = None
        self.sequence += 1
        marker = "FRAME|" + str(self.sequence)
        packet = (sql + "\nSELECT '" + marker + "' FROM DUAL;\n").encode("ascii")
        # Nunca se conserva packet, entrada o salida en campos/evidencias del objeto.
        buffers = {"out": bytearray(), "err": bytearray()}
        lines = []
        sent = 0
        deadline = time.monotonic() + timeout
        try:
            with selectors.DefaultSelector() as selector:
                selector.register(self.process.stdin, selectors.EVENT_WRITE, "in")
                selector.register(self.process.stdout, selectors.EVENT_READ, "out")
                selector.register(self.process.stderr, selectors.EVENT_READ, "err")
                done = False
                while not done:
                    remaining = deadline - time.monotonic()
                    if remaining <= 0:
                        raise ClientError("TIMEOUT")
                    ready = selector.select(remaining)
                    if not ready:
                        raise ClientError("TIMEOUT")
                    for key, _ in ready:
                        if key.data == "in":
                            size = os.write(key.fd, packet[sent:sent + 4096])
                            require(size > 0, "IO")
                            sent += size
                            if sent == len(packet):
                                selector.unregister(self.process.stdin)
                            continue
                        data = os.read(key.fd, 4096)
                        if not data:
                            selector.unregister(key.fileobj)
                            if key.data == "out":
                                raise ClientError("EOF")
                            continue
                        require(key.data != "err", "OUTPUT")
                        buffers["out"].extend(data)
                        require(len(buffers["out"]) + sum(len(x) for x in lines) < 65536, "OUTPUT")
                        while b"\n" in buffers["out"]:
                            line, _, rest = buffers["out"].partition(b"\n")
                            buffers["out"] = bytearray(rest)
                            text = line.decode("ascii").strip()
                            if not text:
                                continue
                            diagnostic = re.search(r"\b(?:ORA|SP2|PLS|TNS|LRM)-[0-9]+", text)
                            if diagnostic is not None:
                                code = diagnostic[0]
                                require(code not in ("ORA-03113", "ORA-03114", "ORA-03135", "ORA-01012")
                                        and not code.startswith("TNS-"), "UNCERTAIN")
                                raise ClientError("SQL")
                            if text == marker:
                                require(sent == len(packet) and not buffers["out"].strip(), "PROTOCOL")
                                done = True
                                break
                            lines.append(text)
                require(expected is None or lines == expected, "OUTPUT")
                result = "\n".join(lines)
        except ClientError as error:
            failure = error.code
        except (OSError, ValueError, UnicodeError):
            failure = "IO"
        except BaseException as error:
            interrupted = error
            self.usable = False
            self.uncertain |= mutation and sent > 0
        finally:
            self.lock.release()
        if interrupted is not None:
            raise interrupted
        if failure is not None:
            self.usable = False
            self.uncertain |= mutation and failure != "SQL"
            raise ClientError(failure)
        return result

    def close(self):
        if self.process is None:
            return True
        clean = False
        try:
            if self.process.poll() is None:
                os.write(self.process.stdin.fileno(), b"EXIT SUCCESS ROLLBACK\n")
            clean = self.process.wait(timeout=5) == 0
        except (OSError, subprocess.TimeoutExpired):
            # Detener el CLI propio NO acredita cancelacion de la llamada Oracle.
            self.uncertain = True
            try:
                self.process.terminate()
                self.process.wait(timeout=5)
            except (OSError, subprocess.TimeoutExpired):
                pass
        finally:
            self.usable = False
            for stream in (self.process.stdin, self.process.stdout, self.process.stderr):
                stream.close()
        return clean


class DockerInspector:
    """Solo metadatos con usuario oracle. No eleva privilegios ni lee pipes/memoria."""
    base = ("docker", "--host", "unix:///var/run/docker.sock", "exec",
            "--user", "oracle", "--workdir", "/tmp", "tesis-oracle-xe")

    def run(self, script, *args):
        failed = False
        try:
            response = subprocess.run(
                self.base + ("/bin/bash", "--noprofile", "--norc", "-c", script, "inspect") + args,
                stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=10, encoding="ascii")
            failed = response.returncode != 0 or bool(response.stderr)
        except (OSError, UnicodeError, subprocess.TimeoutExpired):
            failed = True
        if failed:
            raise ClientError("DESCRIPTORS")
        return response.stdout

    def startup(self):
        script = """set -euo pipefail
f=/opt/oracle/product/21c/dbhomeXE/sqlplus/admin/glogin.sql
[[ -r "$f" ]]
awk '/^[[:space:]]*$/ || /^[[:space:]]*--/ {next} {n++} END {exit n!=0}' "$f"
[[ ! -e /tmp/login.sql && ! -e /opt/oracle/login.sql ]]
printf 'STARTUP_OK\\n'
"""
        require(self.run(script).strip() == "STARTUP_OK", "STARTUP")

    def inspect(self, client, server):
        positive(str(client))
        positive(str(server))
        script = Path(__file__).with_name("inspect_processes.sh").read_text()
        return self.run(script, str(client), str(server))


@dataclass
class Outcome:
    restored: bool = False
    zero_sessions: bool = False
    client_closed: bool = False
    completion_uncertain: bool = False
    recovery_connection_used: bool = False
    error: str | None = None
    events: list = field(default_factory=list)
    sessions: list = field(default_factory=list)
    step: str = "PREFLIGHT"
    failed_step: str | None = None


class AdminClient:
    """Misma sesion viva entre acreditacion y DDL; maximo una reconexion de restitucion."""
    def __init__(self, approval, transport_factory=PrivateSqlPlus, inspector=None, password_factory=password):
        self.approval = approval
        self.transport_factory = transport_factory
        self.inspector = inspector if inspector is not None else DockerInspector()
        self.password_factory = password_factory
        self.transport = None
        self.anchor = None
        self.expected = dict(CLOSED)
        self.dirty = set()
        self._credentials = {}
        self._probed = set()
        self.outcome = Outcome()
        self.finished = False
        self.channel_failed = False

    def open(self):
        self.approval.check()
        self.inspector.startup()
        self.transport = self.transport_factory()
        self.transport.open()
        self.attest()
        return self

    def attest(self, cleanup=False):
        failure = None
        result = None
        try:
            result = self._attest(cleanup)
        except ClientError as error:
            failure = error.code
        except Exception:
            failure = "PRIVATE_FAILURE"
        if failure is not None:
            self.channel_failed = True
            raise ClientError(failure)
        self.channel_failed = False
        return result

    def _attest(self, cleanup=False):
        self.approval.check(cleanup)
        require(self.transport is not None and self.transport.usable, "CLOSED")
        samples = []
        for _ in range(2):
            text = self.transport.exchange(SNAPSHOT)
            m = validate_snapshot(text, self.expected, zero_sessions=not cleanup)
            require(len(m) == 9, "PROCESS")
            metadata = self.inspector.inspect(positive(m[3]), positive(m[6]))
            samples.append(correlate(text, metadata, self.expected, zero_sessions=not cleanup))
        # Una consulta posterior a ambas inspecciones confirma la misma sesion viva.
        final = self.transport.exchange(SNAPSHOT)
        m = validate_snapshot(final, self.expected, zero_sessions=not cleanup)
        require(len(m) == 9 and [str(samples[0].sid), str(samples[0].serial),
                str(samples[0].client_pid), str(samples[0].server_pid)] == [m[0], m[1], m[3], m[6]],
                "SESSION_CHANGED")
        require(samples[0] == samples[1], "SESSION_CHANGED")
        require(correlate(final, metadata, self.expected, zero_sessions=not cleanup) == samples[0],
                "SESSION_CHANGED")
        require(self.anchor is None or self.anchor == samples[0], "SESSION_CHANGED")
        self.anchor = samples[0]
        if self.anchor not in self.outcome.sessions:
            self.outcome.sessions.append(self.anchor)
        self.approval.check(cleanup)
        self.outcome.events.append("ATTESTED")
        return self.anchor

    def _ddl(self, account, clause, cleanup=False):
        require(account in self.approval.accounts and account in TARGETS, "SCOPE")
        require(clause in ("ACCOUNT UNLOCK", "NO AUTHENTICATION ACCOUNT LOCK")
                or re.fullmatch(r'IDENTIFIED BY "[A-Za-z][A-Za-z0-9]{24}" ACCOUNT LOCK', clause),
                "SCOPE")
        step = "RESTORE" if cleanup else ("CONVERT" if clause.startswith("IDENTIFIED BY") else "UNLOCK")
        self.outcome.step = account + ":" + step
        anchor = self.attest(cleanup)
        state = self.expected[account]
        account_guard = f"USERNAME='{account}' AND COMMON='NO'"
        if state is not None:
            account_guard += f" AND ACCOUNT_STATUS='{state[0]}' AND AUTHENTICATION_TYPE='{state[1]}'"
        # La guarda Oracle conserva SID/SERIAL#/PID en el mismo proceso ya acreditado.
        guard = f"""SELECT CASE WHEN SYS_CONTEXT('USERENV','SESSION_USER')='SYS'
 AND SYS_CONTEXT('USERENV','CURRENT_SCHEMA')='SYS' AND SYS_CONTEXT('USERENV','ISDBA')='TRUE'
 AND SYS_CONTEXT('USERENV','AUTHENTICATION_METHOD')='OS'
 AND SYS_CONTEXT('USERENV','CON_NAME')='SIGI4C' AND SYS_CONTEXT('USERENV','CON_ID')='4'
 AND SYS_CONTEXT('USERENV','DB_UNIQUE_NAME')='XE' AND SYS_CONTEXT('USERENV','PROXY_USER') IS NULL
 AND EXISTS (SELECT 1 FROM V$SESSION s JOIN V$PROCESS p ON p.ADDR=s.PADDR
 WHERE s.SID=TO_NUMBER(SYS_CONTEXT('USERENV','SID')) AND s.SID={anchor.sid}
 AND s.SERIAL#={anchor.serial} AND s.PROCESS='{anchor.client_pid}' AND p.SPID='{anchor.server_pid}')
 AND EXISTS (SELECT 1 FROM V$PDBS WHERE CON_ID=4 AND DBID=1920191437
 AND RAWTOHEX(GUID)='61A7589F43EB011FE063020013ACF074' AND OPEN_MODE='READ WRITE')
 AND EXISTS (SELECT 1 FROM DBA_USERS WHERE {account_guard})
 THEN 'DDL_GUARD' ELSE TO_CHAR(1/0) END FROM DUAL;
"""
        self.approval.check(cleanup)
        self.dirty.add(account)  # Incluso si se pierde el acuse posterior al DDL.
        self.transport.exchange(guard + f'ALTER USER "{account}" {clause} CONTAINER=CURRENT;\n',
                                expected=["DDL_GUARD"], mutation=True)

    def provision(self, account):
        self.approval.check()
        require(account in self.approval.accounts and account in TARGETS
                and account not in self._credentials and account not in self.dirty
                and self.expected[account] == CLOSED[account], "SCOPE")
        self.attest()
        self.approval.check()
        failure = False
        value = None
        try:
            value = self.password_factory()  # Solo despues de acreditacion viva.
        except Exception:
            failure = True
        if failure:
            raise ClientError("PASSWORD")
        validate_password(value)
        require(value not in self._credentials.values(), "PASSWORD")
        self._ddl(account, f'IDENTIFIED BY "{value}" ACCOUNT LOCK')
        self.expected[account] = ("LOCKED", "PASSWORD")
        self.attest()
        self.outcome.events.append(account + ":LOCKED_PASSWORD")
        self._ddl(account, "ACCOUNT UNLOCK")
        self.expected[account] = ("OPEN", "PASSWORD")
        self.attest()
        self._credentials[account] = value
        self.outcome.events.append(account + ":OPEN_PASSWORD")

    def consume_once(self, consumer):
        """El consumidor debe cerrar sus conexiones/pools en exito y error."""
        self.approval.check()
        require(set(self._credentials) == set(self.approval.accounts) and not self._probed, "SCOPE")
        self.attest()
        self._probed.update(self._credentials)
        self.outcome.step = "CONSUMER_" + self.approval.phase
        failure = None
        result = None
        try:
            result = consumer(dict(self._credentials))
        except Exception:
            failure = "PROBE"  # Nunca conservar str/cause de errores JDBC/HTTP privados.
        if failure is not None:
            raise ClientError(failure)
        require(result is True or isinstance(result, dict) and result.get("success") is True, "PROBE")
        self.approval.check()
        self.attest()  # Debe haber cerrado todos los consumidores antes de volver.
        return result

    def finish(self):
        if self.finished:
            return self.outcome
        self.finished = True
        failure = None
        try:
            if self.dirty:
                self.approval.check(cleanup=True)
                self.expected.update({account: None for account in self.dirty})
                if not self.transport.usable or self.channel_failed:
                    self.outcome.completion_uncertain |= self.transport.uncertain
                    self.transport.close()
                    require(self.approval.cleanup_reconnect, "RECOVERY")
                    self.inspector.startup()
                    self.transport = self.transport_factory()
                    self.anchor = None
                    self.outcome.recovery_connection_used = True
                    self.transport.open()
                for account in sorted(self.dirty):
                    self._ddl(account, "NO AUTHENTICATION ACCOUNT LOCK", cleanup=True)
                    self.expected[account] = CLOSED[account]
                    self.attest(cleanup=True)
                    self.outcome.events.append(account + ":RESTORED")
                self.dirty.clear()
            if self.transport is not None and self.transport.usable:
                self.expected = dict(CLOSED)
                self.attest(cleanup=True)
                text = self.transport.exchange(SNAPSHOT)
                validate_snapshot(text, CLOSED, zero_sessions=True)
                self.outcome.zero_sessions = True
                self.outcome.restored = True
        except Exception:
            failure = "RECOVERY"
        finally:
            self._credentials.clear()
            if self.transport is not None:
                self.outcome.completion_uncertain |= self.transport.uncertain
                self.outcome.client_closed = self.transport.close()
                self.outcome.completion_uncertain |= self.transport.uncertain
        if self.outcome.completion_uncertain:
            failure = "UNCERTAIN"  # Estado observado no prueba que termino la llamada perdida.
        if not self.outcome.client_closed:
            failure = failure or "CLOSED"
        self.outcome.error = failure
        return self.outcome

    def __enter__(self):
        failure = None
        try:
            return self.open()
        except ClientError as error:
            failure = error.code
        except Exception:
            failure = "PRIVATE_FAILURE"
        except BaseException:
            self.outcome.failed_step = self.outcome.step
            self.finish()
            raise
        self.outcome.failed_step = self.outcome.step
        self.finish()
        raise ClientError(failure)

    def __exit__(self, kind, error, traceback):
        if kind is not None:
            self.outcome.failed_step = self.outcome.step
        outcome = self.finish()
        if kind is None and outcome.error is not None:
            raise ClientError(outcome.error)
        return False


if __name__ == "__main__":
    print("Sin ejecucion operativa: se requiere autorizacion nueva y llamador explicito.")
