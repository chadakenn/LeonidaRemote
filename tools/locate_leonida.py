"""Read-only automatic identification of the known Leonida v0.3 beta build."""
import argparse
import hashlib
import json
import socket
import struct
from .observe_leonida import Observer, MAGIC, SIGNATURES

TITLE = 'PPSA38500'
VERSION = '01.002.001'
# The inspected loader requires its hinted image allocation to match exactly.
IMAGE_BASE = 0x9200400000
MAPS = 0xBDAA0004
MAX_MAPS = 200000

class Locator(Observer):
    def maps(self, pid):
        if type(pid) is not int or not 0 < pid < 2**31:
            raise ValueError('Invalid PID')
        self.sock.sendall(struct.pack('<IIII', MAGIC, MAPS, 4, pid))
        self.status()
        count, = struct.unpack('<I', self.exact(4))
        if count > MAX_MAPS:
            raise RuntimeError('Map count exceeds limit')
        result = []
        for _, start, end, _, prot in struct.iter_unpack('<32sQQQH', self.exact(count * 58)):
            if not start < end:
                raise RuntimeError('Invalid map range')
            result.append((start, end, prot))
        return result

    def locate(self):
        self.version()
        identity = self.foreground()
        pid, title, version = identity
        def result(status):
            return {'mode': 'read-only', 'status': status, 'menu_fingerprint_match': status == 'menu_identified', 'adapter_ready': False, 'live_enabled': False}
        if (title, version) != (TITLE, VERSION) or not 0 < pid < 2**31:
            return result('unsupported_game')
        maps = self.maps(pid)
        # Check readability and executable permission before each signature window.
        for off, size, _ in SIGNATURES:
            addr = IMAGE_BASE + off
            if not any(start <= addr and addr + size <= end and prot & 5 == 5 for start, end, prot in maps):
                return result('expected_code_mapping_missing')
        for off, size, digest in SIGNATURES:
            if hashlib.sha256(self._read(pid, IMAGE_BASE, off, size)).hexdigest() != digest:
                return result('menu_fingerprint_mismatch')
        if self.foreground() != identity:
            return result('session_changed')
        return result('menu_identified')

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('host', help='Your own PS5 on a trusted isolated LAN')
    a = p.parse_args()
    try:
        with socket.create_connection((a.host, 744), timeout=3) as sock:
            print(json.dumps(Locator(sock).locate()))
    except (OSError, RuntimeError, ValueError) as exc:
        print(json.dumps({'mode':'read-only','status':'diagnostic_failed','error':str(exc),'adapter_ready':False,'live_enabled':False}))
        return 1
    return 0

if __name__ == '__main__':
    raise SystemExit(main())
