"""Archivo: test_oracle_admin.py. Modulo certificados.
Pruebas offline con SQL*Plus doble como proceso real y metadatos sinteticos.
Prohibe Docker/Oracle y usa exclusivamente valores de prueba, no credenciales operativas.
"""
from datetime import datetime, timedelta, timezone
import contextlib
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import signal
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import oracle_admin as a
import channel_preflight as c
import read_only_journey as journey

REAL_POPEN = subprocess.Popen
FIXTURE = Path(__file__).parent / "fixtures/processes.txt"
FAKE = Path(__file__).with_name("fake_sqlplus.py")
# Muestra determinista exclusivamente de pruebas; nunca se utiliza contra Oracle.
TEST_VALUE = "A" + "a0" * 12
TEST_VALUE_2 = "B" + "b1" * 12


def approval(phase="B", **changes):
    now = datetime.now(timezone.utc)
    values = dict(reference="OFFLINE_TEST_NOT_AN_OPERATIONAL_APPROVAL", phase=phase,
                  active_until=now + timedelta(minutes=5), close_until=now + timedelta(minutes=7),
                  accounts={"B": frozenset(("SIGI4C_RO",)), "C": frozenset(("SIGI4C_REG",)),
                            "D": c.TARGETS}[phase],
                  audit_risk_accepted=True, tcp_lab_accepted=True, cleanup_reconnect=True)
    values.update(changes)
    return a.Approval(**values)


class Inspector:
    def __init__(self, change=None, at=1):
        self.calls = 0
        self.change = change
        self.at = at
        self.started = False

    def startup(self):
        self.started = True

    def inspect(self, client, server):
        if (client, server) != (2176, 2182):
            raise c.ClientError("PROCESS")
        self.calls += 1
        text = FIXTURE.read_text()
        if self.change is not None and self.calls >= self.at:
            return self.change(text)
        return text


class IntegrationTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory(prefix="sigi4c-offline-")
        self.addCleanup(self.directory.cleanup)
        self.state_path = Path(self.directory.name) / "fake-states.json"
        self.mode = "normal"
        self.commands = []
        self.processes = []
        self.factory_calls = 0

        def popen(command, **kwargs):
            self.assertEqual(tuple(command), c.COMMAND)
            self.assertTrue(all(TEST_VALUE not in v and TEST_VALUE_2 not in v for v in command))
            self.commands.append(tuple(command))
            process = REAL_POPEN([sys.executable, "-B", str(FAKE), str(self.state_path), self.mode],
                                 **kwargs)
            self.processes.append(process)
            return process

        self.mock_process = patch.object(a.subprocess, "Popen", popen)
        self.mock_process.start()
        self.addCleanup(self.mock_process.stop)
        self.addCleanup(self.no_orphans)
        # Cualquier llamada accidental al inspector Docker queda prohibida en estas pruebas.
        run = patch.object(a.subprocess, "run", side_effect=AssertionError("LIVE_DOCKER_FORBIDDEN"))
        run.start()
        self.addCleanup(run.stop)

    def no_orphans(self):
        for process in self.processes:
            if process.poll() is None:
                process.terminate()
                process.wait(timeout=3)
            for stream in (process.stdin, process.stdout, process.stderr):
                if not stream.closed:
                    stream.close()

    def state(self):
        return json.loads(self.state_path.read_text())

    def factory(self):
        self.factory_calls += 1
        return TEST_VALUE if self.factory_calls == 1 else TEST_VALUE_2

    def client(self, **kwargs):
        return a.AdminClient(kwargs.pop("approval", approval()), inspector=kwargs.pop("inspector", Inspector()),
                             password_factory=kwargs.pop("password_factory", self.factory), **kwargs)

    def assert_closed(self, client):
        result = client.finish()
        self.assertTrue(result.restored and result.zero_sessions and result.client_closed)
        self.assertEqual(self.state()["accounts"],
                         {k: list(v) for k, v in c.CLOSED.items()})
        self.assertEqual(client._credentials, {})
        self.assertFalse(any(p.poll() is None for p in self.processes))
        self.assertNotIn(TEST_VALUE, self.state_path.read_text())
        return result

    def test_complete_two_phase_protocol_over_actual_os_pipes(self):
        inspector = Inspector()
        client = self.client(inspector=inspector)
        def generate():
            self.assertGreaterEqual(inspector.calls, 4)
            self.assertGreaterEqual(self.state()["snapshots"], 6)
            self.assertFalse(any("CONVERT" in e for e in self.state()["events"]))
            return self.factory()
        client.password_factory = generate
        with client:
            self.assertEqual(self.factory_calls, 0)
            client.provision("SIGI4C_RO")
            self.assertEqual(self.factory_calls, 1)
            self.assertEqual(self.state()["accounts"]["SIGI4C_RO"], ["OPEN", "PASSWORD"])
            value = client.consume_once(lambda credentials: credentials["SIGI4C_RO"] == TEST_VALUE)
            self.assertTrue(value)
        self.assert_closed(client)
        events = self.state()["events"]
        self.assertEqual([e for e in events if "SIGI4C_RO:" in e],
                         ["SIGI4C_RO:CONVERT", "SIGI4C_RO:UNLOCK", "SIGI4C_RO:RESTORE"])
        self.assertEqual(len(self.commands), 1)
        self.assertLess(client.outcome.events.index("SIGI4C_RO:LOCKED_PASSWORD"),
                        client.outcome.events.index("SIGI4C_RO:OPEN_PASSWORD"))

    def test_reg_only_and_catalog_consumer_are_supported(self):
        with self.client(approval=approval("C")) as client:
            client.provision("SIGI4C_REG")
            self.assertTrue(client.consume_once(lambda values: set(values) == {"SIGI4C_REG"}))
        self.assert_closed(client)
        self.assertFalse(any("SIGI4C_RO:CONVERT" == e for e in self.state()["events"]))

    def test_joint_phase_d_uses_distinct_values_and_same_admin_session(self):
        with self.client(approval=approval("D")) as client:
            client.provision("SIGI4C_RO")
            client.provision("SIGI4C_REG")
            self.assertTrue(client.consume_once(lambda values: len(set(values.values())) == 2))
        self.assert_closed(client)
        self.assertEqual(self.state()["connections"], 1)

    def test_duplicate_value_for_second_account_rejected(self):
        client = self.client(approval=approval("D"), password_factory=lambda: TEST_VALUE)
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
                client.provision("SIGI4C_REG")
        self.assert_closed(client)
        self.assertNotIn("SIGI4C_REG:CONVERT", self.state()["events"])

    def test_missing_approval_has_no_process_or_password(self):
        with self.assertRaises(c.ClientError):
            with self.client(approval=approval(reference="")):
                self.fail("FORBIDDEN")
        self.assertEqual(self.commands, [])
        self.assertEqual(self.factory_calls, 0)

    def test_expired_approval_has_no_process_or_password(self):
        with self.assertRaises(c.ClientError):
            with self.client(approval=approval(active_until=datetime.now(timezone.utc) - timedelta(seconds=1))):
                self.fail("FORBIDDEN")
        self.assertEqual(self.commands, [])

    def test_risk_acceptance_cannot_be_inherited(self):
        for key in ("audit_risk_accepted", "tcp_lab_accepted"):
            with self.subTest(key=key), self.assertRaises(c.ClientError):
                with self.client(approval=approval(**{key: False})):
                    self.fail("FORBIDDEN")
        self.assertEqual(self.commands, [])

    def test_wrong_scope_never_converts(self):
        with self.client() as client:
            with self.assertRaises(c.ClientError):
                client.provision("SIGI4C_REG")
        self.assert_closed(client)
        self.assertEqual(self.factory_calls, 0)

    def test_owner_is_never_a_target(self):
        with self.client(approval=approval("D")) as client:
            with self.assertRaises(c.ClientError):
                client.provision("SIGI4C_OWNER")
        self.assert_closed(client)

    def test_session_swap_after_initial_phase_blocks_generation(self):
        self.mode = "swap"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertEqual(self.factory_calls, 0)
        self.assertNotIn("SIGI4C_RO:CONVERT", self.state()["events"])

    def test_recycled_pid_blocks_generation(self):
        inspector = Inspector(lambda t: t.replace("17648369", "17648370"), at=3)
        client = self.client(inspector=inspector)
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertEqual(self.factory_calls, 0)
        self.assertFalse(any(":CONVERT" in e for e in self.state()["events"]))

    def test_socket_blocks_first_phase_without_generation(self):
        inspector = Inspector(lambda t: t + "FD|2176|22|SOCKET|999|02\n")
        with self.assertRaises(c.ClientError):
            with self.client(inspector=inspector):
                self.fail("FORBIDDEN")
        self.assertEqual(self.factory_calls, 0)

    def test_lost_pipe_after_generation_blocks_secret_transmission(self):
        inspector = Inspector(lambda t: t.replace("FD|2182|9|PIPE|859138|02000000\n", ""), at=5)
        with self.assertRaises(c.ClientError):
            with self.client(inspector=inspector) as client:
                client.provision("SIGI4C_RO")
        self.assertEqual(self.factory_calls, 1)
        self.assertFalse(any(":CONVERT" in e for e in self.state()["events"]))

    def test_unreadable_descriptors_never_trigger_root_fallback(self):
        inspector = Inspector(lambda t: t.replace("unreadable=0", "unreadable=1"))
        with self.assertRaises(c.ClientError):
            with self.client(inspector=inspector):
                self.fail("FORBIDDEN")
        self.assertEqual(len(self.commands), 1)
        self.assertFalse(any("root" in command for command in self.commands))

    def test_trace_enabled_stops_before_password(self):
        self.mode = "trace"
        with self.assertRaises(c.ClientError):
            with self.client():
                self.fail("FORBIDDEN")
        self.assertEqual(self.factory_calls, 0)

    def test_sessions_present_stop_initial_phase(self):
        self.mode = "sessions"
        with self.assertRaises(c.ClientError):
            with self.client():
                self.fail("FORBIDDEN")
        self.assertEqual(self.factory_calls, 0)

    def test_locked_password_confirmation_required_before_unlock(self):
        self.mode = "bad_locked"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertNotIn("SIGI4C_RO:UNLOCK", self.state()["events"])
        self.assert_closed(client)

    def test_open_password_confirmation_required_before_consumer(self):
        self.mode = "bad_open"
        client = self.client()
        invoked = []
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
                client.consume_once(lambda _: invoked.append(True))
        self.assertEqual(invoked, [])
        self.assert_closed(client)

    def test_sql_error_restores_using_one_approved_admin_reconnection(self):
        self.mode = "sql_error"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertTrue(client.outcome.recovery_connection_used)
        self.assertEqual(client.outcome.failed_step, "SIGI4C_RO:CONVERT")
        self.assertEqual(self.state()["connections"], 2)
        self.assertNotIn("SIGI4C_RO:UNLOCK", self.state()["events"])
        self.assert_closed(client)

    def test_eof_after_ddl_never_claims_cancellation(self):
        self.mode = "eof"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        result = self.assert_closed(client)
        self.assertTrue(result.completion_uncertain)
        self.assertEqual(result.error, "UNCERTAIN")

    def test_reconnection_not_implicitly_authorized(self):
        self.mode = "sql_error"
        client = self.client(approval=approval(cleanup_reconnect=False))
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertEqual(self.state()["connections"], 1)
        self.assertFalse(client.outcome.restored)
        self.assertEqual(client.outcome.error, "RECOVERY")

    def test_error_echo_with_test_value_is_sanitized_and_restored(self):
        self.mode = "echo"
        client = self.client()
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            with self.assertRaises(c.ClientError) as error:
                with client:
                    client.provision("SIGI4C_RO")
        self.assertNotIn(TEST_VALUE, output.getvalue() + str(error.exception) + repr(client.outcome))
        self.assertIsNone(error.exception.__context__)
        self.assert_closed(client)

    def test_wrong_ack_is_not_accepted_as_transition(self):
        self.mode = "wrong_ack"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertNotIn("SIGI4C_RO:UNLOCK", self.state()["events"])
        result = self.assert_closed(client)
        self.assertTrue(result.completion_uncertain)

    def test_consumer_error_is_private_and_restitution_runs(self):
        client = self.client()
        def consumer(_):
            raise ValueError(TEST_VALUE)
        with self.assertRaises(c.ClientError) as error:
            with client:
                client.provision("SIGI4C_RO")
                client.consume_once(consumer)
        self.assertEqual(str(error.exception), "PROBE")
        self.assertIsNone(error.exception.__context__)
        self.assert_closed(client)

    def test_consumer_cannot_be_repeated(self):
        with self.client() as client:
            client.provision("SIGI4C_RO")
            client.consume_once(lambda _: True)
            with self.assertRaises(c.ClientError):
                client.consume_once(lambda _: self.fail("RETRY_FORBIDDEN"))
        self.assert_closed(client)

    def test_interrupt_also_restitutes(self):
        client = self.client()
        def interrupt(_):
            raise KeyboardInterrupt()
        with self.assertRaises(KeyboardInterrupt):
            with client:
                client.provision("SIGI4C_RO")
                client.consume_once(interrupt)
        self.assert_closed(client)

    def test_expiry_after_conversion_prevents_unlock_but_allows_cleanup(self):
        client = self.client()
        original = client._ddl
        def ddl(account, clause, cleanup=False):
            original(account, clause, cleanup)
            if clause.startswith("IDENTIFIED BY"):
                client.approval = approval(active_until=datetime.now(timezone.utc) - timedelta(seconds=1))
        client._ddl = ddl
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertNotIn("SIGI4C_RO:UNLOCK", self.state()["events"])
        self.assert_closed(client)

    def test_password_factory_failure_sanitized(self):
        def fail():
            raise ValueError(TEST_VALUE)
        with self.client(password_factory=fail) as client:
            with self.assertRaises(c.ClientError) as error:
                client.provision("SIGI4C_RO")
            self.assertNotIn(TEST_VALUE, str(error.exception))
            self.assertIsNone(error.exception.__context__)
        self.assert_closed(client)

    def test_invalid_password_blocks_all_ddl(self):
        with self.client(password_factory=lambda: "INVALID") as client:
            with self.assertRaises(c.ClientError):
                client.provision("SIGI4C_RO")
        self.assert_closed(client)
        self.assertFalse(any(":CONVERT" in e for e in self.state()["events"]))

    def test_error_code_cannot_contain_private_content(self):
        self.assertEqual(str(c.ClientError(TEST_VALUE)), "PRIVATE_FAILURE")

    def test_generator_uses_cryptographic_choice_with_valid_length(self):
        # No genera un secreto aleatorio operativo durante la fase offline.
        with patch.object(a.secrets, "choice", side_effect=list(TEST_VALUE)):
            value = a.password()
        self.assertTrue(value == TEST_VALUE)
        a.validate_password(value)
        for invalid in ("A" * 45, "A" * 25, "a" * 25, "0" + "Aa" * 12,
                        TEST_VALUE[:-1] + "\n", TEST_VALUE[:-1] + "ñ"):
            with self.assertRaises(c.ClientError):
                a.validate_password(invalid)

    def test_transport_timeout_before_input_has_no_secret_and_is_private(self):
        transport = a.PrivateSqlPlus()
        transport.open()
        with patch.object(a.time, "monotonic", side_effect=[0, 100]):
            with self.assertRaises(c.ClientError) as error:
                transport.exchange("SELECT 1 FROM DUAL;", timeout=1, mutation=True)
        self.assertEqual(error.exception.code, "TIMEOUT")
        self.assertIsNone(error.exception.__context__)
        self.assertTrue(transport.uncertain)
        transport.close()

    def test_transport_rejects_non_ascii_without_deadlocking(self):
        transport = a.PrivateSqlPlus()
        transport.open()
        with self.assertRaises(c.ClientError):
            transport.exchange("ñ")
        transport.close()

    def test_snapshot_is_readonly_and_startup_disables_echo_before_queries(self):
        self.assertNotRegex(a.SNAPSHOT, r"(?m)^\s*(ALTER|INSERT|UPDATE|DELETE|MERGE|CREATE|DROP)\b")
        self.assertIn("SET ECHO OFF", a.SETTINGS)
        self.assertIn("SET VERIFY OFF", a.SETTINGS)
        self.assertIn("env", c.COMMAND)
        self.assertIn("-i", c.COMMAND[c.COMMAND.index("env"):])
        self.assertEqual(c.COMMAND[-1], "/ as sysdba")

    def test_late_timeout_after_conversion_restores_but_remains_uncertain(self):
        self.mode = "timeout"
        class FastTimeout(a.PrivateSqlPlus):
            def exchange(self, sql, **options):
                if options.get("mutation"):
                    options["timeout"] = .15
                return super().exchange(sql, **options)
        client = self.client(transport_factory=FastTimeout)
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        outcome = self.assert_closed(client)
        self.assertEqual(outcome.error, "UNCERTAIN")
        self.assertEqual(self.state()["connections"], 2)
        self.assertNotIn("SIGI4C_RO:UNLOCK", self.state()["events"])

    def test_restitution_error_is_never_reported_as_success_or_retried(self):
        self.mode = "restore_error"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        self.assertFalse(client.outcome.restored)
        self.assertFalse(client.outcome.zero_sessions)
        self.assertEqual(client.outcome.error, "RECOVERY")
        self.assertEqual(self.state()["connections"], 1)

    def test_false_consumer_result_is_failure_and_restitutes(self):
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
                client.consume_once(lambda _: False)
        self.assert_closed(client)

    def test_readonly_journey_enforces_sequential_b_c_d_and_closure(self):
        def factory(approved):
            self.factory_calls = 0
            return self.client(approval=approved)
        observed = []
        def consume(phase):
            def call(credentials, prior):
                observed.append(phase)
                self.assertEqual(list(prior), observed[:-1])
                self.assertTrue(credentials)
                return {"success": True}
            return call
        result = journey.run({p: approval(p) for p in ("B", "C", "D")},
                             {p: consume(p) for p in ("B", "C", "D")}, factory)
        self.assertEqual(result.completed, ["B", "C", "D"])
        self.assertEqual(observed, ["B", "C", "D"])
        self.assertEqual(self.state()["connections"], 3)
        self.assertTrue(all(o.restored and o.zero_sessions and o.client_closed
                            for o in result.closures.values()))

    def test_readonly_journey_stops_after_first_error(self):
        self.mode = "sql_error"
        invoked = []
        result = journey.run({p: approval(p) for p in ("B", "C", "D")},
                             {p: lambda _, prior: invoked.append(True) for p in ("B", "C", "D")},
                             lambda approved: self.client(approval=approved))
        self.assertEqual(result.stopped_at, "B")
        self.assertEqual(result.completed, [])
        self.assertEqual(invoked, [])
        self.assertEqual(self.state()["connections"], 2)  # Original y restitucion, no C/D.

    def test_readonly_journey_rejects_d_without_b_c(self):
        with self.assertRaises(c.ClientError):
            journey.run({"D": approval("D")}, {"D": lambda *_: True})
        self.assertEqual(self.commands, [])

    def test_readonly_journey_accepts_ro_only_without_reg(self):
        result = journey.run({"B": approval()}, {"B": lambda *_: True},
                             lambda approved: self.client(approval=approved))
        self.assertEqual(result.completed, ["B"])
        self.assertNotIn("SIGI4C_REG:CONVERT", self.state()["events"])

    def test_changed_identity_is_rejected_by_live_transport(self):
        changes = {
            "TCP": lambda t: t.replace("|OS|NULL|XE", "|OS|tcp|XE"),
            "TCPS": lambda t: t.replace("|OS|NULL|XE", "|OS|tcps|XE"),
            "PDB": lambda t: t.replace("|XE|SIGI4C|4|", "|XE|XEPDB1|3|"),
            "DBID": lambda t: t.replace("1920191437", "1920191438"),
            "GUID": lambda t: t.replace("61A7589F43EB011FE063020013ACF074", "BAD_GUID"),
            "PROXY": lambda t: t.replace("NO_PROXY", "UNAPPROVED_PROXY"),
            "AUTH": lambda t: t.replace("|TRUE|OS|", "|TRUE|PASSWORD|"),
            "SYSDBA": lambda t: t.replace("|SYS|TRUE|", "|SYS|FALSE|"),
            "BANNER": lambda t: t.replace(c.BANNER, "Unapproved Adapter"),
            "AUDIT": lambda t: t.replace("AUDIT_POLICY|ORA_SECURECONFIG", "AUDIT_POLICY|OTHER"),
        }
        for name, transform in changes.items():
            with self.subTest(name=name):
                class ChangedSnapshot(a.PrivateSqlPlus):
                    def exchange(self, sql, **kwargs):
                        text = super().exchange(sql, **kwargs)
                        return transform(text) if sql == a.SNAPSHOT else text
                with self.assertRaises(c.ClientError):
                    with self.client(transport_factory=ChangedSnapshot):
                        self.fail("FORBIDDEN")
        self.assertEqual(self.factory_calls, 0)
        self.assertFalse(any(":CONVERT" in e for e in self.state()["events"]))

    def test_sigterm_interrupts_consumer_but_restitutes_before_propagating(self):
        clients = []
        old_handler = signal.getsignal(signal.SIGTERM)
        def factory(approved):
            client = self.client(approval=approved)
            clients.append(client)
            return client
        def terminate(*_):
            signal.raise_signal(signal.SIGTERM)
        with self.assertRaises(KeyboardInterrupt):
            journey.run({"B": approval()}, {"B": terminate}, factory)
        self.assert_closed(clients[0])
        self.assertEqual(signal.getsignal(signal.SIGTERM), old_handler)
        self.assertEqual(signal.getitimer(signal.ITIMER_REAL), (0.0, 0.0))

    def test_inspector_errors_and_timeout_do_not_publish_private_diagnostics(self):
        inspector = a.DockerInspector()
        for failure in (
                subprocess.TimeoutExpired(["NO_ORACLE"], 1, output=TEST_VALUE, stderr=TEST_VALUE),
                OSError(TEST_VALUE)):
            with patch.object(a.subprocess, "run", side_effect=failure):
                with self.assertRaises(c.ClientError) as error:
                    inspector.inspect(2176, 2182)
            self.assertNotIn(TEST_VALUE, str(error.exception))
            self.assertIsNone(error.exception.__context__)

    def test_production_inspector_uses_bounded_metadata_command_without_root(self):
        def run(command, **kwargs):
            self.assertEqual(command[:len(a.DockerInspector.base)], a.DockerInspector.base)
            self.assertNotIn("root", command)
            self.assertEqual(command[-2:], ("2176", "2182"))
            self.assertEqual(kwargs["timeout"], 10)
            self.assertNotIn("/environ", command[-4])
            self.assertNotIn("/mem", command[-4])
            return subprocess.CompletedProcess(command, 0, FIXTURE.read_text(), "")
        with patch.object(a.subprocess, "run", run):
            self.assertEqual(a.DockerInspector().inspect(2176, 2182), FIXTURE.read_text())

    def test_connection_lost_oracle_error_keeps_uncertain_status(self):
        self.mode = "connection_lost"
        client = self.client()
        with self.assertRaises(c.ClientError):
            with client:
                client.provision("SIGI4C_RO")
        outcome = self.assert_closed(client)
        self.assertTrue(outcome.completion_uncertain)
        self.assertEqual(outcome.error, "UNCERTAIN")
        self.assertNotIn("SIGI4C_RO:UNLOCK", self.state()["events"])

    def test_json_failure_from_jdbc_consumer_prevents_c_and_d(self):
        invoked = []
        def consumer(_, prior):
            invoked.append(True)
            return {"success": False}
        result = journey.run({p: approval(p) for p in ("B", "C", "D")},
                             {p: consumer for p in ("B", "C", "D")},
                             lambda approved: self.client(approval=approved))
        self.assertEqual(result.completed, [])
        self.assertEqual(result.stopped_at, "B")
        self.assertEqual(result.error, "PROBE")
        self.assertEqual(invoked, [True])
        self.assertEqual(self.state()["connections"], 1)


if __name__ == "__main__":
    unittest.main(verbosity=2)
