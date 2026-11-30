"""Read-only v0.3 beta observer for a user-owned console on a trusted LAN."""
import argparse, hashlib, json, re, socket, struct, time
from pathlib import Path

MAGIC=0xFFAABBCC
SUCCESS=0x80000000
SIGNATURES=((0x539b,64,'5bc874039806721307165bcb6ce18a72140f01fd0d206ec1525482192f810cc6'),(0x54a9,48,'bfdb306c32aa32f48d6aef8944c9bd255a4ee7ed85b0a31c98dcf55f0d4e4be8'),(0x55b3,34,'2dbd7579dfcc896c0096e0fd0ba80174e58859c5a1babfb01133ad7aba4b085e'))

def parse_log(text):
    sessions=list(re.finditer(r'pid (\d+), title (\S+), build 01\.002\.001 ok',text))
    if not sessions: raise ValueError('No compatible loader session in log')
    session=sessions[-1]; tail=text[session.end():]
    images=re.findall(r'IMAGE (0x[0-9a-fA-F]+) B 0x[0-9a-fA-F]+ T 0x[0-9a-fA-F]+ ext 0x[0-9a-fA-F]+',tail)
    if len(images)!=1: raise ValueError('Expected exactly one IMAGE in latest session')
    pid=int(session[1]); base=int(images[0],16)
    if not 0<pid<2**31 or not 0x4000<=base<2**47 or base%0x1000: raise ValueError('Invalid session identity')
    return pid,session[2],base

class Observer:
    def __init__(self,sock): self.sock=sock
    def exact(self,n):
        out=bytearray()
        while len(out)<n:
            data=self.sock.recv(n-len(out))
            if not data: raise ConnectionError('Debugger disconnected')
            out.extend(data)
        return bytes(out)
    def request(self,opcode,body=b''):
        if opcode not in (0xBD000001,0xBDDD0006,0xBDAA0002): raise ValueError('Read-only commands only')
        self.sock.sendall(struct.pack('<III',MAGIC,opcode,len(body))+body)
    def status(self):
        if struct.unpack('<I',self.exact(4))[0]!=SUCCESS: raise RuntimeError('Debugger rejected request')
    def version(self):
        self.request(0xBD000001); n=struct.unpack('<I',self.exact(4))[0]
        if not 1<=n<=32 or self.exact(n).rstrip(b'\0')!=b'1.3': raise RuntimeError('Unsupported protocol version')
    def foreground(self):
        self.request(0xBDDD0006); self.status(); p=self.exact(140)
        return struct.unpack_from('<I',p)[0],p[4:20].split(b'\0')[0].decode('ascii'),p[124:140].split(b'\0')[0].decode('ascii')
    def _read(self,pid,base,off,n):
        allowed={(a,b) for a,b,_ in SIGNATURES}|{(0xa53e0,4),(0xa53c0,1),(0xa7f40,4)}
        if (off,n) not in allowed: raise ValueError('Not a profile field')
        self.request(0xBDAA0002,struct.pack('<IQI',pid,base+off,n)); self.status(); return self.exact(n)
    def snapshot(self,pid,title,base):
        if self.foreground()!=(pid,title,'01.002.001'): raise RuntimeError('Foreground session changed or incompatible')
        for off,n,digest in SIGNATURES:
            if hashlib.sha256(self._read(pid,base,off,n)).hexdigest()!=digest: raise RuntimeError('Menu signature mismatch; no state read')
        requested=struct.unpack('<I',self._read(pid,base,0xa53e0,4))[0]
        tracked=self._read(pid,base,0xa53c0,1)[0]
        override=struct.unpack('<I',self._read(pid,base,0xa7f40,4))[0]
        if self.foreground()!=(pid,title,'01.002.001'): raise RuntimeError('Foreground session changed during observation')
        return dict(god_requested_raw=requested,god_tracked_raw=tracked,ped_override_raw=override,mode='read-only',adapter_ready=False)

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('host'); p.add_argument('loader_log',type=Path); p.add_argument('--samples',type=int,default=30); args=p.parse_args()
    if not 1<=args.samples<=120: p.error('samples must be 1-120')
    if args.loader_log.stat().st_size>2_000_000: p.error('log too large')
    pid,title,base=parse_log(args.loader_log.read_text(errors='replace'))
    with socket.create_connection((args.host,744),timeout=3) as sock:
        obs=Observer(sock); obs.version()
        for i in range(args.samples):
            print(json.dumps(obs.snapshot(pid,title,base)),flush=True)
            if i+1<args.samples: time.sleep(1)

if __name__=='__main__': main()
