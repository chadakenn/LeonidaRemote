"""Read-only readiness evidence for the pinned Leonida build; never enables commands."""
import argparse
import json
import socket
import struct
import time
from .locate_leonida import Locator, IMAGE_BASE, TITLE, VERSION

FIELDS = {'frame':0x84a40, 'script_frame':0x84a44, 'script_calls':0x84a78,
          'hook_ok':0x848f4, 'guard':0x86d60}
MASK = 0xffffffff

def classify(samples):
    def result(status):
        return dict(status=status, hook_activity_observed=status=='hook_activity_observed',
                    adapter_ready=False, live_enabled=False)
    if len(samples)<3: return result('insufficient_samples')
    if any(s['identity']!=samples[0]['identity'] for s in samples): return result('session_changed')
    if any(s['guard'] for s in samples): return result('guard_active')
    if any(s['hook_ok']!=1 for s in samples): return result('hook_not_healthy')
    if any(((s['frame']-s['script_frame']) & MASK) >= 60 for s in samples): return result('script_lag_or_inconsistent_sample')
    for a,b in zip(samples,samples[1:]):
        if any(not 0 < ((b[k]-a[k]) & MASK) < 2**31 for k in ('frame','script_frame','script_calls')):
            return result('activity_not_confirmed')
    return result('hook_activity_observed')

class ReadinessProbe(Locator):
    def sample(self):
        # Establish compatible protocol before any foreground or map request.
        self.version()
        ident=self.foreground()
        if ident[1:]!=(TITLE,VERSION): raise RuntimeError('Unsupported foreground game')
        if self.locate()['status']!='menu_identified': raise RuntimeError('Menu identity not verified')
        if self.foreground()!=ident: raise RuntimeError('Session changed')
        pid=ident[0]; maps=self.maps(pid)
        values={}
        for name,off in FIELDS.items():
            addr=IMAGE_BASE+off
            if not any(start<=addr and addr+4<=end and prot&1 for start,end,prot in maps):
                raise RuntimeError('Readiness field not mapped readable')
            self.request(0xBDAA0002,struct.pack('<IQI',pid,addr,4)); self.status()
            values[name]=struct.unpack('<I',self.exact(4))[0]
        if self.foreground()!=ident: raise RuntimeError('Session changed during sample')
        if self.locate()['status']!='menu_identified' or self.foreground()!=ident:
            raise RuntimeError('Menu identity changed during sample')
        return dict(values,identity=ident)

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('host'); args=p.parse_args()
    try:
        samples=[]
        for i in range(3):
            with socket.create_connection((args.host,744),timeout=3) as sock:
                samples.append(ReadinessProbe(sock).sample())
            if i<2: time.sleep(.5)
        print(json.dumps(classify(samples)))
    except (OSError,RuntimeError,ValueError) as exc:
        print(json.dumps(dict(status='diagnostic_failed',error=str(exc),hook_activity_observed=False,adapter_ready=False,live_enabled=False))); return 1
    return 0
if __name__=='__main__': raise SystemExit(main())
