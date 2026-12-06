"""Controlled local fixtures; no console, session server or physical result."""
import contextlib
import http.client
import io
import json
from pathlib import Path
import shutil
import socket
import ssl
import subprocess
import tempfile
import threading
import types
import unittest
import uuid
from unittest.mock import patch, MagicMock
from http.server import ThreadingHTTPServer

from tools.vice_companion import (Companion, UnavailableBackend, decode_request,
                                  handler_factory, make_server, private_ipv4, safe_snapshot,
                                  snapshot, validate_request, main)

TOKEN = "controlled-fixture-token-0123456789abcdef"
PASSWORD = "fixture-secret"


def host(request_id=None):
    return dict(requestId=request_id or str(uuid.uuid4()), name="Synthetic fixture", password=PASSWORD)


class FixtureBackend:
    def __init__(self):
        self.calls = []
        self.state = snapshot(availability="ready", state="idle")

    def status(self):
        return dict(self.state)

    def execute(self, operation, body):
        self.calls.append(operation)
        self.state = snapshot(availability="ready", state={"host": "hosting", "join": "joined", "leave": "idle"}[operation],
                              session_id=None if operation == "leave" else "123", players=None if operation == "leave" else 1,
                              operation="confirmed", message=PASSWORD)
        return dict(self.state)


