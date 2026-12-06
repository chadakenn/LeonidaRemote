"""Synthetic debugger and mailbox fixtures; no PS5 or session server connection."""
import hashlib
import struct
import unittest
from unittest.mock import patch

from tests.test_vice_mailbox import ConsoleFixture
from tools import vice_runtime as runtime
from tools.vice_mailbox import ViceMailbox, ROOT_POINTER, MAILBOX_OFFSET, STATUS_SIZE, REQUEST_SIZE

OK = struct.pack("<I", runtime.SUCCESS)
LOADER_PID, GAME_PID, LOADER_BASE = 7, 42, 0x400000


class FragmentedSocket:
    def __init__(self, data):
        self.data = bytearray(data)
        self.sent = []
        self.closed = False

    def recv(self, length):
        size = min(length, 3, len(self.data))
        value = bytes(self.data[:size])
        del self.data[:size]
        return value

    def sendall(self, data):
        self.sent.append(bytes(data))

    def close(self):
        self.closed = True


class WireTests(unittest.TestCase):
    def wire(self, data):
        sock = FragmentedSocket(data)
        with patch.object(runtime.socket, "create_connection", return_value=sock) as connect:
            wire = runtime._Wire("127.0.0.1")
            connect.assert_called_once_with(("127.0.0.1", 744), timeout=3)
        return wire, sock

    def test_fragmented_wire_layout_and_write_handshake(self):
        foreground = struct.pack("<I16s104x16s", GAME_PID, runtime.GAME[0].encode(), runtime.GAME[1].encode())
        processes = struct.pack("<32sI32sI", b"game-name", GAME_PID, b"loader-name", LOADER_PID)
        maps = struct.pack("<32sQQQH", b"map-name", LOADER_BASE, LOADER_BASE + 0x40000, 0, 5)
        data = struct.pack("<I", 4) + b"1.3\0" + OK + foreground + OK + struct.pack("<I", 2) + processes
        data += OK + struct.pack("<I", 1) + maps + OK + b"read" + OK + OK
        wire, sock = self.wire(data)
        wire.version()
        self.assertEqual((GAME_PID,) + runtime.GAME, wire.foreground())
        self.assertEqual([GAME_PID, LOADER_PID], wire.processes())
        self.assertEqual([(LOADER_BASE, LOADER_BASE + 0x40000, 5)], wire.maps(LOADER_PID))
        self.assertEqual(b"read", wire.read(GAME_PID, 0x1234, 4))
        wire.write(GAME_PID, 0x1234, b"fixture")
        wire.close()
        frames = [(0xBD000001, b""), (0xBDDD0006, b""), (0xBDAA0001, b""),
                  (0xBDAA0004, struct.pack("<I", LOADER_PID)),
                  (0xBDAA0002, struct.pack("<IQI", GAME_PID, 0x1234, 4)),
                  (0xBDAA0003, struct.pack("<IQI", GAME_PID, 0x1234, 7))]
        self.assertEqual([struct.pack("<III", runtime.MAGIC, op, len(body)) + body for op, body in frames] + [b"fixture"], sock.sent)
        self.assertTrue(sock.closed)
        self.assertEqual(b"", sock.data)

    def test_version_and_inventory_bounds_fail_without_retry(self):
        for raw in (struct.pack("<I", 0), struct.pack("<I", 33), struct.pack("<I", 3) + b"2.0"):
            wire, sock = self.wire(raw)
            with self.assertRaises(runtime.RuntimeErrorPrivate):
                wire.version()
            self.assertEqual(1, len(sock.sent))
        for method, count in (("processes", 0), ("processes", 257), ("maps", 200001)):
            wire, sock = self.wire(OK + struct.pack("<I", count))
            with self.assertRaises(runtime.RuntimeErrorPrivate):
                getattr(wire, method)(*[GAME_PID] if method == "maps" else [])
            self.assertEqual(1, len(sock.sent))

    def test_process_layout_filters_invalid_ids_and_maps_reject_bad_ranges(self):
        wire, _ = self.wire(OK + struct.pack("<I", 3) + b"".join(struct.pack("<32sI", b"name", pid) for pid in (0, 2**31, GAME_PID)))
        self.assertEqual([GAME_PID], wire.processes())
        for start, end in ((3, 3), (10, 9), (1, 2**47)):
            wire, _ = self.wire(OK + struct.pack("<I32sQQQH", 1, b"map", start, end, 0, 5))
            with self.assertRaises(runtime.RuntimeErrorPrivate):
                wire.maps(GAME_PID)

    def test_partial_disconnect_and_write_rejection_do_not_retry(self):
        wire, sock = self.wire(OK + b"pa")
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "disconnected"):
            wire.read(GAME_PID, 0x1234, 4)
        self.assertEqual(1, len(sock.sent))
        wire, sock = self.wire(struct.pack("<I", 0))
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "rejected"):
            wire.write(GAME_PID, 0x1234, b"private-fixture")
        self.assertEqual(1, len(sock.sent))
        wire, sock = self.wire(OK)
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "disconnected"):
            wire.write(GAME_PID, 0x1234, b"private-fixture")
        self.assertEqual(2, len(sock.sent))

    def test_complete_rejection_keeps_next_inventory_response_synchronized(self):
        data = struct.pack("<I", 0) + OK + struct.pack("<I32sQQQH", 1, b"fixture", LOADER_BASE, LOADER_BASE + 0x40000, 0, 5)
        wire, sock = self.wire(data)
        with self.assertRaises(runtime.DebuggerRejected):
            wire.maps(100)
        self.assertEqual([(LOADER_BASE, LOADER_BASE + 0x40000, 5)], wire.maps(LOADER_PID))
        self.assertEqual(2, len(sock.sent))
        self.assertEqual(b"", sock.data)


