"""Private TLS transport for a separately qualified ViceOnline console backend.

This module supplies no console adapter and never substitutes simulated results.
Call make_server with a qualified backend, or select the fixed CLI console target.
Pairing tokens belong in a private file, never command arguments or invitations.
"""
from __future__ import annotations

import argparse
import hashlib
import hmac
import ipaddress
import json
from pathlib import Path
import re
import secrets
import socket
import ssl
import threading
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MAX_BODY = 2048
MAX_REQUESTS = 1024
RELEASE = "leonida-v0.6"
FIELDS = {"schema", "release", "availability", "state", "sessionId", "players", "operation", "message"}


def snapshot(*, availability="unavailable", state="unknown", session_id=None,
             players=None, operation=None, message="Console integration is unavailable."):
    return dict(schema=1, release=RELEASE, availability=availability, state=state,
                sessionId=session_id, players=players, operation=operation, message=message)


class UnavailableBackend:
    def status(self):
        return snapshot()

    def execute(self, operation, body):
        return snapshot(operation="failed")


def private_ipv4(value):
    """Require literal loopback or RFC1918 IPv4; no DNS, wildcard or link-local."""
    try:
        address = ipaddress.IPv4Address(value)
    except (ipaddress.AddressValueError, TypeError):
        raise ValueError("Use a private literal IPv4 address") from None
    ranges = ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8")
    if not any(address in ipaddress.IPv4Network(network) for network in ranges):
        raise ValueError("Use a private literal IPv4 address")
    return str(address)


def session_id(value):
    if (type(value) is not str or not value.isascii() or not value.isdecimal()
            or not 1 <= len(value) <= 10 or str(int(value)) != value or int(value) > 0xffffffff):
        raise ValueError("Invalid session ID")
    return value


def _text(value, limit):
    if (type(value) is not str or not 1 <= len(value) <= limit
            or not all(32 <= ord(c) <= 126 for c in value)):
        raise ValueError("Invalid text")


def validate_request(operation, value):
    expected = {"requestId"} | ({"name", "password"} if operation == "host" else
                              {"sessionId", "password"} if operation == "join" else set())
    if operation not in {"host", "join", "leave"} or type(value) is not dict or value.keys() != expected:
        raise ValueError("Invalid request")
    request_id = value["requestId"]
    if type(request_id) is not str or str(uuid.UUID(request_id)) != request_id:
        raise ValueError("Invalid request ID")
    if operation in {"host", "join"}:
        _text(value["password"], 16)
    if operation == "host":
        _text(value["name"], 23)
    elif operation == "join":
        session_id(value["sessionId"])
    return value


def _unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate field")
        result[key] = value
    return result


def _reject_constant(value):
    raise ValueError("Invalid JSON constant")


def decode_request(raw):
    if not 0 < len(raw) <= MAX_BODY:
        raise ValueError("Invalid request size")
    return json.loads(raw.decode("utf-8"), object_pairs_hook=_unique, parse_constant=_reject_constant)


def safe_snapshot(value, operation=None):
    """Validate status semantics and discard all backend-provided free-form text."""
    if (type(value) is not dict or value.keys() != FIELDS or type(value["schema"]) is not int
            or value["schema"] != 1 or value["release"] != RELEASE
            or value["availability"] not in {"unavailable", "ready"}
            or value["state"] not in {"idle", "hosting", "joined", "unknown"}
            or value["operation"] not in {None, "pending", "confirmed", "failed", "unknown"}):
        raise ValueError("Invalid backend result")
    state = value["state"]
    if state in {"hosting", "joined"}:
        session_id(value["sessionId"])
        if type(value["players"]) is not int or value["players"] not in {1, 2}:
            raise ValueError("Invalid player count")
        if value["operation"] in {"pending", "failed", "unknown"}:
            raise ValueError("Uncertain active session")
    elif value["sessionId"] is not None or value["players"] is not None:
        raise ValueError("Invalid inactive session")
    if value["availability"] == "unavailable" and (state != "unknown" or value["operation"] in {"pending", "confirmed"}):
        raise ValueError("Invalid unavailable result")
    if operation and value["operation"] == "confirmed" and state != {"host": "hosting", "join": "joined", "leave": "idle"}[operation]:
        raise ValueError("Unverified operation result")
    result = dict(value)
    result["message"] = ("Console integration is unavailable." if value["availability"] == "unavailable" else
                         "Result is uncertain. Check console status before another command." if value["operation"] == "unknown" else
                         "Request is pending; connection is not confirmed." if value["operation"] == "pending" else
                         "Console confirmed the operation." if value["operation"] == "confirmed" else
                         "Console rejected the operation." if value["operation"] == "failed" else
                         "Console status checked.")
    return result