class CompanionTests(unittest.TestCase):
    def test_private_bind_is_literal_and_bounded(self):
        for value in ("10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.2", "127.0.0.1"):
            self.assertEqual(value, private_ipv4(value))
        for value in ("0.0.0.0", "8.8.8.8", "172.32.1.1", "169.254.1.1", "localhost", "::1", "192.168.1.999", "127.1"):
            with self.assertRaises(ValueError):
                private_ipv4(value)

    def test_tokens_and_default_unavailable(self):
        for token in ("short", "x" * 257, "x" * 32 + "\n", "x" * 32 + "é"):
            with self.assertRaises(ValueError):
                Companion(UnavailableBackend(), token)
        service = Companion(UnavailableBackend(), TOKEN)
        self.assertTrue(service.authorized("Bearer " + TOKEN))
        self.assertFalse(service.authorized("Bearer wrong"))
        self.assertFalse(service.authorized("Bearer é"))
        self.assertEqual("unavailable", service.call()[1]["availability"])
        code, result = service.call("host", host())
        self.assertEqual(503, code)
        self.assertEqual("failed", result["operation"])

    def test_all_operations_and_status_preserve_result_semantics(self):
        service = Companion(FixtureBackend(), TOKEN)
        requests = (("host", host()), ("leave", dict(requestId=str(uuid.uuid4()))),
                    ("join", dict(requestId=str(uuid.uuid4()), sessionId="123", password=PASSWORD)),
                    ("leave", dict(requestId=str(uuid.uuid4()))))
        for operation, request in requests:
            code, result = service.call(operation, request)
            self.assertEqual(200, code)
            self.assertEqual("confirmed", result["operation"])
            self.assertNotIn(PASSWORD, json.dumps(result))
        self.assertEqual("idle", service.call()[1]["state"])

    def test_repeated_ids_never_replay_and_conflicts_fail(self):
        backend = FixtureBackend()
        service = Companion(backend, TOKEN)
        request = host()
        first = service.call("host", request)
        self.assertEqual(first, service.call("host", request))
        request["password"] = "different secret"
        self.assertEqual(409, service.call("host", request)[0])
        self.assertEqual(["host"], backend.calls)
        self.assertNotIn(PASSWORD, repr(service._seen))
        self.assertNotIn("different secret", repr(service._seen))

    def test_uncertain_result_is_latched_and_never_retried(self):
        class Interrupted(FixtureBackend):
            def execute(self, operation, body):
                self.calls.append(operation)
                raise ConnectionError(PASSWORD)
        backend = Interrupted()
        service = Companion(backend, TOKEN)
        request = host()
        first = service.call("host", request)
        self.assertEqual((503, "unknown"), (first[0], first[1]["operation"]))
        self.assertEqual(first, service.call("host", request))
        self.assertEqual(409, service.call("host", host())[0])
        self.assertEqual(["host"], backend.calls)
        self.assertNotIn(PASSWORD, repr(service._seen))

    def test_pending_is_never_upgraded_to_confirmed(self):
        class Pending(FixtureBackend):
            def execute(self, operation, body):
                return snapshot(availability="ready", state="idle", operation="pending")
        self.assertEqual("pending", Companion(Pending(), TOKEN).call("host", host())[1]["operation"])
        for bad in (snapshot(availability="ready", state="idle", operation="confirmed"),
                    snapshot(availability="ready", state="hosting", session_id="123", players=3),
                    snapshot(availability="ready", state="hosting", session_id="123", players=True),
                    snapshot(availability="ready", state="hosting", session_id="000123", players=1),
                    snapshot(availability="ready", state="hosting", session_id="123", players=1, operation="pending"),
                    snapshot(availability="ready", state="joined", session_id="123", players=1, operation="unknown")):
            with self.assertRaises(ValueError):
                safe_snapshot(bad, "host")

    def test_pending_unknown_and_active_states_reject_new_host_or_join(self):
        for state in (snapshot(availability="ready", state="idle", operation="pending"),
                      snapshot(availability="ready", state="unknown"),
                      snapshot(availability="ready", state="hosting", session_id="123", players=1)):
            backend = FixtureBackend()
            backend.state = state
            service = Companion(backend, TOKEN)
            self.assertEqual(409, service.call("host", host())[0])
            self.assertEqual(409, service.call("join", dict(requestId=str(uuid.uuid4()), sessionId="123", password=PASSWORD))[0])
            self.assertEqual([], backend.calls)

    def test_backend_errors_and_fields_never_leak(self):
        class Broken(FixtureBackend):
            def status(self):
                raise RuntimeError(PASSWORD)
        result = Companion(Broken(), TOKEN).call()[1]
        self.assertEqual("unknown", result["state"])
        self.assertNotIn(PASSWORD, json.dumps(result))
        with self.assertRaises(ValueError):
            safe_snapshot(dict(snapshot(), credentials=PASSWORD))

    def test_concurrent_request_is_rejected(self):
        service = Companion(FixtureBackend(), TOKEN)
        service._lock.acquire()
        try:
            self.assertEqual(409, service.call("host", host())[0])
        finally:
            service._lock.release()

    def test_capacity_does_not_evict_replay_protection(self):
        service = Companion(FixtureBackend(), TOKEN)
        service._seen = {str(i): None for i in range(1024)}
        self.assertEqual(409, service.call("host", host())[0])

    def test_strict_requests_and_json(self):
        for raw in (b'{"requestId":"a","requestId":"b"}', b'{"n":NaN}', b'[]' * 2000, b'\xff'):
            with self.assertRaises((ValueError, UnicodeError)):
                decode_request(raw)
        for operation, body in (("chat", host()), ("host", dict(host(), extra=True)),
                                ("host", dict(host(), password="")), ("host", dict(host(), name="bad\x00name")),
                                ("host", dict(host(), requestId="bad")), ("host", dict(host(), password="x" * 17)),
                                ("host", dict(host(), name="x" * 24)), ("host", dict(host(), password="nonascii-é")),
                                ("leave", host())):
            with self.assertRaises(ValueError):
                validate_request(operation, body)
        for value in ("0001", "+1", "1.0", "4294967296", "1 ", "١", 1):
            with self.assertRaises(ValueError):
                validate_request("join", dict(requestId=str(uuid.uuid4()), sessionId=value, password=PASSWORD))


