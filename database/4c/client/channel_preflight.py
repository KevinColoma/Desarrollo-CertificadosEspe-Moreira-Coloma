"""Archivo: channel_preflight.py. Modulo certificados.
Reutiliza la correlacion de procesos/pipes del diagnostico, ahora con estado vivo.
No abre conexiones ni convierte una evidencia archivada en permiso operativo.
"""
from dataclasses import dataclass
import re

HOME = "/opt/oracle/product/21c/dbhomeXE"
COMMAND = (
    "docker", "--host", "unix:///var/run/docker.sock", "exec", "-i",
    "--user", "oracle", "--workdir", "/tmp", "tesis-oracle-xe", "env", "-i",
    "ORACLE_HOME=" + HOME, "ORACLE_SID=XE", "ORACLE_PDB_SID=SIGI4C",
    "HOME=/opt/oracle", "PATH=" + HOME + "/bin:/usr/bin:/bin",
    "LD_LIBRARY_PATH=" + HOME + "/lib", "LANG=C.UTF-8",
    HOME + "/bin/sqlplus", "-L", "-S", "/ as sysdba",
)
BANNER = "Oracle Bequeath NT Protocol Adapter for Linux: Version 21.0.0.0.0 - Production"
CLOSED = {"SIGI4C_RO": ("LOCKED", "NONE"), "SIGI4C_REG": ("LOCKED", "NONE"),
          "SIGI4C_OWNER": ("LOCKED", "PASSWORD"), "SIGI4C_IDENTITY": ("LOCKED", "NONE")}
TARGETS = frozenset(("SIGI4C_RO", "SIGI4C_REG"))
CODES = frozenset((
    "PROTOCOL", "IDENTITY", "PDB", "TRACE", "AUDIT", "ACCOUNTS", "SESSIONS",
    "PROCESS", "DESCRIPTORS", "PIPES", "NAMESPACE", "SESSION_CHANGED",
    "AUTHORIZATION", "EXPIRED", "SCOPE", "PASSWORD", "IO", "TIMEOUT", "EOF",
    "SQL", "OUTPUT", "CONCURRENT", "CLOSED", "RECOVERY", "UNCERTAIN", "PROBE",
    "STARTUP", "PRIVATE_FAILURE",
))


class ClientError(Exception):
    def __init__(self, code):
        self.code = code if code in CODES else "PRIVATE_FAILURE"
        super().__init__(self.code)


def require(condition, code):
    if not condition:
        raise ClientError(code)


def records(text, prefix):
    return [line.split("|")[1:] for line in text.splitlines() if line.startswith(prefix + "|")]


def one(text, prefix):
    values = records(text, prefix)
    require(len(values) == 1, "PROTOCOL")
    return values[0]


def positive(value):
    require(bool(re.fullmatch(r"[1-9][0-9]*", value)), "PROTOCOL")
    return int(value)


@dataclass(frozen=True)
class Correlation:
    sid: int
    serial: int
    client_pid: int
    server_pid: int
    client_start: int
    server_start: int
    client_to_server: str
    server_to_client: str
    pid_namespace: str
    net_namespace: str


def validate_snapshot(text, expected_accounts, zero_sessions=True):
    allowed = {"CONTEXT", "PDB", "PROCESS_MAP", "CONNECT_INFO", "ACCOUNT", "LAB_SESSIONS",
               "OWN_TRACE", "PARAMETER", "AUDIT_POLICY", "AUDIT_ACTION"}
    require(all(line.split("|")[0] in allowed for line in text.splitlines()), "OUTPUT")
    context = one(text, "CONTEXT")
    require(len(context) == 9 and context[:4] == ["SYS", "SYS", "TRUE", "OS"]
            and context[4] in ("NULL", "beq")
            and context[5:] == ["XE", "SIGI4C", "4", "NO_PROXY"],
            "IDENTITY")
    require(one(text, "PDB") == ["4", "1920191437", "61A7589F43EB011FE063020013ACF074",
                                 "READ WRITE"], "PDB")
    require(one(text, "OWN_TRACE") == ["DISABLED", "FALSE", "FALSE"], "TRACE")
    require(sorted(records(text, "PARAMETER")) == [["event", "UNSET"], ["sql_trace", "FALSE"]],
            "TRACE")
    require(records(text, "AUDIT_POLICY") == [["ORA_SECURECONFIG", "BY USER", "ALL USERS"]]
            and records(text, "AUDIT_ACTION") == [["ALTER USER", "NONE", "YES"]], "AUDIT")
    accounts = records(text, "ACCOUNT")
    require(len(accounts) == 4 and all(len(a) == 3 for a in accounts), "ACCOUNTS")
    actual = {a[0]: tuple(a[1:]) for a in accounts}
    require(set(actual) == set(CLOSED) == set(expected_accounts), "ACCOUNTS")
    for user, state in expected_accounts.items():
        # None se admite solo para cuentas objeto de restitucion ya autorizada.
        require(state is None and user in TARGETS or actual[user] == state, "ACCOUNTS")
    count = one(text, "LAB_SESSIONS")
    require(len(count) == 1 and count[0].isdigit(), "SESSIONS")
    require(not zero_sessions or count == ["0"], "SESSIONS")
    return one(text, "PROCESS_MAP")


