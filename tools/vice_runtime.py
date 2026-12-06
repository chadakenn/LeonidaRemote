"""Fixed-console debugger transport for the original v0.6 ONL1 mailbox.

Only original code fingerprints and the bounded original data mailbox are read.
Only the mailbox request fields can be written. No original executable is patched.
The debugger itself must already be installed on an isolated, trusted private LAN.
"""
from __future__ import annotations

import hashlib
import socket
import struct
import threading

try:
    from .vice_companion import private_ipv4
    from .vice_mailbox import ViceMailbox, ROOT_POINTER, MAILBOX_OFFSET, STATUS_SIZE, REQUEST_SIZE
    from .verify_viceonline import WINDOWS
except ImportError:
    from vice_companion import private_ipv4
    from vice_mailbox import ViceMailbox, ROOT_POINTER, MAILBOX_OFFSET, STATUS_SIZE, REQUEST_SIZE
    from verify_viceonline import WINDOWS

MAGIC, SUCCESS = 0xFFAABBCC, 0x80000000
IMAGE_BASE = 0x9200400000
GAME = ("PPSA38500", "01.002.001")
IDENTITY = (
    (0x539B, 64, "0c09ea3e8c558aeaa49591a06488cfce2468f05ccf696435467cc838c14f2f22"),
    (0x54A9, 48, "d025b0ae82b482654a741fc1dc0dcd116d56d5c5a3379b967ecf4442570adead"),
    (0x55B3, 34, "f0fe96195095bfcf56bc24f39eccabd4642a57d6e75e3dab9b7eab09a577fcab"),
)


class RuntimeErrorPrivate(RuntimeError):
    pass


class DebuggerRejected(RuntimeErrorPrivate):
    """A complete rejection status was consumed; framing remains synchronized."""


class _Wire:
    def __init__(self, host):
        self.sock = socket.create_connection((host, 744), timeout=3)

    def close(self):
        self.sock.close()

    def exact(self, size):
        data = bytearray()
        while len(data) < size:
            part = self.sock.recv(size - len(data))
            if not part:
                raise RuntimeErrorPrivate("Debugger disconnected")
            data.extend(part)
        return bytes(data)

    def request(self, opcode, body=b""):
        self.sock.sendall(struct.pack("<III", MAGIC, opcode, len(body)) + body)

    def accepted(self):
        if struct.unpack("<I", self.exact(4))[0] != SUCCESS:
            raise DebuggerRejected("Debugger rejected request")

    def version(self):
        self.request(0xBD000001)
        size, = struct.unpack("<I", self.exact(4))
        if not 1 <= size <= 32 or self.exact(size).rstrip(b"\0") != b"1.3":
            raise RuntimeErrorPrivate("Unsupported debugger")

    def foreground(self):
        self.request(0xBDDD0006)
        self.accepted()
        raw = self.exact(140)
        return (struct.unpack_from("<I", raw)[0], raw[4:20].split(b"\0")[0].decode("ascii"),
                raw[124:140].split(b"\0")[0].decode("ascii"))

    def processes(self):
        self.request(0xBDAA0001)
        self.accepted()
        count, = struct.unpack("<I", self.exact(4))
        if not 0 < count <= 256:
            raise RuntimeErrorPrivate("Process inventory exceeds bound")
        # Original debugger process-list layout is name[32], uint32 pid.
        return [pid for _, pid in struct.iter_unpack("<32sI", self.exact(count * 36)) if 0 < pid < 2**31]

    def maps(self, pid):
        self.request(0xBDAA0004, struct.pack("<I", pid))
        self.accepted()
        count, = struct.unpack("<I", self.exact(4))
        if count > 200000:
            raise RuntimeErrorPrivate("Map inventory exceeds bound")
        result = [(start, end, protection) for _, start, end, _, protection in
                  struct.iter_unpack("<32sQQQH", self.exact(count * 58))]
        if any(not 0 <= start < end < 2**47 for start, end, _ in result):
            raise RuntimeErrorPrivate("Invalid mapping")
        return result

    def read(self, pid, address, size):
        self.request(0xBDAA0002, struct.pack("<IQI", pid, address, size))
        self.accepted()
        return self.exact(size)

    def write(self, pid, address, data):
        self.request(0xBDAA0003, struct.pack("<IQI", pid, address, len(data)))
        self.accepted()
        self.sock.sendall(data)
        self.accepted()


def mapped(ranges, address, size, protection):
    return any(start <= address and address + size <= end and flags & protection == protection
               for start, end, flags in ranges)