class HandlerTests(unittest.TestCase):
    """HTTP exists here only as an isolated loopback handler fixture, never CLI."""
    def setUp(self):
        self.backend = FixtureBackend()
        self.service = Companion(self.backend, TOKEN)
        self.output = io.StringIO()
        self.capture = contextlib.redirect_stderr(self.output)
        self.capture.__enter__()
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), handler_factory(self.service))
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()
        self.capture.__exit__(None, None, None)
        self.assertEqual("", self.output.getvalue())

    def request(self, path, body=None, token=TOKEN, method=None, content_type="application/json"):
        headers = {"Content-Type": content_type}
        if token is not None:
            headers["Authorization"] = "Bearer " + token
        connection = http.client.HTTPConnection("127.0.0.1", self.server.server_port, timeout=3)
        try:
            connection.request(method or ("POST" if body is not None else "GET"), path, body=body, headers=headers)
            response = connection.getresponse()
            data = response.read().decode()
            self.assertEqual("no-store", response.getheader("Cache-Control"))
            self.assertIsNone(response.getheader("Access-Control-Allow-Origin"))
            self.assertNotIn(PASSWORD, data)
            self.assertNotIn(TOKEN, data)
            return response.status, json.loads(data)
        finally:
            connection.close()

    def test_authentication_and_supported_routes(self):
        for token in (None, "wrong"):
            self.assertEqual(401, self.request("/vice/v1/status", token=token)[0])
        self.assertEqual(200, self.request("/vice/v1/status")[0])
        self.assertEqual(404, self.request("/vice/v1/status?secret=x")[0])
        self.assertEqual(404, self.request("/vice/v1/chat", b"{}")[0])
        self.assertEqual(200, self.request("/vice/v1/host", json.dumps(host()).encode())[0])

    def test_invalid_body_and_framing(self):
        for body in (b"[]", b"{", b"{}", b"x" * 2049, b'{"requestId":"x","requestId":"y"}'):
            self.assertEqual(400, self.request("/vice/v1/host", body)[0])
        self.assertEqual(400, self.request("/vice/v1/host", json.dumps(host()).encode(), content_type="text/plain")[0])
        self.assertEqual([], self.backend.calls)

    def test_unsupported_authenticated_post_drains_bounded_body_and_returns_404(self):
        for body in (b"{}", json.dumps({"password": PASSWORD}).encode(), b"x" * 2048):
            for _ in range(5):
                self.assertEqual(404, self.request("/vice/v1/unsupported", body)[0])
        self.assertEqual([], self.backend.calls)


OPENSSL = shutil.which("openssl") or (r"C:\Program Files\Git\usr\bin\openssl.exe" if Path(r"C:\Program Files\Git\usr\bin\openssl.exe").is_file() else None)


