import http.client
import json
import pathlib
import secrets
import socket
import subprocess
import time
import unittest

HERE = pathlib.Path(__file__).resolve().parent
TOKEN = secrets.token_urlsafe(24)

class ProbeTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.proc = subprocess.Popen([str(HERE / 'build/probe-host'), TOKEN], stderr=subprocess.DEVNULL)
        try:
            for _ in range(50):
                if cls.proc.poll() is not None: raise RuntimeError('probe exited')
                try:
                    with socket.create_connection(('127.0.0.1', 8765), timeout=.1): pass
                    return
                except OSError: time.sleep(.05)
            raise RuntimeError('probe did not start')
        except BaseException:
            cls.proc.terminate(); cls.proc.wait(); raise

    @classmethod
    def tearDownClass(cls):
        cls.proc.terminate(); cls.proc.wait(timeout=5)

    def request(self, method, path, token=TOKEN):
        c = http.client.HTTPConnection('127.0.0.1', 8765, timeout=4)
        try:
            c.request(method, path, headers={'Authorization': 'Bearer '+token} if token else {})
            r = c.getresponse(); return r.status, json.loads(r.read())
        finally: c.close()

    def test_status(self):
        status, body = self.request('GET', '/api/v1/status')
        self.assertEqual(status, 200)
        self.assertEqual(body['mode'], 'native-probe')
        self.assertFalse(body['adapter_ready'])
        self.assertFalse(body['ps5_connected'])
    def test_missing_token(self): self.assertEqual(self.request('GET', '/api/v1/status', '')[0], 401)
    def test_wrong_token(self): self.assertEqual(self.request('GET', '/api/v1/status', 'wrong')[0], 401)
    def test_commands_disabled(self): self.assertEqual(self.request('POST', '/api/v1/command')[0], 503)
    def test_unknown_route(self): self.assertEqual(self.request('GET', '/nope')[0], 404)
    def test_invalid_startup_token(self):
        p = subprocess.run([str(HERE / 'build/probe-host'), 'short'], capture_output=True, timeout=3)
        self.assertEqual(p.returncode, 2)

if __name__ == '__main__': unittest.main(verbosity=2)
