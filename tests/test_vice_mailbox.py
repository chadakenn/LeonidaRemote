import struct
import unittest

from tools.vice_mailbox import ViceMailbox, MailboxError, parse_status, MAGIC, ROOT_POINTER, MAILBOX_OFFSET


class ConsoleFixture:
    """Controlled mailbox consumer; never connects to a PS5."""
    def __init__(self):
        self.root = 0x9201000000
        self.address = self.root + MAILBOX_OFFSET
        self.memory = bytearray(512)
        struct.pack_into("<IHH", self.memory, 0, MAGIC, 1, 0)
        self.memory[0x14] = 2
        self.t = 0.0
        self.valid = True
        self.alive = True
        self.consume = True
        self.failure = False
        self.failure_phase = 2
        self.active_result = True
        self.writes = []
        self.operations = []

    def read(self, address, length):
        if address == ROOT_POINTER:
            return struct.pack("<Q", self.root)
        off = address - self.address
        if off < 0 or off + length > len(self.memory):
            raise AssertionError("Unbounded read")
        return bytes(self.memory[off:off + length])

    def sleep(self, duration):
        self.t += duration
        if self.alive:
            struct.pack_into("<I", self.memory, 8, int(self.t * 10))

    def write(self, address, data):
        off = address - self.address
        if off < 0x180 or off + len(data) > 0x1C8:
            raise AssertionError("Unbounded write")
        self.writes.append((off, len(data)))
        self.memory[off:off + len(data)] = data
        if off == 0x180 and len(data) == 4:
            seq, = struct.unpack("<I", data)
            if seq & 1 or not self.consume:
                return
            op = self.memory[0x184]
            self.operations.append(op)
            struct.pack_into("<Ii", self.memory, 12, seq, -1 if self.failure else 0)
            if self.failure:
                self.memory[0x16] = 3
                self.memory[0x14] = self.failure_phase
            else:
                self.memory[0x16] = 0
            if not self.failure and op in (3, 4) and self.active_result:
                self.memory[0x14] = 4 if op == 3 else 5
                self.memory[0x17] = 1 if op == 3 else 2
                sid = 321 if op == 3 else struct.unpack_from("<I", self.memory, 0x188)[0]
                struct.pack_into("<I", self.memory, 0x18, sid)
            elif not self.failure and op == 5:
                self.memory[0x14] = 2
                self.memory[0x17] = 0
                struct.pack_into("<I", self.memory, 0x18, 0)

    def backend(self):
        return ViceMailbox(self.read, self.write, lambda: self.valid,
                           clock=lambda: self.t, sleep=self.sleep, timeout=0.5)


