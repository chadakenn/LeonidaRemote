"""Extract display-only selection metadata from the user's original Leonida ELF.
No game communication, code execution, memory addresses or command values in output.
Requires GNU readelf. This parser is pinned to the inspected v0.3 beta build.
"""
import argparse
import hashlib
import json
import re
import struct
import subprocess
import tempfile
from pathlib import Path

LOADER = '3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c'
MENU = 'db670f66e0e8378650a7a671eb27753aed8ca64594f85eff8e75e319fb4332c3'

def extract(data):
    if hashlib.sha256(data).hexdigest() != LOADER:
        raise ValueError('Unsupported loader fingerprint')
    menu = data[0x19720:0xacc10]
    if hashlib.sha256(menu).hexdigest() != MENU:
        raise ValueError('Unsupported embedded menu fingerprint')
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / 'menu.elf'
        path.write_bytes(menu)
        relocs = {int(a,16):int(b,16) for a,b in re.findall(
            r'^([0-9a-f]+)\s+\S+\s+R_X86_64_RELATIVE\s+([0-9a-f]+)',
            subprocess.check_output(['readelf','-rW',str(path)],text=True),re.M)}
    def cstr(blob, offset):
        if not 0 <= offset < len(blob): raise ValueError('Invalid label offset')
        end = blob.index(b'\0', offset)
        if end-offset > 128: raise ValueError('Invalid label length')
        return blob[offset:end].decode('ascii')
    weather = [cstr(menu,relocs[0x50880+i*16]+0x1000) for i in range(14)]
    groups = [cstr(menu,relocs[0x5a0a8+i*16]+0x1000) for i in range(7)]
    text = menu[0x71310:0x71310+786]
    classes = []
    cursor = 0
    for i in range(24):
        start, count, label_offset, _ = struct.unpack_from('<HHII',menu,0x70460+12*i)
        if start != cursor or not 0 < count <= 327-start: raise ValueError('Invalid class range')
        names = []
        for j in range(start,start+count):
            offset = struct.unpack_from('<H',menu,0x6e150+16*j+14)[0]
            if offset: names.append(cstr(text,offset))
        classes.append({'label':cstr(text,label_offset),'count':count,'static_names':names,'runtime_names_pending':count-len(names)})
        cursor += count
    if cursor != 327: raise ValueError('Unexpected vehicle count')
    return {'schema_version':1,'menu_version':'0.3 beta','loader_sha256':LOADER,'menu_sha256':MENU,
            'live_enabled':False,'vehicle_classes':classes,'weather_presets':weather,'customization_groups':groups}

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('elf',type=Path); p.add_argument('--output',type=Path); a=p.parse_args()
    if a.elf.stat().st_size != 8568568: p.error('Unexpected loader size')
    result=json.dumps(extract(a.elf.read_bytes()),indent=2)+'\n'
    if a.output: a.output.write_text(result)
    else: print(result,end='')
if __name__=='__main__': main()