@unittest.skipUnless(OPENSSL, "Synthetic TLS certificate generation requires OpenSSL")
class TlsTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.directory = tempfile.TemporaryDirectory(prefix="vice-tls-fixture-")
        cls.certificate = Path(cls.directory.name) / "fixture.crt"
        cls.key = Path(cls.directory.name) / "fixture.key"
        subprocess.run([OPENSSL, "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-batch", "-days", "2",
                        "-keyout", str(cls.key), "-out", str(cls.certificate), "-subj", "/CN=Vice fixture",
                        "-addext", "subjectAltName=IP:127.0.0.1"], check=True, capture_output=True, timeout=15)

    @classmethod
    def tearDownClass(cls):
        cls.directory.cleanup()

    def setUp(self):
        self.backend = FixtureBackend()
        self.server = make_server("127.0.0.1", 0, self.certificate, self.key, TOKEN, self.backend)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.context = ssl.create_default_context(cafile=str(self.certificate))

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()

    def connection(self):
        return http.client.HTTPSConnection("127.0.0.1", self.server.server_port, context=self.context, timeout=3)

    def verified_connection(self):
        connection = self.connection()
        try:
            connection.connect()
            return connection
        except ssl.SSLCertVerificationError:
            connection.close()
            # Some workstation security software re-signs even loopback TLS.
            # Observe that public certificate without sending any bearer token;
            # never weaken the actual client trust to make this test pass.
            with socket.create_connection(("127.0.0.1", self.server.server_port), timeout=3) as raw:
                with ssl._create_unverified_context().wrap_socket(raw, server_hostname="127.0.0.1") as observed:
                    certificate = observed.getpeercert(binary_form=True)
            observed_file = Path(self.directory.name) / "observed-public.crt"
            observed_file.write_text(ssl.DER_cert_to_PEM_cert(certificate), encoding="ascii")
            details = ssl._ssl._test_decode_cert(str(observed_file))
            issuer = str(details.get("issuer", ""))
            expected = ssl.PEM_cert_to_DER_cert(self.certificate.read_text())
            if certificate != expected and "Avast Web/Mail Shield" in issuer:
                self.skipTest("Host Avast TLS interception prevents exact fixture certificate trust; security unchanged")
            raise

    def memory_handshake(self, server_name="127.0.0.1"):
        incoming, outgoing = ssl.MemoryBIO(), ssl.MemoryBIO()
        server_incoming, server_outgoing = ssl.MemoryBIO(), ssl.MemoryBIO()
        client = self.context.wrap_bio(incoming, outgoing, server_side=False, server_hostname=server_name)
        server = self.server.socket.context.wrap_bio(server_incoming, server_outgoing, server_side=True)
        completed = set()
        for _ in range(20):
            for name, endpoint in (("client", client), ("server", server)):
                try:
                    endpoint.do_handshake()
                    completed.add(name)
                except ssl.SSLWantReadError:
                    pass
            if outgoing.pending:
                server_incoming.write(outgoing.read())
            if server_outgoing.pending:
                incoming.write(server_outgoing.read())
            if len(completed) == 2:
                return client, server
        self.fail("Controlled TLS handshake did not complete")

    def test_production_tls_context_exact_certificate_and_san(self):
        client, server = self.memory_handshake()
        self.assertEqual(ssl.PEM_cert_to_DER_cert(self.certificate.read_text()), client.getpeercert(binary_form=True))
        self.assertIn(("IP Address", "127.0.0.1"), client.getpeercert()["subjectAltName"])
        self.assertIn(client.version(), {"TLSv1.2", "TLSv1.3"})
        self.assertEqual(client.version(), server.version())

    def test_production_tls_factory_auth_and_confirmed_fixture(self):
        connection = self.verified_connection()
        self.assertIn(("IP Address", "127.0.0.1"), connection.sock.getpeercert()["subjectAltName"])
        self.assertIn(connection.sock.version(), {"TLSv1.2", "TLSv1.3"})
        connection.request("GET", "/vice/v1/status")
        response = connection.getresponse()
        self.assertEqual(401, response.status)
        self.assertNotIn(TOKEN, response.read().decode())
        connection.close()
        request = json.dumps(host()).encode()
        for _ in range(2):
            connection = self.connection()
            connection.request("POST", "/vice/v1/host", request, {"Authorization": "Bearer " + TOKEN, "Content-Type": "application/json"})
            response = connection.getresponse()
            self.assertEqual(200, response.status)
            value = json.loads(response.read())
            self.assertEqual("hosting", value["state"])
            self.assertNotIn(PASSWORD, json.dumps(value))
            connection.close()
        self.assertEqual(["host"], self.backend.calls)

    def test_san_mismatch_is_rejected(self):
        with self.assertRaises(ssl.SSLCertVerificationError) as error:
            self.memory_handshake("localhost")
        self.assertIn("Hostname mismatch", error.exception.verify_message)

    def test_duplicate_auth_and_framing_are_rejected_over_tls(self):
        for duplicate in ("Authorization", "Content-Length"):
            connection = self.verified_connection()
            connection.putrequest("POST", "/vice/v1/host")
            connection.putheader("Authorization", "Bearer " + TOKEN)
            connection.putheader("Content-Type", "application/json")
            connection.putheader("Content-Length", "0")
            connection.putheader(duplicate, "Bearer " + TOKEN if duplicate == "Authorization" else "0")
            connection.endheaders()
            response = connection.getresponse()
            self.assertEqual(401 if duplicate == "Authorization" else 400, response.status)
            response.read()
            connection.close()
        self.assertEqual([], self.backend.calls)

    def test_worker_capacity_rejects_without_spawning(self):
        held = 0
        try:
            for _ in range(8):
                self.assertTrue(self.server._slots.acquire(blocking=False))
                held += 1
            local, remote = socket.socketpair()
            try:
                remote.settimeout(2)
                self.server.process_request(local, ("127.0.0.1", 0))
                self.assertEqual(b"", remote.recv(1))
            finally:
                local.close()
                remote.close()
        finally:
            for _ in range(held):
                self.server._slots.release()

    def test_cli_constructs_fixed_backend_without_console_io(self):
        fake_module = types.ModuleType("tools.vice_runtime")
        fake_module.ViceRuntime = MagicMock(return_value=self.backend)
        token_file = Path(self.directory.name) / "pairing-token"
        token_file.write_text(TOKEN, encoding="ascii")
        fake_server = MagicMock()
        fake_server.serve_forever.side_effect = KeyboardInterrupt
        args = ["vice_companion", "--host", "127.0.0.1", "--console", "192.168.1.2", "--certificate", str(self.certificate),
                "--private-key", str(self.key), "--token-file", str(token_file)]
        with patch.dict("sys.modules", {"tools.vice_runtime": fake_module}), patch("sys.argv", args), \
                patch("tools.vice_companion.make_server", return_value=fake_server) as factory, contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, main())
            fake_module.ViceRuntime.assert_called_once_with("192.168.1.2")
            self.assertIs(self.backend, factory.call_args.args[-1])
            fake_server.server_close.assert_called_once()


if __name__ == "__main__":
    unittest.main()
