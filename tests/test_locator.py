import hashlib
import struct
import unittest
from unittest.mock import patch
from tools import locate_leonida as loc, observe_leonida as obs

class FakeSocket:
    def __init__(self, data): self.data = bytearray(data); self.sent=[]
    def recv(self, n):
        n = min(n, 11, len(self.data)); b = bytes(self.data[:n]); del self.data[:n]; return b
    def sendall(self, data): self.sent.append(data)

OK=struct.pack('<I',obs.SUCCESS)
VER=struct.pack('<I',3)+b'1.3'
BASE=loc.IMAGE_BASE

def fg(pid=42,title=loc.TITLE,version=loc.VERSION):
    return OK+struct.pack('<I16s104x16s',pid,title.encode(),version.encode())

def mapping(start=BASE,end=BASE+0x10000,prot=5):
    return OK+struct.pack('<I32sQQQH',1,b'',start,end,0,prot)

class LocatorTests(unittest.TestCase):
    def setUp(self):
        self.code=b'fake menu fingerprint'
        sig=((0x1000,len(self.code),hashlib.sha256(self.code).hexdigest()),)
        for mod in (loc,obs):
            p=patch.object(mod,'SIGNATURES',sig);p.start();self.addCleanup(p.stop)
    def run_data(self,data):
        s=FakeSocket(data);return loc.Locator(s).locate(),s
    def test_match(self):
        r,s=self.run_data(VER+fg()+mapping()+OK+self.code+fg())
        self.assertEqual(r['status'],'menu_identified'); self.assertFalse(r['adapter_ready'])
        self.assertEqual(len(s.sent),5)
    def test_wrong_title(self):
        r,s=self.run_data(VER+fg(title='OTHER'));self.assertEqual(r['status'],'unsupported_game');self.assertEqual(len(s.sent),2)
    def test_wrong_version(self):
        r,s=self.run_data(VER+fg(version='02.000.000'));self.assertEqual(r['status'],'unsupported_game');self.assertEqual(len(s.sent),2)
    def test_no_map(self):
        r,s=self.run_data(VER+fg()+OK+struct.pack('<I',0));self.assertEqual(r['status'],'expected_code_mapping_missing');self.assertEqual(len(s.sent),3)
    def test_non_executable(self):
        r,s=self.run_data(VER+fg()+mapping(prot=1));self.assertEqual(r['status'],'expected_code_mapping_missing')
    def test_unreadable(self):
        r,s=self.run_data(VER+fg()+mapping(prot=4));self.assertEqual(r['status'],'expected_code_mapping_missing')
    def test_short_map(self):
        r,s=self.run_data(VER+fg()+mapping(end=BASE+0x1001));self.assertEqual(r['status'],'expected_code_mapping_missing')
    def test_mismatch(self):
        r,s=self.run_data(VER+fg()+mapping()+OK+b'x'*len(self.code));self.assertEqual(r['status'],'menu_fingerprint_mismatch')
    def test_session_changed(self):
        r,s=self.run_data(VER+fg()+mapping()+OK+self.code+fg(pid=43));self.assertEqual(r['status'],'session_changed')
    def test_bad_map_count(self):
        with self.assertRaises(RuntimeError): self.run_data(VER+fg()+OK+struct.pack('<I',loc.MAX_MAPS+1))
    def test_truncated(self):
        with self.assertRaises(ConnectionError): self.run_data(VER+fg()+mapping()[:-1])
    def test_bad_range(self):
        with self.assertRaises(RuntimeError): self.run_data(VER+fg()+mapping(end=BASE))
    def test_unsupported_protocol(self):
        with self.assertRaises(RuntimeError): self.run_data(struct.pack('<I',3)+b'2.0')

if __name__=='__main__': unittest.main()