def correlate(text, process_text, expected_accounts, zero_sessions=True):
    m = validate_snapshot(text, expected_accounts, zero_sessions)
    require(len(m) == 9, "PROCESS")
    sid, serial, conid, client, port, dedicated, server, stid, execution = m
    require(conid == "4" and port == "0" and dedicated == "DEDICATED"
            and execution == "PROCESS" and server == stid and client != server, "PROCESS")
    for number in (sid, serial, client, server):
        positive(number)
    banners = records(text, "CONNECT_INFO")
    require(bool(banners) and all(len(b) == 6 and b[:3] == [sid, serial, "INTERNAL"]
            and b[4:] == ["Home-based", "SQL*PLUS"] for b in banners), "PROCESS")
    require(sum(b[3] == BANNER for b in banners) == 1, "PROCESS")
    allowed = {"PID_BEGIN", "PID_END", "EXE", "STATUS", "START_TICKS", "NAMESPACE",
               "FD", "FD_SUMMARY"}
    require(all(line.split("|")[0] in allowed for line in process_text.splitlines()),
            "DESCRIPTORS")
    require(not re.search(r"(?:^|\|)(?:UNREADABLE|NEED_ROOT|PROCESS_MISSING|SOCKET_TABLE_UNREADABLE)(?:$|\|)",
                          process_text, re.M), "DESCRIPTORS")
    require(not records(process_text, "INET_SOCKET") and not records(process_text, "UNIX_SOCKET"),
            "DESCRIPTORS")
    require(sorted(records(process_text, "PID_BEGIN")) == sorted([[client], [server]])
            and sorted(records(process_text, "PID_END")) == sorted([[client], [server]]), "PROCESS")
    require(sorted(records(process_text, "EXE")) == sorted([
        [client, HOME + "/bin/sqlplus"], [server, HOME + "/bin/oracle"]]), "PROCESS")
    statuses = records(process_text, "STATUS")

    def status(pid, key):
        values = [row[1][len(key) + 1:].strip() for row in statuses
                  if len(row) == 2 and row[0] == pid and row[1].startswith(key + ":")]
        require(len(values) == 1, "PROCESS")
        return values[0]

    require(status(server, "PPid") == client, "PROCESS")
    for pid in (client, server):
        require(status(pid, "Uid").split() == ["54321"] * 4 and status(pid, "NSpid") == pid,
                "PROCESS")
    starts = records(process_text, "START_TICKS")
    require(len(starts) == 2 and all(len(s) == 2 for s in starts), "PROCESS")
    start_map = {s[0]: positive(s[1]) for s in starts}
    require(set(start_map) == {client, server} and start_map[server] >= start_map[client], "PROCESS")
    namespaces = records(process_text, "NAMESPACE")
    require(len(namespaces) == 4 and all(len(n) == 3 for n in namespaces), "NAMESPACE")
    ns = {}
    for kind in ("pid", "net"):
        values = [n for n in namespaces if n[1] == kind]
        require(len(values) == 2 and {v[0] for v in values} == {client, server}
                and values[0][2] == values[1][2]
                and re.fullmatch(kind + r":\[[0-9]+\]", values[0][2]), "NAMESPACE")
        ns[kind] = values[0][2]
    fds = records(process_text, "FD")
    require(all(len(f) == 5 and f[0] in (client, server) and f[1].isdigit()
                and f[2] == "PIPE" and f[3].isdigit() and re.fullmatch("[0-7]+", f[4])
                for f in fds), "DESCRIPTORS")
    require(len({(f[0], f[1]) for f in fds}) == len(fds), "DESCRIPTORS")
    summaries = records(process_text, "FD_SUMMARY")
    require(len(summaries) == 2 and all(len(s) == 3 for s in summaries)
            and {s[0] for s in summaries} == {client, server}, "DESCRIPTORS")
    for s in summaries:
        require(s[1].startswith("total=") and s[2] == "unreadable=0", "DESCRIPTORS")
        require(positive(s[1][6:]) >= sum(f[0] == s[0] for f in fds), "DESCRIPTORS")
    pipes = {}
    for pid in (client, server):
        own = [f for f in fds if f[0] == pid]
        pipes[pid] = {f[3]: int(f[4], 8) & 3 for f in own}
        require(len(pipes[pid]) == len(own) and all(x in (0, 1) for x in pipes[pid].values()),
                "PIPES")
    shared = set(pipes[client]) & set(pipes[server])
    require(len(shared) == 2, "PIPES")
    forward = [i for i in shared if (pipes[client][i], pipes[server][i]) == (1, 0)]
    backward = [i for i in shared if (pipes[client][i], pipes[server][i]) == (0, 1)]
    require(len(forward) == len(backward) == 1, "PIPES")
    return Correlation(int(sid), int(serial), int(client), int(server),
                       start_map[client], start_map[server], forward[0], backward[0],
                       ns["pid"], ns["net"])
