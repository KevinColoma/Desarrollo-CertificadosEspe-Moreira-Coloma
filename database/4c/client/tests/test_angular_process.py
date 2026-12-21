"""Archivo: test_angular_process.py. Modulo certificados.
Pruebas focalizadas del supervisor Node/Angular, sin Docker, Oracle o backend.
Los procesos dobles y sus descendientes pertenecen exclusivamente a estas pruebas.
"""
from pathlib import Path
import json
import os
import signal
import socket
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import angular_process as a

REAL_POPEN = subprocess.Popen


class AngularProcessTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="sigi4c-angular-unit-")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.frontend = self.root / "frontend"
        self.frontend.mkdir()
        self.node = self.root / "approved-node"
        self.node.write_text("Doble: nunca ejecutado directamente\n")
        self.node.chmod(0o700)
        self.cli = self.frontend / "node_modules/@angular/cli/bin/ng.js"
        self.cli.parent.mkdir(parents=True)
        self.cli.write_text("// Doble CLI\n")
        (self.cli.parent.parent / "package.json").write_text('{"version":"17.0.5"}')
        with socket.socket() as socket_probe:
            socket_probe.bind(("127.0.0.1", 0))
            self.port = socket_probe.getsockname()[1]
        self.config = {"projects": {"sigi-certificados-web": {"architect": {
            "serve": {"configurations": {"sigi4c-oracle": {
                "host": "127.0.0.1", "port": self.port,
                "buildTarget": "sigi-certificados-web:build:sigi4c-oracle",
                "proxyConfig": "proxy.sigi4c-oracle.conf.json"}}},
            "build": {"builder": "@angular-devkit/build-angular:browser",
                      "configurations": {"sigi4c-oracle": {"fileReplacements": [{
                "replace": "src/app/core/auth/mock-identities.ts",
                "with": "src/app/core/auth/mock-identities.oracle.ts"}]}}}}}}}
        self.write_config()
        (self.frontend / "proxy.sigi4c-oracle.conf.json").write_text(
            '{"shared":false,"/api/v1.0":{"target":"http://127.0.0.1:18087"}}')
        self.runtime = a.NodeRuntime(self.node, self.frontend, self.root, self.port)
        self.version = patch.object(a.subprocess, "run", return_value=subprocess.CompletedProcess(
            [], 0, "v24.14.1\n", ""))
        self.version.start()
        self.addCleanup(self.version.stop)
        self.processes = []
        self.addCleanup(self.cleanup_processes)

    def write_config(self):
        (self.frontend / "angular.json").write_text(json.dumps(self.config))

    def cleanup_processes(self):
        for process in self.processes:
            if process.poll() is None:
                try:
                    os.killpg(process.pid, signal.SIGKILL)
                except ProcessLookupError:
                    pass
                process.wait(timeout=3)
            for stream in (process.stdout, process.stderr):
                if stream is not None and not stream.closed:
                    stream.close()

    def fake_popen(self, mode="ready"):
        def launch(command, **kwargs):
            self.assertEqual(command, [str(self.node), str(self.cli), "serve",
                                      "--configuration", "sigi4c-oracle"])
            self.assertEqual(kwargs["env"]["PATH"], str(self.node.parent) + ":/usr/bin:/bin")
            self.assertTrue(kwargs["start_new_session"])
            program = """
import os,signal,subprocess,sys
mode=sys.argv[1];port=sys.argv[2];file=sys.argv[3]
if mode=='exit':sys.exit(7)
if mode=='build':
 print('Error: synthetic build failure',flush=True)
 signal.pause()
if mode=='timeout':signal.pause()
child=None
if mode=='child':
 child=subprocess.Popen([sys.executable,'-B','-c','import signal;signal.pause()'])
 with open(file,'w') as f:f.write(str(child.pid))
def close(signum,frame):
 if child is not None:child.wait(timeout=2)
 sys.exit(0)
signal.signal(signal.SIGTERM,close)
if mode!='compiled_only':
 print('Angular Live Development Server is listening on 127.0.0.1:'+port+', open your browser on http://127.0.0.1:'+port+'/',flush=True)
if mode!='listening_only':
 print('Failed to compile.' if mode=='failed_compile' else 'Compiled successfully.',flush=True)
signal.pause()
"""
            process = REAL_POPEN([sys.executable, "-B", "-c", program, mode, str(self.port),
                                  str(self.root / "child.pid")], **kwargs)
            self.processes.append(process)
            return process
        return patch.object(a.subprocess, "Popen", launch)

    def test_absolute_node_and_cli_configuration_are_validated(self):
        result = self.runtime.validate()
        self.assertEqual(result["nodeBinary"], str(self.node))
        self.assertEqual(result["configuration"], "sigi4c-oracle")

    def test_missing_node_rejected_without_spawn(self):
        with self.assertRaises(a.AngularError):
            a.NodeRuntime(self.root / "missing", self.frontend, self.root, self.port).validate()
        self.assertEqual(self.processes, [])

    def test_relative_node_rejected(self):
        with self.assertRaises(a.AngularError):
            a.NodeRuntime(Path("node"), self.frontend, self.root, self.port).validate()

    def test_writable_executable_rejected(self):
        self.node.chmod(0o777)
        with self.assertRaises(a.AngularError):
            self.runtime.validate()

    def test_inherited_process_options_and_secrets_are_not_forwarded(self):
        with patch.dict(os.environ, {"NODE_OPTIONS": "--inspect=0.0.0.0",
                                     "SIGI4C_RO_PASSWORD": "SYNTHETIC_NEVER_FORWARDED"}):
            env = self.runtime.environment()
            self.assertNotIn("NODE_OPTIONS", env)
            self.assertNotIn("SIGI4C_RO_PASSWORD", env)

    def test_h2_configuration_cannot_replace_oracle_target(self):
        serve = self.config["projects"]["sigi-certificados-web"]["architect"]["serve"]["configurations"]
        serve["sigi4c-oracle"]["buildTarget"] = "sigi-certificados-web:build:sigi4c-demo"
        self.write_config()
        with self.assertRaises(a.AngularError):
            self.runtime.validate()

    def test_non_loopback_address_rejected(self):
        serve = self.config["projects"]["sigi-certificados-web"]["architect"]["serve"]["configurations"]
        serve["sigi4c-oracle"]["host"] = "0.0.0.0"
        self.write_config()
        with self.assertRaises(a.AngularError):
            self.runtime.validate()

    def test_missing_cli_rejected(self):
        self.cli.unlink()  # Archivo temporal de esta prueba, no el proyecto del usuario.
        with self.assertRaises(a.AngularError):
            self.runtime.validate()

    def test_bad_node_version_is_sanitized(self):
        with patch.object(a.subprocess, "run", return_value=subprocess.CompletedProcess(
                [], 1, "PRIVATE_TEST_OUTPUT", "PRIVATE_TEST_OUTPUT")):
            with self.assertRaises(a.AngularError) as error:
                self.runtime.validate()
        self.assertEqual(str(error.exception), "NODE_VERSION")
        self.assertIsNone(error.exception.__context__)

    def test_start_and_close_real_double_process(self):
        with self.fake_popen():
            with a.AngularProcess(self.runtime) as process:
                self.assertTrue(process.ready)
            self.assertTrue(process.outcome["closed"])
            self.assertTrue(process.outcome["groupSignalSent"])

    def test_occupied_port_stops_without_spawn_or_other_port(self):
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", self.port))
            listener.listen()
            with self.fake_popen(), self.assertRaises(a.AngularError) as error:
                a.AngularProcess(self.runtime).start()
        self.assertEqual(str(error.exception), "PORT_BUSY")
        self.assertEqual(self.processes, [])

    def test_spawn_failure_is_closed_and_not_retried(self):
        with patch.object(a.subprocess, "Popen", side_effect=FileNotFoundError("PRIVATE_TEST_OUTPUT")) as mock:
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start()
            self.assertEqual(str(error.exception), "SPAWN")
            with self.assertRaises(a.AngularError):
                process.start()
            self.assertEqual(mock.call_count, 1)
        self.assertTrue(process.outcome["closed"])

    def test_early_exit_is_not_mistaken_for_ready(self):
        with self.fake_popen("exit"):
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start()
        self.assertEqual(str(error.exception), "EARLY_EXIT")
        self.assertTrue(process.outcome["closed"])

    def test_build_failure_is_not_retried(self):
        with self.fake_popen("build"):
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start()
        self.assertEqual(str(error.exception), "BUILD")
        self.assertEqual(len(self.processes), 1)
        self.assertTrue(process.outcome["closed"])

    def test_start_timeout_closes_child(self):
        with self.fake_popen("timeout"):
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start(timeout=.15)
        self.assertEqual(str(error.exception), "START_TIMEOUT")
        self.assertTrue(process.outcome["closed"])

    def test_group_signal_closes_descendant_as_well_as_parent(self):
        with self.fake_popen("child"):
            process = a.AngularProcess(self.runtime).start()
            child = int((self.root / "child.pid").read_text())
            process.stop()
            self.assertTrue(process.outcome["closed"])
            self.assertFalse(Path(f"/proc/{child}").exists())

    def test_interrupt_inside_context_still_closes(self):
        process = a.AngularProcess(self.runtime)
        with self.fake_popen(), self.assertRaises(KeyboardInterrupt):
            with process:
                raise KeyboardInterrupt()
        self.assertTrue(process.outcome["closed"])

    def test_close_is_idempotent_and_cannot_restart(self):
        with self.fake_popen():
            process = a.AngularProcess(self.runtime).start()
            first = process.stop()
            self.assertIs(first, process.stop())
            with self.assertRaises(a.AngularError):
                process.start()
        self.assertEqual(len(self.processes), 1)

    def test_compilation_without_confirmed_listening_is_not_ready(self):
        with self.fake_popen("compiled_only"):
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start(timeout=.15)
        self.assertEqual(str(error.exception), "START_TIMEOUT")

    def test_listening_without_successful_compilation_is_not_ready(self):
        with self.fake_popen("listening_only"):
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start(timeout=.15)
        self.assertEqual(str(error.exception), "START_TIMEOUT")

    def test_webpack_failed_compile_is_rejected_immediately(self):
        with self.fake_popen("failed_compile"):
            process = a.AngularProcess(self.runtime)
            with self.assertRaises(a.AngularError) as error:
                process.start()
        self.assertEqual(str(error.exception), "BUILD")


if __name__ == "__main__":
    unittest.main(verbosity=2)
