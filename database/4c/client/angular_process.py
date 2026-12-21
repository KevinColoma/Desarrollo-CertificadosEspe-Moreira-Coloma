"""Archivo: angular_process.py. Modulo certificados.
Supervisa exclusivamente Angular SIGI4C con Node absoluto y entorno cerrado.
Sin Oracle, credenciales, fallback a H2, seleccion de otro puerto o reintentos.
"""
from dataclasses import dataclass
from pathlib import Path
import json
import os
import queue
import re
import signal
import socket
import stat
import subprocess
import threading
import time

ERRORS = frozenset(("NODE_PATH", "NODE_VERSION", "CLI", "CONFIG", "PORT_BUSY",
                   "SPAWN", "BUILD", "EARLY_EXIT", "START_TIMEOUT", "CLOSE",
                   "ALREADY_STARTED", "OUTPUT_LIMIT", "PRIVATE_FAILURE"))


class AngularError(Exception):
    def __init__(self, code):
        self.code = code if code in ERRORS else "PRIVATE_FAILURE"
        super().__init__(self.code)


def require(condition, code):
    if not condition:
        raise AngularError(code)


@dataclass(frozen=True)
class NodeRuntime:
    node_binary: Path
    frontend: Path
    private_home: Path
    port: int = 14207

    @property
    def cli(self):
        return self.frontend / "node_modules/@angular/cli/bin/ng.js"

    def environment(self):
        # No hereda NODE_OPTIONS, proxy, tokens npm, variables JDBC o secretos.
        return {"PATH": str(self.node_binary.parent) + ":/usr/bin:/bin",
                "HOME": str(self.private_home), "LANG": "C.UTF-8",
                "NG_CLI_ANALYTICS": "false", "NO_COLOR": "1", "CI": "true"}

    def validate(self):
        failure = None
        version = None
        try:
            require(self.node_binary.is_absolute() and self.node_binary.is_file()
                    and os.access(self.node_binary, os.X_OK)
                    and not self.node_binary.stat().st_mode & (stat.S_IWGRP | stat.S_IWOTH),
                    "NODE_PATH")
            require(self.frontend.is_absolute() and self.private_home.is_absolute(), "CONFIG")
            require(self.private_home.is_dir() and self.cli.is_file(), "CLI")
            project = json.loads((self.frontend / "angular.json").read_text())["projects"]["sigi-certificados-web"]
            config = project["architect"]["serve"]["configurations"]["sigi4c-oracle"]
            require(config["host"] == "127.0.0.1" and config["port"] == self.port
                    and config["buildTarget"] == "sigi-certificados-web:build:sigi4c-oracle"
                    and config["proxyConfig"] == "proxy.sigi4c-oracle.conf.json", "CONFIG")
            proxy = json.loads((self.frontend / config["proxyConfig"]).read_text())
            require(proxy["/api/v1.0"]["target"] == "http://127.0.0.1:18087", "CONFIG")
            build = project["architect"]["build"]["configurations"]["sigi4c-oracle"]
            require(project["architect"]["build"]["builder"] == "@angular-devkit/build-angular:browser",
                    "CONFIG")
            require({"replace": "src/app/core/auth/mock-identities.ts",
                     "with": "src/app/core/auth/mock-identities.oracle.ts"} in build["fileReplacements"],
                    "CONFIG")
            cli_version = json.loads((self.cli.parent.parent / "package.json").read_text())["version"]
            require(cli_version.startswith("17."), "CLI")
            response = subprocess.run([str(self.node_binary), "--version"], env=self.environment(),
                                      capture_output=True, text=True, timeout=5)
            require(response.returncode == 0 and not response.stderr
                    and re.fullmatch(r"v\d+\.\d+\.\d+\s*", response.stdout), "NODE_VERSION")
            version = response.stdout.strip()
        except AngularError as error:
            failure = error.code
        except (OSError, ValueError, KeyError, TypeError, subprocess.TimeoutExpired):
            failure = "CONFIG"
        if failure is not None:
            raise AngularError(failure)
        return {"nodeBinary": str(self.node_binary), "nodeVersion": version,
                "angularCliVersion": cli_version, "configuration": "sigi4c-oracle",
                "host": "127.0.0.1", "port": self.port}


def assert_port_free(port):
    failure = False
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as probe:
            probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            probe.bind(("127.0.0.1", port))
    except OSError:
        failure = True
    if failure:
        raise AngularError("PORT_BUSY")


