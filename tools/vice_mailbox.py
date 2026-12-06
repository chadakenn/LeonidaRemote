"""Bounded v0.6 ONL1 interoperability; no sockets, discovery or multiplayer protocol.

The owning private bridge MUST validate the foreground game, original loader/menu
fingerprints and readable/writable helper mapping in verify_runtime. This module
never treats acknowledgement of a submitted request as a connected session.
"""
from __future__ import annotations

from dataclasses import dataclass
import struct
import threading
import time

ROOT_POINTER = 0x9200000800
MAILBOX_OFFSET = 0xFD20
MAGIC = 0x314C4E4F
STATUS_SIZE = 0x180
REQUEST_SIZE = 0x80
ACTIVE_PHASES = (4, 5, 6, 7)


class MailboxError(RuntimeError):
    """A deliberately credential-free diagnostic."""


class ConfirmedRejection(MailboxError):
    """Original negative result correlated to this request; state still needs review."""
    def __init__(self, address, status):
        super().__init__("Original ViceOnline operation failed (code %d)" % status.error)
        self.address = address
        self.status = status


@dataclass(frozen=True)
class ViceMailboxStatus:
    heartbeat: int
    acknowledged: int
    result: int
    phase: int
    error: int
    players: int
    session_id: int

    @property
    def active(self):
        return self.phase in ACTIVE_PHASES and self.session_id != 0


def parse_status(raw):
    if len(raw) != STATUS_SIZE:
        raise MailboxError("Incomplete console status")
    magic, version, flags = struct.unpack_from("<IHH", raw)
    if magic != MAGIC or version != 1 or flags & 0x10:
        raise MailboxError("Unsupported or disabled ViceOnline runtime")
    heartbeat, acknowledged, result = struct.unpack_from("<IIi", raw, 8)
    phase, _, error, players = raw[0x14:0x18]
    session_id = struct.unpack_from("<I", raw, 0x18)[0]
    if phase > 8 or players > 2 or acknowledged & 1:
        raise MailboxError("Unsupported ViceOnline state")
    return ViceMailboxStatus(heartbeat, acknowledged, result, phase, error, players, session_id)


def _ascii(value, limit, label):
    if not isinstance(value, str) or not 1 <= len(value) <= limit:
        raise MailboxError("Invalid " + label)
    if any(not 0x20 <= ord(c) <= 0x7E for c in value):
        raise MailboxError("Invalid " + label)
    return value.encode("ascii")


