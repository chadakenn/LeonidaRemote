import unittest, threading, urllib.request, urllib.error, json
from http.server import ThreadingHTTPServer
from bridge import Simulator, handler_factory
class TestBridge(unittest.TestCase):
    def setUp(self):
        self.server=ThreadingHTTPServer(('127.0.0.1',0),handler_factory(Simulator(),'test-token'))
        self.thread=threading.Thread(target=self.server.serve_forever,daemon=True); self.thread.start()
        self.url='http://127.0.0.1:'+str(self.server.server_port)
    def tearDown(self): self.server.shutdown(); self.server.server_close(); self.thread.join()
    def request(self,path,body=None,auth=True):
        headers={'Authorization':'Bearer test-token'} if auth else {}
        req=urllib.request.Request(self.url+path,data=json.dumps(body).encode() if body is not None else None,headers=headers)
        with urllib.request.urlopen(req) as r: return json.load(r)
    def test_status(self): self.assertFalse(self.request('/api/v1/status')['ps5_connected'])
    def test_toggle(self): self.assertTrue(self.request('/api/v1/command',{'id':'player.god','value':True})['state']['player.god'])
    def test_action(self): self.assertEqual(self.request('/api/v1/command',{'id':'vehicle.repair'})['last_action'],'vehicle.repair')
    def test_auth(self):
        with self.assertRaises(urllib.error.HTTPError) as e: self.request('/api/v1/status',auth=False)
        self.assertEqual(e.exception.code,401)
    def test_bad_command(self):
        for body in [{'id':'unknown'},{'id':'player.god','value':'true'}]:
            with self.assertRaises(urllib.error.HTTPError) as e: self.request('/api/v1/command',body)
            self.assertEqual(e.exception.code,400)
if __name__=='__main__': unittest.main()
