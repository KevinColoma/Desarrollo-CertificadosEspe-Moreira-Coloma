"""Archivo: read_only_window.py. Modulo certificados.
Consumidor D: reutiliza el host existente, lectura 11/8 y supervisor Node corregido.
Requiere autorizacion externa vigente; no habilita registro, E ni reintentos.
"""
from datetime import datetime, timezone
from pathlib import Path
import json
import queue
import subprocess
import threading
import time
import urllib.request
import http.cookiejar
from angular_process import AngularProcess, NodeRuntime, AngularError, assert_port_free
from channel_preflight import ClientError, require


def execute(credentials, window, out, root, classpath, admin, node_binary):
    require(window["phase"] == "D" and window["EAuthorized"] is False, "SCOPE")
    expires = datetime.fromisoformat(window["activeUntil"])
    runtime = NodeRuntime(Path(node_binary), root / "frontend", out)
    runtime.validate()
    assert_port_free(18087)
    assert_port_free(14207)
    result = {"success": False, "phase": "D", "businessWrites": 0, "EAuthorized": False,
              "http": [], "stage": "CANDIDATE_READ"}
    secrets = tuple(credentials.values())
    java = None
    angular = AngularProcess(runtime)
    markers = []
    events = queue.Queue()
    threads = []
    exposure = threading.Event()
    env = {"PATH": "/usr/bin:/bin", "HOME": str(out), "LANG": "C.UTF-8"}
    failure = None

    def active():
        require(datetime.now(timezone.utc) < expires, "EXPIRED")
        require(not exposure.is_set(), "OUTPUT")

    def write(name, data):
        text = json.dumps(data, indent=2) + "\n"
        require(not any(secret in text for secret in secrets), "OUTPUT")
        path = out / name
        path.write_text(text)
        path.chmod(0o600)

    def json_process(command, payload, timeout):
        active()
        failed = False
        data = None
        try:
            response = subprocess.run(command, input=payload, text=True, capture_output=True,
                                      timeout=timeout, env=env)
            require(not any(secret in response.stdout + response.stderr for secret in secrets), "OUTPUT")
            require(response.returncode == 0 and not response.stderr.strip(), "PROBE")
            data = json.loads(response.stdout)
            require(data.get("success") is True, "PROBE")
        except ClientError:
            failed = True
        except Exception:
            failed = True
        if failed:
            raise ClientError("PROBE")
        return data

    def drain(stream):
        for raw in iter(stream.readline, b""):
            text = raw.decode("utf-8", errors="replace").strip()
            if any(secret in text for secret in secrets):
                exposure.set()
                events.put("SECRET_EXPOSURE")
            elif text in ("SIGI4C_READY|18087", "SIGI4C_CLOSED", "SIGI4C_FAILED"):
                markers.append(text)
                events.put(text)

    try:
        active()
        candidate = json_process(["java", "-cp", classpath, "CandidateReadCheck", "--approved-d-readonly"],
                                 credentials["SIGI4C_RO"] + "\n" + credentials["SIGI4C_REG"] + "\n", 45)
        write("candidate-read.json", candidate)
        result["candidateRead"] = True
        result["candidateAvailableByViews"] = (
            candidate["regOwnership"] == [["11", "8"]] and not candidate["regPrior"]
            and len(candidate["candidate"]) == 1 and candidate["candidate"][0][2] == "LAB4C-NEW")
        result["stage"] = "HOST_START"
        java = subprocess.Popen(["java", "-cp", classpath, "ApprovedReadLab", "--approved-readonly"],
                                stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, env=env)
        for stream in (java.stdout, java.stderr):
            thread = threading.Thread(target=drain, args=(stream,), daemon=True)
            thread.start()
            threads.append(thread)
        config = {"roPassword": credentials["SIGI4C_RO"], "regPassword": credentials["SIGI4C_REG"],
                  "readReference": window["reference"] + "/D-read",
                  "httpReference": window["reference"] + "/D-http",
                  "reviewReference": window["reference"] + "/lab-risks",
                  "expiresAt": window["activeUntil"],
                  "aliases": {"lab-docente-a": 11, "lab-docente-b": 12, "lab-analista": 13}}
        java.stdin.write((json.dumps(config) + "\n").encode())
        java.stdin.flush()
        config.clear()
        deadline = time.monotonic() + 90
        while time.monotonic() < deadline:
            active()
            require(java.poll() is None, "PROBE")
            try:
                marker = events.get(timeout=min(1, max(.01, deadline - time.monotonic())))
            except queue.Empty:
                continue
            require(marker == "SIGI4C_READY|18087", "PROBE")
            break
        else:
            raise ClientError("TIMEOUT")
        result["hostReady"] = True
        sessions = admin.exchange("""SELECT 'APP_SESSION|'||SID||'|'||SERIAL#||'|'||USERNAME||'|'||CON_ID
 ||'|'||SERVICE_NAME FROM V$SESSION WHERE CON_ID=4 AND USERNAME IN ('SIGI4C_RO','SIGI4C_REG')
 ORDER BY USERNAME,SID;
""")
        result["applicationSessions"] = [line.split("|")[1:] for line in sessions.splitlines()]
        require({row[2] for row in result["applicationSessions"]} == set(credentials), "IDENTITY")
        require(all(row[3:] == ["4", "sigi4c"] for row in result["applicationSessions"]), "IDENTITY")
        jar = http.cookiejar.CookieJar()
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}),
                                             urllib.request.HTTPCookieProcessor(jar))
        def request(path, method="GET", body=None, headers=None, status=200):
            active()
            payload = None if body is None else json.dumps(body).encode()
            values = dict(headers or {})
            if payload is not None:
                values["Content-Type"] = "application/json"
            call = urllib.request.Request("http://127.0.0.1:18087/api/v1.0" + path,
                                          data=payload, method=method, headers=values)
            with opener.open(call, timeout=15) as response:
                require(response.status == status, "PROBE")
                content = response.read(200000)
                result["http"].append({"path": path, "method": method, "status": response.status})
                return json.loads(content) if content else None
        result["stage"] = "HTTP_READ"
        csrf = request("/dev/mock/csrf")
        request("/dev/mock/session", "POST", {"alias": "lab-docente-a"},
                {csrf["headerName"]: csrf["token"]}, 204)
        csrf.clear()
        me = request("/private/me")
        require(me["username"] == "lab-docente-a" and "DOCENTE" in me["roles"]
                and "CREATE_OWN_INTERNAL_REQUEST" not in me["permissions"], "PROBE")
        portfolio = request("/private/me/participations")
        require({str(item["participationId"]) for item in portfolio["items"]}
                == {row[0] for row in candidate["ownParticipationIds"]}, "PROBE")
        detail = request("/private/me/participations/" + str(portfolio["items"][0]["participationId"]))
        tracking = request("/private/me/certificate-requests")
        require({str(item["requestId"]) for item in tracking["items"]}
                == {row[0] for row in candidate["ownRequests"]}, "PROBE")
        result.update(participationCount=portfolio["totalElements"],
                      requestCount=tracking["totalElements"], permissions=me["permissions"],
                      certificateIdentifier=next(item["certificate"]["identifier"]
                        for item in tracking["items"] if item.get("certificate")))
        csrf = request("/dev/mock/csrf")
        request("/dev/mock/session", "DELETE", headers={csrf["headerName"]: csrf["token"]}, status=204)
        csrf.clear()
        jar.clear()
        write("D-http.json", result)
        result["stage"] = "ANGULAR_START"
        angular.start()
        result["stage"] = "BROWSER_READ"
        command = [str(runtime.node_binary), str(Path(__file__).with_name("read_only_browser.mjs")),
                   str(out)]
        browser = subprocess.run(command, cwd=str(root), env=runtime.environment(),
                                 capture_output=True, text=True, timeout=100)
        require(not any(secret in browser.stdout + browser.stderr for secret in secrets), "OUTPUT")
        require(browser.returncode == 0, "PROBE")
        result["browser"] = json.loads((out / "browser-result.json").read_text())
        require(result["browser"]["success"] is True, "PROBE")
        result["stage"] = "CANDIDATE_CATALOG"
        catalog = admin.exchange((out / "candidate-catalog.sql").read_text())
        write("candidate-catalog.json", {"rows": catalog.splitlines(), "executedReadOnly": True})
        result["catalogRead"] = True
        result["success"] = True
        active()
    except AngularError as error:
        failure = "ANGULAR_" + error.code
    except ClientError as error:
        failure = error.code
    except BaseException as error:
        failure = "INTERRUPTED" if isinstance(error, KeyboardInterrupt) else "PRIVATE_FAILURE"
    finally:
        try:
            result["angularClosure"] = angular.stop()
        except AngularError:
            failure = failure or "ANGULAR_CLOSE"
        if java is not None:
            try:
                if java.poll() is None:
                    java.stdin.write(b"STOP\n")
                    java.stdin.flush()
                    java.stdin.close()
                require(java.wait(timeout=20) == 0, "CLOSED")
            except Exception:
                failure = failure or "JAVA_CLOSE"
                java.terminate()
                try:
                    java.wait(timeout=10)
                except Exception:
                    pass
            for thread in threads:
                thread.join(timeout=2)
            result["javaClosure"] = {"pid": java.pid, "exit": java.poll(),
                                     "closedMarker": "SIGI4C_CLOSED" in markers}
            if java.poll() != 0 or "SIGI4C_CLOSED" not in markers:
                failure = failure or "JAVA_CLOSURE_UNCONFIRMED"
            for stream in (java.stdin, java.stdout, java.stderr):
                if not stream.closed:
                    stream.close()
        if exposure.is_set():
            failure = "SECRET_EXPOSURE"
        result["success"] = result["success"] and failure is None
        result["error"] = failure
        result["endedUtc"] = datetime.now(timezone.utc).isoformat()
        write("D-functional.json", result)
    require(result["success"], "PROBE")
    return result