class Companion:
    """One fixed backend, serialized operations, no retry and no secret retention.

    Request identity is bounded to this process lifetime. Never automatically restart
    after an uncertain write: reconcile the console first. Full caches fail closed.
    """
    def __init__(self, backend, token):
        if type(token) is not str or re.fullmatch(r"[A-Za-z0-9_-]{32,256}", token) is None:
            raise ValueError("Pairing token must contain 32-256 URL-safe characters")
        self.backend = backend
        self._authorization = ("Bearer " + token).encode("ascii")
        self._key = secrets.token_bytes(32)
        self._seen = {}
        self._lock = threading.Lock()
        self._uncertain = False

    def authorized(self, value):
        try:
            return hmac.compare_digest(value.encode("ascii"), self._authorization)
        except (AttributeError, UnicodeEncodeError):
            return False

    def call(self, operation=None, body=None):
        if operation is not None:
            validate_request(operation, body)
        if not self._lock.acquire(blocking=False):
            return 409, snapshot(operation="failed", message="Another console operation is in progress.")
        try:
            if operation is None:
                try:
                    return 200, safe_snapshot(self.backend.status())
                except Exception:
                    return 503, snapshot(message="Console status could not be verified.")
            serialized = json.dumps([operation, body], sort_keys=True, separators=(",", ":")).encode("utf-8")
            signature = hmac.new(self._key, serialized, hashlib.sha256).digest()
            request_id = body["requestId"]
            if request_id in self._seen:
                previous_signature, status, result = self._seen[request_id]
                if not hmac.compare_digest(previous_signature, signature):
                    return 409, snapshot(operation="failed", message="Conflicting request ID.")
                return status, dict(result)
            if self._uncertain:
                return 409, snapshot(operation="unknown", message="Previous result is uncertain. Reconcile on console before restarting the companion.")
            if len(self._seen) >= MAX_REQUESTS:
                return 409, snapshot(operation="failed", message="Request capacity reached. Reconcile on console before restarting the companion.")
            # Reserve the identity before handing the request to any console backend.
            result = snapshot(operation="unknown", message="Console result is uncertain. No automatic retry was made.")
            status = 503
            self._seen[request_id] = (signature, status, result)
            try:
                readiness = safe_snapshot(self.backend.status())
                if readiness["availability"] != "ready":
                    result = snapshot(operation="failed")
                elif (readiness["state"] == "unknown" or readiness["operation"] in {"pending", "unknown"}
                      or (operation in {"host", "join"} and readiness["state"] != "idle")
                      or (operation == "leave" and readiness["state"] not in {"hosting", "joined"})):
                    result = snapshot(operation="failed", message="Console state does not permit this operation.")
                    status = 409
                else:
                    result = safe_snapshot(self.backend.execute(operation, body), operation)
                    status = 200
            except Exception:
                self._uncertain = True
            if result["operation"] == "unknown":
                self._uncertain = True
            self._seen[request_id] = (signature, status, dict(result))
            return status, result
        finally:
            self._lock.release()