class ViceMailbox:
    """Single owner of original requests; no automatic operation retries.

    read(address, length), write(address, bytes), verify_runtime() are supplied by
    a bridge restricted to one configured console. verify_runtime must return
    True only for an unchanged, fingerprinted foreground instance. Read polling
    is bounded. Any uncertain publish blocks further writes for this instance.
    """
    def __init__(self, read, write, verify_runtime, *, clock=time.monotonic,
                 sleep=time.sleep, timeout=12.0):
        if not 0 < timeout <= 30:
            raise ValueError("Invalid operation timeout")
        self.read, self.write, self.verify_runtime = read, write, verify_runtime
        self.clock, self.sleep, self.timeout = clock, sleep, timeout
        self.lock = threading.Lock()
        self.uncertain = False
        self.role = None
        self.role_session_id = None
        self.role_acknowledgement = None
        self.role_address = None

    def _guard(self):
        if self.verify_runtime() is not True:
            raise MailboxError("Console version or foreground identity changed")
        root_raw = self.read(ROOT_POINTER, 8)
        if len(root_raw) != 8:
            raise MailboxError("Console helper is unavailable")
        root, = struct.unpack("<Q", root_raw)
        if root < 0x4000 or root >= 2**47 or root & 7:
            raise MailboxError("Console helper is unavailable")
        return root + MAILBOX_OFFSET

    def _snapshot(self):
        address = self._guard()
        first = self.read(address, STATUS_SIZE)
        second = self.read(address, STATUS_SIZE)
        if first != second or self._guard() != address:
            raise MailboxError("Console status changed during observation")
        return address, parse_status(second)

    def _live(self):
        address, before = self._snapshot()
        deadline = self.clock() + 1.6
        while self.clock() < deadline:
            self.sleep(0.1)
            after_address, after = self._snapshot()
            if after_address != address:
                raise MailboxError("Console helper changed")
            if after.heartbeat != before.heartbeat:
                return address, after
        raise MailboxError("ViceOnline loader is not responding")

    def _view(self, status, operation=None, message="Console status observed"):
        if (not status.active or status.session_id != self.role_session_id or
                status.acknowledged != self.role_acknowledgement):
            self.role = None
        state = "unknown" if status.active else "idle" if status.phase in (0, 1, 2) else "unknown"
        if status.active and self.role:
            state = self.role
        return dict(schema=1, release="leonida-v0.6", availability="ready",
                    state=state, sessionId=str(status.session_id) if status.active and self.role else None,
                    players=status.players if status.active and self.role and status.players in (1, 2) else None,
                    operation=operation, message=message)

    def status(self):
        with self.lock:
            address, status = self._live()
            if address != self.role_address:
                self.role = None
            return self._view(status, "unknown" if self.uncertain else None,
                              "Outcome unknown; verify the original session screen" if self.uncertain else "Console status observed")

    def _submit(self, address, before, opcode, session_id=0, secret=b"", name=b""):
        request_address = address + STATUS_SIZE
        old = self.read(request_address, REQUEST_SIZE)
        if len(old) != REQUEST_SIZE:
            raise MailboxError("Incomplete console request state")
        seq, = struct.unpack_from("<I", old)
        if seq & 1 or seq != before.acknowledged or before.result == 1:
            raise MailboxError("Another ViceOnline operation is pending")
        # Preserve menu-owned keyboard flags and helper/resource lifetime fields.
        request = bytearray(old)
        odd = seq | 1
        final = (odd + 1) & 0xFFFFFFFF
        if final == 0:
            raise MailboxError("Restart the console menu before another operation")
        struct.pack_into("<I", request, 0, odd)
        request[4], request[5], request[7] = opcode, 2, 1 if secret else 0
        struct.pack_into("<I", request, 8, session_id)
        struct.pack_into("<I", request, 12, 0x1A48014C)
        request[0x20:0x38] = name.ljust(24, b"\0")
        request[0x38:0x48] = secret.ljust(16, b"\0")
        if self._guard() != address or self.read(request_address, REQUEST_SIZE) != old:
            raise MailboxError("Console request state changed")
        published = False
        self.uncertain = True
        try:
            self.write(request_address, struct.pack("<I", odd))
            self.write(request_address + 4, request[4:0x10])
            self.write(request_address + 0x20, request[0x20:0x48])
            if self._guard() != address or self.read(request_address, 4) != struct.pack("<I", odd):
                raise MailboxError("Console request ownership changed")
            self.write(request_address, struct.pack("<I", final))
            published = True
            deadline = self.clock() + self.timeout
            while self.clock() < deadline:
                self.sleep(0.1)
                now_address, now = self._snapshot()
                if now_address != address:
                    raise MailboxError("Console helper changed")
                if now.acknowledged == final and now.result != 1:
                    if now.result != 0:
                        if now.result < 0:
                            self.uncertain = False
                            raise ConfirmedRejection(address, now)
                        raise MailboxError("Unsupported console result; session state is unknown")
                    self.uncertain = False
                    return now
                # Any competing acknowledged request destroys correlation.
                if now.acknowledged not in (before.acknowledged, final):
                    raise MailboxError("Another console operation replaced this request")
            raise MailboxError("Console operation timed out; result is unknown")
        finally:
            request[:] = b"\0" * len(request)
            # Clear only our credential slot after acknowledgement. Never erase
            # a pending request that the original loader may still be copying.
            if published and not self.uncertain:
                if self._guard() == address and self.read(request_address, 4) == struct.pack("<I", final):
                    self.write(request_address + 0x38, bytes(16))

    def execute(self, operation, body):
        if not isinstance(body, dict):
            raise MailboxError("Invalid operation")
        if operation not in ("host", "join", "leave"):
            raise MailboxError("Unsupported ViceOnline operation")
        expected = {"host": {"name", "password"}, "join": {"sessionId", "password"}, "leave": set()}[operation]
        if set(body) != expected:
            raise MailboxError("Invalid operation fields")
        name = _ascii(body["name"], 23, "session name") if operation == "host" else b""
        if operation == "host" and not name.strip():
            raise MailboxError("Invalid session name")
        secret = _ascii(body["password"], 16, "session password") if operation != "leave" else b""
        session_id = 0
        if operation == "join":
            value = body["sessionId"]
            if not isinstance(value, str) or not value.isascii() or not value.isdecimal() or value.startswith("0") or len(value) > 10 or not 0 < int(value) < 2**32:
                raise MailboxError("Invalid session ID")
            session_id = int(value)
        if not self.lock.acquire(blocking=False):
            raise MailboxError("Another ViceOnline operation is pending")
        try:
            if self.uncertain:
                raise MailboxError("Previous outcome unknown; verify the original session screen")
            address, before = self._live()
            if operation != "leave" and (before.active or before.phase not in (0, 1, 2)):
                raise MailboxError("Leave the existing session before creating or joining")
            if operation == "host":
                before = self._submit(address, before, 1, name=name)
            opcode = {"host": 3, "join": 4, "leave": 5}[operation]
            result = self._submit(address, before, opcode, session_id, secret)
            if operation == "leave":
                if result.active or result.session_id:
                    self.uncertain = True
                    raise MailboxError("Leave was acknowledged; session exit is unverified")
                self.role = None
            else:
                if not result.active or (operation == "join" and result.session_id != session_id):
                    self.uncertain = True
                    raise MailboxError("Request acknowledged; active session is unverified")
                self.role = "hosting" if operation == "host" else "joined"
                self.role_session_id = result.session_id
                self.role_acknowledgement = result.acknowledged
                self.role_address = address
            return self._view(result, "confirmed", "Original console session state verified")
        except ConfirmedRejection as rejection:
            # A known refusal (for example wrong ID/password) permits a fresh,
            # explicit user request only after re-observing the same completed
            # result and an idle console. Unknown results remain write-blocked.
            self.uncertain = True
            current_address, current = self._snapshot()
            if (current_address != rejection.address or
                    current.acknowledged != rejection.status.acknowledged or
                    current.result != rejection.status.result or
                    current.phase not in (0, 1, 2) or current.session_id or current.players):
                raise MailboxError("Console rejected the request; current session state is unknown") from None
            self.uncertain = False
            return self._view(current, "failed", "Original console rejected the operation (code %d)" % current.error)
        finally:
            secret = b""
            self.lock.release()
