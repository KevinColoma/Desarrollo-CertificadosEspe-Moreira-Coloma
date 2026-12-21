"""Archivo: test_post_restart_http.py. Modulo certificados.
Regresion del nombre http y del seguimiento adicional con transporte doble.
Sin sockets, Oracle, credenciales reales ni POST de negocio.
"""
import io
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import patch, Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from post_restart_http import verify_existing_request, ReadbackError


class Response(io.BytesIO):
    def __init__(self, status, data=None):
        super().__init__(b"" if data is None else json.dumps(data).encode())
        self.status = status


class PostRestartHttpTest(unittest.TestCase):
    def setUp(self):
        self.options = dict(base_url="http://127.0.0.1:18087/api/v1.0", request_id=21,
                            participation_id=8, requested_at="2026-12-04T03:58:22.829839-05:00",
                            check_active=Mock())
        self.detail = {"requestId": 21, "participationId": 8, "status": "REGISTRADA",
                       "requestedAt": self.options["requested_at"], "certificate": None}
        self.csrf = {"headerName": "X-XSRF-TOKEN", "token": "test-in-memory-only"}
        self.me = {"username": "lab-docente-a", "permissions": ["VIEW_OWN_INTERNAL_REQUESTS"]}

    def responses(self):
        return [Response(200, self.csrf), Response(204), Response(200, self.me),
                Response(200, self.detail), Response(200, {"totalElements": 1, "items": [self.detail]}),
                Response(200, self.csrf), Response(204)]

    @patch("post_restart_http.urllib.request.build_opener")
    def test_cookiejar_construction_and_entire_readback_no_longer_shadow_http(self, build):
        transport = build.return_value
        transport.open.side_effect = self.responses()
        result = verify_existing_request(**self.options)
        self.assertEqual(21, result["request"]["requestId"])
        self.assertEqual(1, result["filteredCount"])
        calls = [call.args[0] for call in transport.open.call_args_list]
        self.assertEqual(["GET", "POST", "GET", "GET", "GET", "GET", "DELETE"],
                         [request.method for request in calls])
        self.assertFalse(any(request.method != "GET" and "/certificate-requests" in request.full_url
                             for request in calls))
        self.assertEqual({"alias": "lab-docente-a"}, json.loads(calls[1].data))
        self.assertTrue(calls[1].has_header("X-xsrf-token"))
        self.assertNotIn("test-in-memory-only", json.dumps(result))

    def test_scope_rejection_happens_before_any_transport(self):
        transport = Mock()
        for change in ({"base_url": "http://example.org/api/v1.0"}, {"request_id": True}, {"participation_id": 0}):
            with self.assertRaises(ReadbackError):
                verify_existing_request(**(self.options | change), opener=transport)
        transport.open.assert_not_called()

    def test_expired_approval_does_not_create_a_client(self):
        self.options["check_active"].side_effect = ReadbackError("EXPIRED")
        with patch("post_restart_http.urllib.request.build_opener") as build:
            with self.assertRaises(ReadbackError):
                verify_existing_request(**self.options)
            build.assert_not_called()

    def test_registration_permission_is_not_accepted_for_read_only_restart(self):
        self.me["permissions"].append("CREATE_OWN_INTERNAL_REQUEST")
        transport = Mock()
        transport.open.side_effect = self.responses()
        with self.assertRaisesRegex(ReadbackError, "READ_ONLY_IDENTITY"):
            verify_existing_request(**self.options, opener=transport)
        self.assertEqual(3, transport.open.call_count)

    def test_different_request_is_not_reported_as_persisted(self):
        self.detail["requestId"] = 22
        transport = Mock()
        transport.open.side_effect = self.responses()
        with self.assertRaisesRegex(ReadbackError, "REQUEST_MISMATCH"):
            verify_existing_request(**self.options, opener=transport)
        self.assertEqual(4, transport.open.call_count)


if __name__ == "__main__":
    unittest.main()