class ViceRuntime:
    """Discovers the loader by bounded code identity, never by an assumed process name.

    Every transaction and write rechecks the pinned loader consumer, game producer,
    foreground identity and helper mapping. A changed process/helper needs a fresh
    companion process after manual reconciliation. There are no automatic retries.
    """
    def __init__(self, host, *, wire_factory=_Wire):
        self.host = private_ipv4(host)
        self.factory = wire_factory
        self.lock = threading.Lock()
        self.identity = None
        self.consumer = None
        self.root = None
        self.wire = None
        self.game_maps = []
        self.loader_maps = []
        self.mailbox = ViceMailbox(self._read, self._write, self._verify)

    def _fingerprints(self, pid, base, ranges, windows):
        for offset, size, digest in windows:
            if not mapped(ranges, base + offset, size, 5):
                return False
            if hashlib.sha256(self.wire.read(pid, base + offset, size)).hexdigest() != digest:
                return False
        return True

    def _discover(self):
        matches = []
        examined = 0
        for pid in self.wire.processes():
            try:
                ranges = self.wire.maps(pid)
            except DebuggerRejected:
                continue
            for start, end, flags in ranges:
                if flags & 5 != 5 or end - start < 0x31683:
                    continue
                examined += 1
                if examined > 256:
                    raise RuntimeErrorPrivate("Loader discovery exceeds bound")
                try:
                    if self._fingerprints(pid, start, ranges, WINDOWS["loader"]):
                        matches.append((pid, start))
                except DebuggerRejected:
                    continue
        if len(matches) != 1:
            raise RuntimeErrorPrivate("Original ViceOnline loader consumer was not uniquely identified")
        return matches[0]

    def _verify(self):
        if self.wire.foreground() != self.identity:
            raise RuntimeErrorPrivate("Foreground changed")
        pid = self.identity[0]
        if not self._fingerprints(pid, IMAGE_BASE, self.game_maps, IDENTITY + WINDOWS["menu"]):
            raise RuntimeErrorPrivate("Original menu fingerprint mismatch")
        loader_pid, loader_base = self.consumer
        if not self._fingerprints(loader_pid, loader_base, self.loader_maps, WINDOWS["loader"]):
            raise RuntimeErrorPrivate("Original loader consumer fingerprint mismatch")
        if not mapped(self.game_maps, ROOT_POINTER, 8, 1):
            raise RuntimeErrorPrivate("Original helper is unavailable")
        root, = struct.unpack("<Q", self.wire.read(pid, ROOT_POINTER, 8))
        if root < 0x4000 or root & 7 or not mapped(self.game_maps, root + MAILBOX_OFFSET, STATUS_SIZE + REQUEST_SIZE, 3):
            raise RuntimeErrorPrivate("Original helper mapping is unavailable")
        if self.root is not None and root != self.root:
            raise RuntimeErrorPrivate("Original helper changed")
        if self.wire.foreground() != self.identity:
            raise RuntimeErrorPrivate("Foreground changed during verification")
        self.root = root
        return True

    def _read(self, address, size):
        mailbox = self.root + MAILBOX_OFFSET
        allowed = {(ROOT_POINTER, 8), (mailbox, STATUS_SIZE), (mailbox + STATUS_SIZE, REQUEST_SIZE), (mailbox + STATUS_SIZE, 4)}
        if (address, size) not in allowed or not mapped(self.game_maps, address, size, 1):
            raise RuntimeErrorPrivate("Unreviewed read")
        return self.wire.read(self.identity[0], address, size)

    def _write(self, address, data):
        request = self.root + MAILBOX_OFFSET + STATUS_SIZE
        if (address - request, len(data)) not in {(0, 4), (4, 12), (0x20, 40), (0x38, 16)}:
            raise RuntimeErrorPrivate("Unreviewed write")
        # Fresh mappings and code identities immediately before each mutation.
        self.game_maps = self.wire.maps(self.identity[0])
        self.loader_maps = self.wire.maps(self.consumer[0])
        self._verify()
        if not mapped(self.game_maps, address, len(data), 3):
            raise RuntimeErrorPrivate("Original request is not writable")
        self.wire.write(self.identity[0], address, data)

    def _transaction(self, operation=None, body=None):
        if not self.lock.acquire(blocking=False):
            raise RuntimeErrorPrivate("Another console operation is pending")
        try:
            self.wire = self.factory(self.host)
            self.wire.version()
            identity = self.wire.foreground()
            if not 0 < identity[0] < 2**31 or identity[1:] != GAME:
                raise RuntimeErrorPrivate("Unsupported foreground game")
            if self.identity is not None and identity != self.identity:
                raise RuntimeErrorPrivate("Console instance changed")
            self.identity = identity
            self.game_maps = self.wire.maps(identity[0])
            if not self._fingerprints(identity[0], IMAGE_BASE, self.game_maps, IDENTITY + WINDOWS["menu"]):
                raise RuntimeErrorPrivate("Unsupported original menu")
            if self.consumer is None:
                self.consumer = self._discover()
            self.loader_maps = self.wire.maps(self.consumer[0])
            self._verify()
            if operation is None:
                return self.mailbox.status()
            return self.mailbox.execute(operation, {key: value for key, value in body.items() if key != "requestId"})
        finally:
            try:
                if self.wire is not None:
                    self.wire.close()
            finally:
                self.wire = None
                self.lock.release()

    def status(self):
        return self._transaction()

    def execute(self, operation, body):
        return self._transaction(operation, body)