class RuntimeFixture:
    def __init__(self):
        self.console = ConsoleFixture()
        self.memory = {}
        self.identities = []
        self.menu_windows = []
        self.loader_windows = []
        for index, (offset, size, _) in enumerate(runtime.IDENTITY):
            value = bytes([10 + index]) * size
            self.identities.append((offset, size, hashlib.sha256(value).hexdigest()))
            self.memory[(GAME_PID, runtime.IMAGE_BASE + offset, size)] = value
        for index, (offset, size, _) in enumerate(runtime.WINDOWS["menu"]):
            value = bytes([30 + index]) * size
            self.menu_windows.append((offset, size, hashlib.sha256(value).hexdigest()))
            self.memory[(GAME_PID, runtime.IMAGE_BASE + offset, size)] = value
        for index, (offset, size, _) in enumerate(runtime.WINDOWS["loader"]):
            value = bytes([50 + index]) * size
            self.loader_windows.append((offset, size, hashlib.sha256(value).hexdigest()))
            self.memory[(LOADER_PID, LOADER_BASE + offset, size)] = value
        self.current_identity = (GAME_PID,) + runtime.GAME
        self.process_ids = [GAME_PID, LOADER_PID]
        self.corrupt = set()
        self.readonly = False
        self.wires = []
        self.before_read = None
        self.write_failure = None
        self.write_attempts = 0

    def factory(self, host):
        outer = self
        class Wire:
            def __init__(self):
                self.closed = False
                self.reads = []
            def version(self):
                pass
            def foreground(self):
                return outer.current_identity
            def processes(self):
                return list(outer.process_ids)
            def maps(self, pid):
                if pid == GAME_PID:
                    return [(runtime.IMAGE_BASE, runtime.IMAGE_BASE + 0x120000, 5),
                            (ROOT_POINTER, ROOT_POINTER + 8, 1),
                            (outer.console.address - MAILBOX_OFFSET, outer.console.address + 0x20000, 1 if outer.readonly else 3)]
                return [(LOADER_BASE, LOADER_BASE + 0x40000, 5)]
            def read(self, pid, address, size):
                key = (pid, address, size)
                self.reads.append(key)
                if outer.before_read:
                    outer.before_read(key)
                if key in outer.corrupt:
                    return bytes(size)
                if key in outer.memory:
                    return outer.memory[key]
                if pid == GAME_PID and (address == ROOT_POINTER or outer.console.address <= address < outer.console.address + 512):
                    return outer.console.read(address, size)
                return bytes(size)
            def write(self, pid, address, value):
                outer.write_attempts += 1
                if outer.write_failure == outer.write_attempts:
                    raise ConnectionError("Synthetic interrupted write")
                if pid != GAME_PID:
                    raise AssertionError("Write outside game process")
                outer.console.write(address, value)
            def close(self):
                self.closed = True
        wire = Wire()
        self.wires.append(wire)
        return wire

    def backend(self):
        backend = runtime.ViceRuntime("127.0.0.1", wire_factory=self.factory)
        console = self.console
        backend.mailbox = ViceMailbox(backend._read, backend._write, backend._verify,
                                      clock=lambda: console.t, sleep=console.sleep, timeout=0.5)
        return backend


