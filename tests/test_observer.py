"""Offline tests: synthetic debugger responses; no network or game required."""
import hashlib
import struct
import unittest
from unittest.mock import patch
from tools import observe_leonida as obs

PID, TITLE, BASE = 123, 'TEST00001', 0x100000
LOG = f'pid {PID}, title {TITLE}, build 01.002.001 ok\nIMAGE {BASE:#x} B 0x200000 T 0x300000 ext 0x400000\n'
OK = struct.pack('<I', obs.SUCCESS)

def foreground(pid=PID, title=TITLE, version='01.002.001'):
    return OK + struct.pack('<I16s104x16s', pid, title.encode(), version.encode())

class FakeSocket:
    def __init__(self, data):
        self.data = bytearray(data)
        self.requests = []
    def recv(self, n):
        n = min(n, 3, len(self.data))
        result = bytes(self.data[:n]); del self.data[:n]
        return result
    def sendall(self, data):
        self.requests.append(data)

class ObserverTests(unittest.TestCase):
    def setUp(self):
        self.signature = b'test-only synthetic code bytes'
        self.profile = ((0x1000, len(self.signature), hashlib.sha256(self.signature).hexdigest()),)
        self.patcher = patch.object(obs, 'SIGNATURES', self.profile)
        self.patcher.start(); self.addCleanup(self.patcher.stop)
    def observer(self, data):
        sock = FakeSocket(data)
        return obs.Observer(sock), sock
    def snapshot_data(self, requested=1, tracked=1, override=0, end=None):
        return (foreground() + OK + self.signature + OK + struct.pack('<I', requested)
                + OK + bytes([tracked]) + OK + struct.pack('<I', override)
                + (foreground() if end is None else end))
    def test_log_parsing(self):
        self.assertEqual(obs.parse_log(LOG), (PID,TITLE,BASE))
    def test_log_duplicate_image_rejected(self):
        with self.assertRaises(ValueError): obs.parse_log(LOG + LOG.splitlines()[1])
    def test_log_invalid_base_rejected(self):
        with self.assertRaises(ValueError): obs.parse_log(LOG.replace('0x100000','0x100001'))
    def test_protocol_version(self):
        o,s = self.observer(struct.pack('<I',3)+b'1.3'); o.version()
        self.assertEqual(len(s.requests),1)
    def test_bad_version(self):
        o,_ = self.observer(struct.pack('<I',3)+b'2.0')
        with self.assertRaises(RuntimeError): o.version()
    def test_oversize_version(self):
        o,_ = self.observer(struct.pack('<I',1000000))
        with self.assertRaises(RuntimeError): o.version()
    def test_fragmented_snapshot(self):
        o,s = self.observer(self.snapshot_data())
        result=o.snapshot(PID,TITLE,BASE)
        self.assertEqual(result['god_requested_raw'],1)
        self.assertEqual(result['god_tracked_raw'],1)
        self.assertFalse(result['adapter_ready'])
        self.assertEqual(len(s.requests),6)
    def test_requested_and_tracked_remain_distinct(self):
        o,_ = self.observer(self.snapshot_data(requested=1,tracked=0,override=1))
        r=o.snapshot(PID,TITLE,BASE)
        self.assertEqual((r['god_requested_raw'],r['god_tracked_raw'],r['ped_override_raw']),(1,0,1))
    def test_incompatible_game_no_state_requests(self):
        o,s = self.observer(foreground(version='99.999.999'))
        with self.assertRaises(RuntimeError): o.snapshot(PID,TITLE,BASE)
        self.assertEqual(len(s.requests),1)
    def test_signature_mismatch_no_state_requests(self):
        o,s = self.observer(foreground()+OK+b'X'*len(self.signature))
        with self.assertRaises(RuntimeError): o.snapshot(PID,TITLE,BASE)
        self.assertEqual(len(s.requests),2)
    def test_game_restart_discards_snapshot(self):
        o,_ = self.observer(self.snapshot_data(end=foreground(pid=PID+1)))
        with self.assertRaises(RuntimeError): o.snapshot(PID,TITLE,BASE)
    def test_disconnection(self):
        o,_ = self.observer(foreground()[:10])
        with self.assertRaises(ConnectionError): o.snapshot(PID,TITLE,BASE)
    def test_debugger_rejection(self):
        o,_ = self.observer(b'\0'*4)
        with self.assertRaises(RuntimeError): o.snapshot(PID,TITLE,BASE)
    def test_unsupported_opcode_no_send(self):
        o,s = self.observer(b'')
        with self.assertRaises(ValueError): o.request(0)
        self.assertFalse(s.requests)
    def test_unknown_field_no_send(self):
        o,s = self.observer(b'')
        with self.assertRaises(ValueError): o._read(PID,BASE,0,8)
        self.assertFalse(s.requests)

if __name__=='__main__': unittest.main()