class ViceMailboxTests(unittest.TestCase):
    def test_host_uses_original_name_then_host_and_actual_id(self):
        console = ConsoleFixture()
        result = console.backend().execute("host", dict(name="Fixture", password="private-fixture"))
        self.assertEqual(console.operations, [1, 3])
        self.assertEqual((result["state"], result["sessionId"], result["operation"]), ("hosting", "321", "confirmed"))
        self.assertEqual(console.memory[0x185], 2)
        self.assertEqual(console.memory[0x1B8:0x1C8], bytes(16))
        self.assertNotIn("private-fixture", repr(result))

    def test_join_and_leave_require_original_completion(self):
        console = ConsoleFixture()
        backend = console.backend()
        result = backend.execute("join", dict(sessionId="4294967295", password="secret"))
        self.assertEqual((result["state"], result["sessionId"], result["players"]), ("joined", "4294967295", 2))
        result = backend.execute("leave", {})
        self.assertEqual((result["state"], result["sessionId"]), ("idle", None))
        self.assertEqual(console.operations, [4, 5])

    def test_timeout_blocks_any_automatic_or_manual_repeat(self):
        console = ConsoleFixture()
        console.consume = False
        backend = console.backend()
        with self.assertRaisesRegex(MailboxError, "unknown"):
            backend.execute("join", dict(sessionId="55", password="secret"))
        count = len(console.writes)
        with self.assertRaisesRegex(MailboxError, "unknown"):
            backend.execute("join", dict(sessionId="55", password="secret"))
        self.assertEqual(len(console.writes), count)
        self.assertEqual(backend.status()["operation"], "unknown")

    def test_wrong_password_failure_is_not_success(self):
        console = ConsoleFixture()
        console.failure = True
        backend = console.backend()
        result = backend.execute("join", dict(sessionId="55", password="secret"))
        self.assertEqual((result["operation"], result["state"], result["sessionId"]), ("failed", "idle", None))
        self.assertIn("code 3", result["message"])
        self.assertNotIn("secret", repr(result))
        self.assertFalse(backend.uncertain)
        self.assertEqual(console.memory[0x1B8:0x1C8], bytes(16))
        self.assertEqual(console.operations, [4])
        console.failure = False
        result = backend.execute("join", dict(sessionId="55", password="corrected"))
        self.assertEqual(result["operation"], "confirmed")
        self.assertEqual(console.operations, [4, 4])

    def test_original_rejection_with_ambiguous_state_keeps_write_latch(self):
        console = ConsoleFixture()
        console.failure = True
        console.failure_phase = 3
        backend = console.backend()
        with self.assertRaisesRegex(MailboxError, "unknown"):
            backend.execute("join", dict(sessionId="55", password="secret"))
        self.assertTrue(backend.uncertain)
        count = len(console.writes)
        with self.assertRaisesRegex(MailboxError, "unknown"):
            backend.execute("join", dict(sessionId="55", password="corrected"))
        self.assertEqual(len(console.writes), count)

    def test_acknowledged_request_without_active_session_is_unknown(self):
        console = ConsoleFixture()
        console.active_result = False
        backend = console.backend()
        with self.assertRaisesRegex(MailboxError, "unverified"):
            backend.execute("join", dict(sessionId="55", password="secret"))
        self.assertTrue(backend.uncertain)
        self.assertEqual(backend.status()["state"], "idle")
        self.assertEqual(backend.status()["operation"], "unknown")

    def test_concurrent_request_is_rejected_before_io(self):
        console = ConsoleFixture()
        backend = console.backend()
        backend.lock.acquire()
        try:
            with self.assertRaisesRegex(MailboxError, "pending"):
                backend.execute("join", dict(sessionId="55", password="secret"))
            self.assertEqual(console.writes, [])
        finally:
            backend.lock.release()

    def test_duplicates_and_console_pending_requests_are_rejected(self):
        console = ConsoleFixture()
        backend = console.backend()
        backend.execute("host", dict(name="Fixture", password="secret"))
        count = len(console.writes)
        with self.assertRaises(MailboxError):
            backend.execute("host", dict(name="Fixture", password="secret"))
        self.assertEqual(len(console.writes), count)
        console = ConsoleFixture()
        struct.pack_into("<I", console.memory, 0x180, 3)
        with self.assertRaisesRegex(MailboxError, "pending"):
            console.backend().execute("join", dict(sessionId="55", password="secret"))
        self.assertEqual(console.writes, [])

    def test_invalid_runtime_and_dead_heartbeat_never_write(self):
        for field in ("valid", "alive"):
            console = ConsoleFixture()
            setattr(console, field, False)
            with self.assertRaises(MailboxError):
                console.backend().execute("host", dict(name="Fixture", password="secret"))
            self.assertEqual(console.writes, [])

    def test_strict_input_bounds_and_operation_allowlist(self):
        cases = [("join", dict(sessionId=value, password="secret")) for value in ("0", "01", "4294967296", "1e2", "١", 55)]
        cases += [("host", dict(name="A" * 24, password="secret")),
                  ("host", dict(name="Fixture", password="x" * 17)),
                  ("host", dict(name="Fixture", password="line\nsecret")),
                  ("host", dict(name="Fixture", password="")),
                  ("host", dict(name="   ", password="secret")),
                  ("join", dict(sessionId="55", password="secret", retry=True)),
                  ("chat", dict(text="hello"))]
        for operation, body in cases:
            console = ConsoleFixture()
            with self.subTest(operation=operation, keys=list(body)):
                with self.assertRaises(MailboxError):
                    console.backend().execute(operation, body)
                self.assertEqual(console.writes, [])

    def test_parser_rejects_wrong_version_self_test_failure_and_player_expansion(self):
        for offset, value in ((0, 0), (4, 2), (6, 0x10), (0x14, 9), (0x17, 3)):
            console = ConsoleFixture()
            console.memory[offset] = value
            with self.assertRaises(MailboxError):
                parse_status(bytes(console.memory[:0x180]))

    def test_preexisting_active_session_does_not_invent_a_role(self):
        console = ConsoleFixture()
        console.memory[0x14] = 4
        console.memory[0x17] = 1
        struct.pack_into("<I", console.memory, 0x18, 321)
        result = console.backend().status()
        self.assertEqual(result["state"], "unknown")
        self.assertIsNone(result["sessionId"])

    def test_external_operation_invalidates_previously_known_session_role(self):
        console = ConsoleFixture()
        backend = console.backend()
        backend.execute("host", dict(name="Fixture", password="secret"))
        struct.pack_into("<I", console.memory, 12, 100)
        result = backend.status()
        self.assertEqual(result["state"], "unknown")
        self.assertIsNone(result["sessionId"])


if __name__ == "__main__":
    unittest.main()