class RuntimeTests(unittest.TestCase):
    def setUp(self):
        self.fixture = RuntimeFixture()
        identity = patch.object(runtime, "IDENTITY", tuple(self.fixture.identities))
        windows = patch.object(runtime, "WINDOWS", {"menu": tuple(self.fixture.menu_windows), "loader": tuple(self.fixture.loader_windows)})
        identity.start()
        windows.start()
        self.addCleanup(identity.stop)
        self.addCleanup(windows.stop)

    def test_full_runtime_guards_host_join_leave_and_strip_request_identity(self):
        backend = self.fixture.backend()
        self.assertEqual("idle", backend.status()["state"])
        host = backend.execute("host", dict(requestId="fixture-identity", name="Fixture", password="secret"))
        self.assertEqual(("hosting", "321", "confirmed"), (host["state"], host["sessionId"], host["operation"]))
        self.assertEqual("hosting", backend.status()["state"])
        self.assertEqual("idle", backend.execute("leave", dict(requestId="leave-fixture"))["state"])
        joined = backend.execute("join", dict(requestId="join-fixture", sessionId="123", password="secret"))
        self.assertEqual(("joined", "123", 2), (joined["state"], joined["sessionId"], joined["players"]))
        self.assertEqual([1, 3, 5, 4], self.fixture.console.operations)
        self.assertTrue(all(wire.closed for wire in self.fixture.wires))
        self.assertTrue(all((GAME_PID, runtime.IMAGE_BASE + offset, size) in self.fixture.wires[1].reads
                            for offset, size, _ in runtime.IDENTITY + runtime.WINDOWS["menu"]))
        self.assertTrue(all((LOADER_PID, LOADER_BASE + offset, size) in self.fixture.wires[1].reads
                            for offset, size, _ in runtime.WINDOWS["loader"]))

    def test_missing_loader_and_each_code_identity_mismatch_never_write(self):
        cases = [(GAME_PID, runtime.IMAGE_BASE + offset, size) for offset, size, _ in runtime.IDENTITY + runtime.WINDOWS["menu"]]
        cases += [(LOADER_PID, LOADER_BASE + offset, size) for offset, size, _ in runtime.WINDOWS["loader"]]
        for key in [None] + cases:
            fixture = self.fixture
            fixture.corrupt = {key} if key else set()
            fixture.process_ids = [GAME_PID, LOADER_PID] if key else [GAME_PID]
            backend = fixture.backend()
            with self.subTest(window=key):
                with self.assertRaises(runtime.RuntimeErrorPrivate):
                    backend.execute("host", dict(name="Fixture", password="secret"))
                self.assertEqual([], fixture.console.writes)
                self.assertTrue(fixture.wires[-1].closed)

    def test_changed_foreground_root_and_stale_writable_mapping_block_first_write(self):
        for change in ("foreground", "root", "mapping", "consumer"):
            fixture = self.fixture
            fixture.current_identity = (GAME_PID,) + runtime.GAME
            fixture.readonly = False
            fixture.corrupt.clear()
            fixture.console.root = fixture.console.address - MAILBOX_OFFSET
            backend = fixture.backend()
            class Attempt:
                def execute(self, operation, body):
                    if change == "foreground":
                        fixture.current_identity = (GAME_PID + 1,) + runtime.GAME
                    elif change == "root":
                        fixture.console.root += 0x1000
                    elif change == "mapping":
                        fixture.readonly = True
                    else:
                        offset, size, _ = runtime.WINDOWS["loader"][0]
                        fixture.corrupt.add((LOADER_PID, LOADER_BASE + offset, size))
                    backend._write(fixture.console.address + STATUS_SIZE, bytes(4))
            backend.mailbox = Attempt()
            with self.subTest(change=change):
                with self.assertRaises(runtime.RuntimeErrorPrivate):
                    backend.execute("leave", {})
                self.assertEqual([], fixture.console.writes)

    def test_foreground_change_during_fingerprints_is_caught_before_write(self):
        fixture = self.fixture
        backend = fixture.backend()
        class Attempt:
            def execute(self, operation, body):
                offset, size, _ = runtime.WINDOWS["loader"][-1]
                def change(key):
                    if key == (LOADER_PID, LOADER_BASE + offset, size):
                        fixture.current_identity = (GAME_PID + 1,) + runtime.GAME
                fixture.before_read = change
                backend._write(fixture.console.address + STATUS_SIZE, bytes(4))
        backend.mailbox = Attempt()
        with self.assertRaises(runtime.RuntimeErrorPrivate):
            backend.execute("leave", {})
        self.assertEqual([], fixture.console.writes)

    def test_allowlists_reject_arbitrary_reads_and_writes(self):
        backend = self.fixture.backend()
        backend.status()
        address = self.fixture.console.address
        for off, size in ((0, 4), (STATUS_SIZE, REQUEST_SIZE + 1), (STATUS_SIZE + 4, 4), (-1, STATUS_SIZE)):
            with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "Unreviewed read"):
                backend._read(address + off, size)
        request = address + STATUS_SIZE
        for off, size in ((0, 8), (4, 16), (16, 4), (0x20, 24), (0x38, 17), (-4, 4)):
            with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "Unreviewed write"):
                backend._write(request + off, bytes(size))
        self.assertEqual([], self.fixture.console.writes)

    def test_interrupted_publish_latches_mailbox_and_never_retries(self):
        fixture = self.fixture
        fixture.write_failure = 2
        backend = fixture.backend()
        with self.assertRaises(ConnectionError):
            backend.execute("join", dict(sessionId="123", password="secret"))
        self.assertEqual(1, len(fixture.wires))
        self.assertEqual(2, fixture.write_attempts)
        self.assertTrue(backend.mailbox.uncertain)
        with self.assertRaisesRegex(RuntimeError, "unknown"):
            backend.execute("join", dict(sessionId="123", password="secret"))
        self.assertEqual(2, fixture.write_attempts)
        self.assertEqual([], fixture.console.operations)

    def test_runtime_instance_change_and_busy_lock_reject_without_write(self):
        backend = self.fixture.backend()
        backend.status()
        self.fixture.current_identity = (GAME_PID + 1,) + runtime.GAME
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "instance changed"):
            backend.execute("leave", {})
        backend.lock.acquire()
        calls = len(self.fixture.wires)
        try:
            with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "pending"):
                backend.execute("leave", {})
            self.assertEqual(calls, len(self.fixture.wires))
        finally:
            backend.lock.release()
        self.assertEqual([], self.fixture.console.writes)

    def test_socket_creation_and_cleanup_failure_release_runtime_lock(self):
        backend = self.fixture.backend()
        def failed_factory(host):
            raise ConnectionError("Synthetic connect failure")
        backend.factory = failed_factory
        with self.assertRaises(ConnectionError):
            backend.status()
        self.assertIsNone(backend.wire)
        self.assertFalse(backend.lock.locked())
        fixture = self.fixture
        def close_failure_factory(host):
            wire = fixture.factory(host)
            def close():
                raise OSError("Synthetic close failure")
            wire.close = close
            return wire
        backend.factory = close_failure_factory
        with self.assertRaises(OSError):
            backend.status()
        self.assertIsNone(backend.wire)
        self.assertFalse(backend.lock.locked())
        self.assertEqual([], fixture.console.writes)

    def test_loader_discovery_candidate_bound_and_ambiguity(self):
        backend = self.fixture.backend()
        backend.wire = self.fixture.factory("127.0.0.1")
        backend.wire.processes = lambda: [LOADER_PID]
        backend.wire.maps = lambda pid: [(LOADER_BASE + i * 0x100000, LOADER_BASE + i * 0x100000 + 0x40000, 5) for i in range(257)]
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "discovery exceeds bound"):
            backend._discover()
        backend.wire.processes = lambda: [LOADER_PID, LOADER_PID]
        backend.wire.maps = lambda pid: [(LOADER_BASE, LOADER_BASE + 0x40000, 5)]
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "uniquely identified"):
            backend._discover()
        self.assertEqual([], self.fixture.console.writes)

    def test_discovery_skips_only_synchronized_denied_unrelated_processes(self):
        fixture = self.fixture
        denied = []
        def factory(host):
            wire = fixture.factory(host)
            maps, read = wire.maps, wire.read
            wire.processes = lambda: [100, 101, GAME_PID, LOADER_PID]
            def selective_maps(pid):
                if pid == 100:
                    denied.append("maps")
                    raise runtime.DebuggerRejected("Synthetic process access denial")
                return maps(pid)
            def selective_read(pid, address, size):
                if pid == 101:
                    denied.append("read")
                    raise runtime.DebuggerRejected("Synthetic candidate access denial")
                return read(pid, address, size)
            wire.maps, wire.read = selective_maps, selective_read
            return wire
        backend = runtime.ViceRuntime("127.0.0.1", wire_factory=factory)
        backend.mailbox = ViceMailbox(backend._read, backend._write, backend._verify,
                                      clock=lambda: fixture.console.t, sleep=fixture.console.sleep, timeout=0.5)
        self.assertEqual("idle", backend.status()["state"])
        self.assertEqual(["maps", "read"], denied)
        self.assertEqual((LOADER_PID, LOADER_BASE), backend.consumer)
        self.assertEqual([], fixture.console.writes)
        self.assertTrue(fixture.wires[-1].closed)
        backend = fixture.backend()
        backend.wire = fixture.factory("127.0.0.1")
        backend.wire.processes = lambda: [100, LOADER_PID]
        def disconnected(pid):
            raise runtime.RuntimeErrorPrivate("Synthetic debugger disconnected")
        backend.wire.maps = disconnected
        with self.assertRaisesRegex(runtime.RuntimeErrorPrivate, "disconnected"):
            backend._discover()


if __name__ == "__main__":
    unittest.main()
