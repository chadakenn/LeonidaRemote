"""Offline display metadata only. No console I/O or live command values."""
import argparse
import hashlib
import html
import json
import re
import struct
import subprocess
import tempfile
from pathlib import Path

LOADER = '3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c'
MENU = 'db670f66e0e8378650a7a671eb27753aed8ca64594f85eff8e75e319fb4332c3'

def string_at(data, pos, limit=128):
    if not 0 <= pos < len(data): raise ValueError('String outside resource')
    end = data.index(0, pos, min(len(data), pos+limit+1))
    return html.unescape(data[pos:end].decode('utf-8'))

def extract(data, include_names=False):
    if len(data)!=8568568 or hashlib.sha256(data).hexdigest()!=LOADER: raise ValueError('Unsupported loader')
    menu=data[0x19720:0xacc10]
    if hashlib.sha256(menu).hexdigest()!=MENU: raise ValueError('Unsupported menu')
    dt=data[0x70db90:0x783590]
    anim=data[0xacc10:0x70db85]
    if dt[:4]!=b'LDT1' or anim[:4]!=b'LAN1': raise ValueError('Unexpected resource format')
    size,page_size,table_count=struct.unpack_from('<I4xII',dt,4)
    if (size,page_size,table_count)!=(len(dt),512,9): raise ValueError('Unexpected data header')
    start,count=struct.unpack_from('<II',dt,20+8*4)
    if start<1 or (start+count)*page_size>len(dt): raise ValueError('Invalid page range')
    names=[]
    for i in range(start,start+count):
        page=dt[i*page_size:(i+1)*page_size]
        n=struct.unpack_from('<H',page)[0]; pos=2
        for _ in range(n):
            pos+=4
            raw=string_at(page,pos,80)
            if not raw: raise ValueError('Empty model label')
            names.append(raw)
            pos=page.index(0,pos)+1
    if len(names)!=1664: raise ValueError('Unexpected model count')
    categories=[]; cursor=0
    for i in range(17):
        _,first,n,_=struct.unpack_from('<IHHI',menu,0x70ec0+i*12)
        offset=struct.unpack_from('<H',menu,0x78590+2*i)[0]
        if first!=cursor or n<1 or first+n>len(names): raise ValueError('Bad model category')
        row={'label':string_at(menu,0x77b70+offset),'count':n}
        if include_names: row['names']=names[first:first+n]
        categories.append(row); cursor+=n
    if cursor!=len(names): raise ValueError('Incomplete model categories')
    with tempfile.TemporaryDirectory() as tmp:
        p=Path(tmp)/'menu.elf'; p.write_bytes(menu)
        text=subprocess.check_output(['readelf','-rW',str(p)],text=True)
    relocs={int(a,16):int(b,16) for a,b in re.findall(r'^([0-9a-f]+)\s+\S+\s+R_X86_64_RELATIVE\s+([0-9a-f]+)',text,re.M)}
    def label(addr): return string_at(menu,relocs[addr]+0x1000)
    animation_labels=[label(0x578b8+i*64) for i in range(27)]
    counts=[]
    for s in animation_labels[7:21]:
        match=re.fullmatch(r'(.+) \((\d+)\)',s)
        if not match: raise ValueError('Unexpected animation label')
        counts.append({'label':match[1],'advertised_count':int(match[2])})
    wardrobe=[string_at(menu,0x6b1f0+struct.unpack_from('<I',menu,0x78560+4*i)[0]) for i in range(11)]
    outfit=[label(0x57548+i*64) for i in range(13)]
    return {'schema_version':1,'menu_version':'0.3 beta','loader_sha256':LOADER,'live_enabled':False,
            'model_count':len(names),'unique_display_names':len(set(names)), 'model_categories':categories,
            'wardrobe_groups':wardrobe,'wardrobe_roots':[label(0x59230+i*8) for i in range(3)],
            'outfit_menu_labels':outfit,'animation_categories':counts,'animation_menu_labels':animation_labels[:7]+animation_labels[21:],
            'animation_advertised_count_sum':sum(r['advertised_count'] for r in counts),
            'animation_resource_bytes':len(anim),'full_animation_records_decoded':False}

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('elf',type=Path);p.add_argument('--include-model-names',action='store_true');p.add_argument('--output',type=Path);a=p.parse_args()
    if a.elf.stat().st_size!=8568568: p.error('Unexpected loader size')
    result=json.dumps(extract(a.elf.read_bytes(),a.include_model_names),indent=2)+'\n'
    if a.output: a.output.write_text(result)
    else: print(result,end='')
if __name__=='__main__': main()
