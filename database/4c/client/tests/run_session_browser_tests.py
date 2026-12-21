"""Archivo: run_session_browser_tests.py. Modulo certificados.
Arranca solo Angular y dobles HTTP Node locales, nunca Java/Docker/Oracle.
Reutiliza el supervisor probado y garantiza su cierre tambien si falla el test.
"""
from pathlib import Path
import json
import os
import subprocess
import sys
import tempfile
import queue
import threading

ROOT = Path(__file__).resolve().parents[4]
sys.path.insert(0, str(ROOT / "database/4c/client"))
from angular_process import AngularProcess, NodeRuntime, assert_port_free

os.umask(0o077)
node = Path(sys.argv[1])
test = Path(sys.argv[2]).resolve()
home = Path(tempfile.mkdtemp(prefix="sigi4c-session-tests-", dir="/tmp/opencode"))
runtime = NodeRuntime(node, ROOT / "frontend", home)
assert_port_free(18087)
angular = AngularProcess(runtime)
spring = None
spring_events = queue.Queue()
def drain(stream):
    for line in iter(stream.readline, b""):
        if line.strip() in (b"SIMULATED_SESSION_HTTP_READY", b"SIMULATED_SESSION_HTTP_CLOSED"):
            spring_events.put(line.strip())
try:
    if len(sys.argv) == 4:
        # Classpath local de PRUEBAS explicito, nunca el launcher Oracle.
        classpath = Path(sys.argv[3]).read_text().strip()
        spring = subprocess.Popen(["java", "-cp", classpath,
            "ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cSessionBrowserFixture",
            "--simulated-session-http-only"], env=runtime.environment(),
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        for stream in (spring.stdout, spring.stderr):
            threading.Thread(target=drain, args=(stream,), daemon=True).start()
        assert spring_events.get(timeout=30) == b"SIMULATED_SESSION_HTTP_READY"
    angular.start()
    result = subprocess.run([str(node), str(test)], env=runtime.environment(), timeout=300)
finally:
    closure = angular.stop()
    if spring is not None:
        if spring.poll() is None:
            spring.stdin.write(b"STOP\n")
            spring.stdin.flush()
            spring.stdin.close()
            try:
                spring.wait(timeout=15)
            except subprocess.TimeoutExpired:
                spring.terminate()
                spring.wait(timeout=10)
        assert spring.returncode == 0
        assert spring_events.get(timeout=5) == b"SIMULATED_SESSION_HTTP_CLOSED"
        closure["simulatedSpringClosed"] = True
    (home / "angular-closure.json").write_text(json.dumps(closure, indent=2) + "\n")
    assert_port_free(14207)
    assert_port_free(18087)
    print("Angular cerrado; puertos libres. Evidencia:", home)
raise SystemExit(result.returncode)
