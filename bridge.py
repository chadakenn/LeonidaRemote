"""Development HTTP bridge. Mock only; does not connect to a console."""
import argparse, hmac, json, secrets, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

CATALOG = {'player.god': 'toggle', 'player.never_wanted': 'toggle', 'vehicle.god': 'toggle', 'vehicle.repair': 'action', 'world.teleport_waypoint': 'action'}
class Simulator:
    mode = 'simulator'
    def __init__(self):
        self.state = {k: False for k,v in CATALOG.items() if v == 'toggle'}
        self.last_action = None
        self.lock = threading.Lock()
    def status(self):
        with self.lock:
            return {'mode': self.mode, 'ps5_connected': False, 'state': dict(self.state), 'last_action': self.last_action}
    def execute(self, command):
        if not isinstance(command, dict) or command.get('id') not in CATALOG:
            raise ValueError('Unknown command')
        key = command['id']; kind = CATALOG[key]
        if kind == 'toggle' and type(command.get('value')) is not bool:
            raise ValueError('Toggle requires a boolean value')
        with self.lock:
            if kind == 'toggle': self.state[key] = command['value']
            else: self.last_action = key
        return self.status()

def handler_factory(backend, token):
    class Handler(BaseHTTPRequestHandler):
        def reply(self, status, data, content_type='application/json'):
            raw = json.dumps(data).encode() if content_type == 'application/json' else data
            self.send_response(status); self.send_header('Content-Type',content_type); self.send_header('Content-Length',str(len(raw))); self.send_header('Cache-Control','no-store'); self.end_headers(); self.wfile.write(raw)
        def authorized(self):
            if hmac.compare_digest(self.headers.get('Authorization',''), 'Bearer '+token): return True
            self.reply(401, {'error':'Pairing token required'}); return False
        def do_GET(self):
            if self.path == '/': self.reply(200,(Path(__file__).parent/'web'/'index.html').read_bytes(),'text/html; charset=utf-8')
            elif self.path == '/api/v1/status':
                if self.authorized(): self.reply(200,backend.status())
            else: self.reply(404,{'error':'Not found'})
        def do_POST(self):
            if self.path != '/api/v1/command': return self.reply(404,{'error':'Not found'})
            if not self.authorized(): return
            try:
                length=int(self.headers.get('Content-Length','0'))
                if not 0 < length <= 4096: raise ValueError('Invalid request size')
                data=json.loads(self.rfile.read(length)); result=backend.execute(data)
            except (ValueError, TypeError, KeyError): return self.reply(400,{'error':'Invalid command'})
            self.reply(200,result)
    return Handler

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('--host',default='127.0.0.1'); p.add_argument('--port',type=int,default=8765); args=p.parse_args()
    token=secrets.token_urlsafe(24)
    print(f'SIMULATOR ONLY | http://{args.host}:{args.port} | Pairing token: {token}',flush=True)
    ThreadingHTTPServer((args.host,args.port),handler_factory(Simulator(),token)).serve_forever()
if __name__=='__main__': main()