def handler_factory(companion):
    """Handler is separately exposed for loopback-only controlled transport tests."""
    class Handler(BaseHTTPRequestHandler):
        server_version = "ViceCompanion"
        sys_version = ""

        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def log_message(self, *args):
            pass

        def send_error(self, code, message=None, explain=None):
            self.reply(code, snapshot(message="Unsupported request."))

        def reply(self, status, value):
            raw = json.dumps(value, separators=(",", ":")).encode("utf-8")
            self.close_connection = True
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("Connection", "close")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(raw)

        def authorized(self):
            values = self.headers.get_all("Authorization", [])
            if len(values) == 1 and companion.authorized(values[0]):
                return True
            self.reply(401, snapshot(message="Pairing token required."))
            return False

        def do_GET(self):
            if not self.authorized():
                return
            if self.path != "/vice/v1/status":
                return self.reply(404, snapshot(message="Unsupported request."))
            status, value = companion.call()
            self.reply(status, value)

        def do_POST(self):
            if not self.authorized():
                return
            operation = {"/vice/v1/host": "host", "/vice/v1/join": "join", "/vice/v1/leave": "leave"}.get(self.path)
            if operation is None:
                # After authentication, consume only a small unambiguous body so
                # closing this unsupported request does not reset its 404 reply.
                # Unauthenticated bodies are deliberately never consumed.
                lengths = self.headers.get_all("Content-Length", [])
                if (len(lengths) == 1 and lengths[0].isascii() and lengths[0].isdecimal()
                        and len(lengths[0]) <= 5 and not self.headers.get_all("Transfer-Encoding")):
                    length = int(lengths[0])
                    if 0 < length <= MAX_BODY * 2:
                        try:
                            self.rfile.read(length)
                        except (OSError, socket.timeout):
                            pass
                return self.reply(404, snapshot(message="Unsupported request."))
            try:
                lengths = self.headers.get_all("Content-Length", [])
                types = self.headers.get_all("Content-Type", [])
                if (len(lengths) != 1 or not lengths[0].isascii() or not lengths[0].isdecimal()
                        or len(lengths[0]) > 5 or self.headers.get_all("Transfer-Encoding")):
                    raise ValueError("Invalid request framing")
                length = int(lengths[0])
                if not 0 < length <= MAX_BODY:
                    # Bounded draining lets clients receive the 400 response
                    # instead of a TCP reset on small oversized requests.
                    if 0 < length <= MAX_BODY * 2:
                        self.rfile.read(length)
                    raise ValueError("Invalid request size")
                raw = self.rfile.read(length)
                if len(raw) != length or types != ["application/json"]:
                    raise ValueError("Incomplete request")
                status, value = companion.call(operation, decode_request(raw))
            except (ValueError, TypeError, UnicodeError, RecursionError, socket.timeout):
                return self.reply(400, snapshot(message="Invalid request."))
            self.reply(status, value)
    return Handler


class PrivateServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = False

    def __init__(self, *args, **kwargs):
        self._slots = threading.BoundedSemaphore(8)
        super().__init__(*args, **kwargs)

    def process_request(self, request, client_address):
        if not self._slots.acquire(blocking=False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request, client_address)
        except Exception:
            self._slots.release()
            raise

    def process_request_thread(self, request, client_address):
        try:
            super().process_request_thread(request, client_address)
        finally:
            self._slots.release()

    def handle_error(self, request, client_address):
        # HTTPServer's default traceback includes a private peer address.
        pass


def make_server(host, port, certificate, private_key, token, backend=None):
    host = private_ipv4(host)
    if type(port) is not int or not 0 <= port <= 65535:
        raise ValueError("Invalid port")
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(str(certificate), str(private_key))
    companion = Companion(backend if backend is not None else UnavailableBackend(), token)
    server = PrivateServer((host, port), handler_factory(companion))
    try:
        # Delay handshakes to per-connection workers, which set a socket timeout.
        server.socket = context.wrap_socket(server.socket, server_side=True, do_handshake_on_connect=False)
    except Exception:
        server.server_close()
        raise
    return server


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", required=True, type=private_ipv4)
    parser.add_argument("--port", type=int, default=8766)
    parser.add_argument("--certificate", type=Path, required=True)
    parser.add_argument("--private-key", type=Path, required=True)
    parser.add_argument("--token-file", type=Path, required=True)
    parser.add_argument("--console", type=private_ipv4, help="Fixed private PS5 debugger target; enables the separately qualified backend")
    args = parser.parse_args()
    try:
        if not 1 <= args.port <= 65535:
            raise ValueError("Invalid port")
        if not 32 <= args.token_file.stat().st_size <= 258:
            raise ValueError("Invalid token file")
        token = args.token_file.read_text(encoding="ascii").rstrip("\r\n")
        backend = None
        if args.console:
            if __package__:
                from .vice_runtime import ViceRuntime
            else:
                from vice_runtime import ViceRuntime
            backend = ViceRuntime(args.console)
        server = make_server(args.host, args.port, args.certificate, args.private_key, token, backend)
    except (OSError, ValueError, UnicodeError, ImportError, RuntimeError):
        parser.exit(2, "Companion setup failed. Check the private certificate, key, token file and bind configuration.\n")
    print("Private TLS companion started. Console operations require runtime verification." if args.console else
          "Private TLS companion started. Console backend is unavailable; no console commands are enabled.", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
