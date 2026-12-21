"""Archivo: post_restart_http.py. Modulo certificados.
Comprobacion auxiliar HTTP de una solicitud existente tras reinicio en lectura.
No arranca hosts, abre Oracle ni registra solicitudes; importacion sin efectos.
"""
import http.cookiejar
import json
import urllib.error
import urllib.parse
import urllib.request


class ReadbackError(Exception):
    """Error cerrado: no propaga cuerpos, cookies, tokens o causas privadas."""


def verify_existing_request(*, base_url, request_id, participation_id, requested_at,
                            check_active, opener=None):
    """El llamador debe acreditar autorizacion de lectura vigente en check_active."""
    parsed = urllib.parse.urlsplit(base_url)
    if (parsed.scheme != "http" or parsed.hostname != "127.0.0.1"
            or not parsed.port or parsed.path != "/api/v1.0"
            or parsed.username or parsed.password or parsed.query or parsed.fragment
            or type(request_id) is not int or type(participation_id) is not int
            or not 0 < request_id <= 9_999_999_999 or not 0 < participation_id <= 9_999_999_999
            or not requested_at):
        raise ReadbackError("SCOPE")
    check_active()
    # send_http no oculta el modulo http: este constructor reproducia el fallo original.
    jar = http.cookiejar.CookieJar()
    transport = opener if opener is not None else urllib.request.build_opener(
        urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(jar))
    events = []

    def send_http(path, method="GET", body=None, headers=None, expected=200):
        check_active()
        data = None if body is None else json.dumps(body).encode()
        safe_headers = dict(headers or {})
        if data is not None:
            safe_headers["Content-Type"] = "application/json"
        request = urllib.request.Request(base_url + path, data=data, method=method, headers=safe_headers)
        with transport.open(request, timeout=15) as response:
            if response.status != expected:
                raise ReadbackError("HTTP_STATUS")
            raw = response.read(200001)
            if len(raw) > 200000:
                raise ReadbackError("RESPONSE_LIMIT")
            events.append({"method": method, "path": path, "status": response.status})
            return json.loads(raw) if raw else None

    def csrf_header():
        csrf = send_http("/dev/mock/csrf")
        if csrf.get("headerName") != "X-XSRF-TOKEN" or not isinstance(csrf.get("token"), str):
            raise ReadbackError("CSRF_CONTRACT")
        return {csrf["headerName"]: csrf["token"]}

    try:
        send_http("/dev/mock/session", "POST", {"alias": "lab-docente-a"}, csrf_header(), 204)
        me = send_http("/private/me")
        if (me["username"] != "lab-docente-a"
                or "VIEW_OWN_INTERNAL_REQUESTS" not in me["permissions"]
                or "CREATE_OWN_INTERNAL_REQUEST" in me["permissions"]):
            raise ReadbackError("READ_ONLY_IDENTITY")
        detail = send_http("/private/me/certificate-requests/" + str(request_id))
        if (detail["requestId"] != request_id or detail["participationId"] != participation_id
                or detail["status"] != "REGISTRADA" or detail["requestedAt"] != requested_at):
            raise ReadbackError("REQUEST_MISMATCH")
        page = send_http("/private/me/certificate-requests?participationId=" + str(participation_id))
        if page["totalElements"] != 1 or len(page["items"]) != 1 or page["items"][0]["requestId"] != request_id:
            raise ReadbackError("TRACKING_MISMATCH")
        send_http("/dev/mock/session", "DELETE", headers=csrf_header(), expected=204)
        return {"identity": {"alias": me["username"], "permissions": me["permissions"]},
                "request": detail, "filteredCount": 1, "httpEvents": events}
    except (urllib.error.URLError, ValueError, KeyError, TypeError, AttributeError):
        raise ReadbackError("HTTP_READBACK_FAILED") from None
    finally:
        jar.clear()