class AngularProcess:
    def __init__(self, runtime):
        self.runtime = runtime
        self.process = None
        self.events = queue.Queue()
        self.threads = []
        self.started = False
        self.closed = False
        self.ready = False
        self.discarded_lines = 0
        self.outcome = {"started": False, "ready": False, "closed": False,
                        "groupSignalSent": False, "forcedKill": False}

    def _reader(self, stream):
        try:
            for raw in iter(stream.readline, b""):
                if len(raw) > 65536:
                    self.events.put("OUTPUT_LIMIT")
                    return
                text = re.sub(r"\x1b\[[0-9;]*[a-zA-Z]", "", raw.decode("utf-8", errors="replace"))
                if f"Angular Live Development Server is listening on 127.0.0.1:{self.runtime.port}," in text:
                    self.events.put("LISTENING")
                elif "Compiled successfully." in text:
                    self.events.put("COMPILED")
                elif any(word in text for word in ("EADDRINUSE", "already in use", "Port is in use")):
                    self.events.put("PORT_BUSY")
                elif any(word in text for word in ("Application bundle generation failed",
                                                   "Failed to compile.", "Error:", "ERROR")):
                    self.events.put("BUILD")
                else:
                    self.discarded_lines += 1
        except (OSError, ValueError):
            self.events.put("BUILD")
        finally:
            self.events.put("STREAM_END")

    def start(self, timeout=150):
        require(not self.started and not self.closed, "ALREADY_STARTED")
        self.started = True  # Incluso un fallo no habilita un segundo intento.
        failure = None
        try:
            self.outcome["runtime"] = self.runtime.validate()
            assert_port_free(self.runtime.port)
            self.process = subprocess.Popen(
                [str(self.runtime.node_binary), str(self.runtime.cli), "serve", "--configuration", "sigi4c-oracle"],
                cwd=str(self.runtime.frontend), env=self.runtime.environment(),
                stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                start_new_session=True, close_fds=True)
            self.outcome.update(started=True, pid=self.process.pid)
            for stream in (self.process.stdout, self.process.stderr):
                thread = threading.Thread(target=self._reader, args=(stream,), daemon=True)
                thread.start()
                self.threads.append(thread)
            deadline = time.monotonic() + timeout
            listening = compiled = False
            while time.monotonic() < deadline:
                if self.process.poll() is not None:
                    raise AngularError("EARLY_EXIT")
                try:
                    event = self.events.get(timeout=min(.25, max(.001, deadline - time.monotonic())))
                except queue.Empty:
                    continue
                if event == "LISTENING":
                    listening = True
                elif event == "COMPILED":
                    compiled = True
                elif event != "STREAM_END":
                    raise AngularError(event)
                if listening and compiled:
                    self.ready = True
                    self.outcome["ready"] = True
                    return self
            raise AngularError("START_TIMEOUT")
        except AngularError as error:
            failure = error.code
        except (OSError, ValueError):
            failure = "SPAWN"
        except BaseException:
            self.stop()
            raise
        self.outcome["error"] = failure
        self.stop()
        raise AngularError(failure)

    def stop(self):
        if self.closed:
            return self.outcome
        self.closed = True
        failure = None
        try:
            if self.process is not None:
                try:
                    # Session/grupo exclusivos creados por este supervisor, nunca procesos ajenos.
                    os.killpg(self.process.pid, signal.SIGTERM)
                    self.outcome["groupSignalSent"] = True
                except ProcessLookupError:
                    pass
                try:
                    self.process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    os.killpg(self.process.pid, signal.SIGKILL)
                    self.outcome["forcedKill"] = True
                    self.process.wait(timeout=5)
                self.outcome["exit"] = self.process.returncode
                for thread in self.threads:
                    thread.join(timeout=3)
                if any(thread.is_alive() for thread in self.threads):
                    # El padre termino pero un descendiente propio conserva los pipes.
                    try:
                        os.killpg(self.process.pid, signal.SIGKILL)
                        self.outcome["forcedKill"] = True
                    except ProcessLookupError:
                        pass
                    for thread in self.threads:
                        thread.join(timeout=3)
                require(not any(thread.is_alive() for thread in self.threads), "CLOSE")
        except (OSError, subprocess.TimeoutExpired, AngularError):
            failure = "CLOSE"
        finally:
            if self.process is not None:
                for stream in (self.process.stdout, self.process.stderr):
                    stream.close()
        self.outcome["closed"] = self.process is None or self.process.poll() is not None
        self.outcome["discardedLogLines"] = self.discarded_lines
        if failure is not None:
            self.outcome["closeError"] = failure
            raise AngularError(failure)
        return self.outcome

    def __enter__(self):
        return self.start()

    def __exit__(self, kind, value, traceback):
        self.stop()
        return False
