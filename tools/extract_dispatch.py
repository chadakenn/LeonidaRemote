"""Extract static menu descriptor metadata; no console I/O or executable adapter."""
import argparse, collections, hashlib, json, re, struct, subprocess, tempfile
from pathlib import Path

LOADER='3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c'
MENU='db670f66e0e8378650a7a671eb27753aed8ca64594f85eff8e75e319fb4332c3'
PAGES='kMain kDebug kPreview kNested kTextures kTeleport kPlayer kNotify kEsp kWorld kWeatherPage kTime kMisc kPostFx kWater kVehicle kVehPaint kWeapon kSelf kStats kWantedPage kLayout kHotkeys kOfp kAnim kSpawner kPdBodyguard kFun'.split()
KINDS=['action','submenu','toggle','slider','selector','other','heading']

def require(ok,msg):
    if not ok: raise ValueError(msg)

def extract(data, include_rows=False):
    require(hashlib.sha256(data).hexdigest()==LOADER,'Unsupported loader')
    menu=data[0x19720:0xacc10]
    require(hashlib.sha256(menu).hexdigest()==MENU,'Unsupported menu')
    with tempfile.TemporaryDirectory() as d:
        p=Path(d)/'menu.elf';p.write_bytes(menu)
        symtext=subprocess.check_output(['readelf','-sW',str(p)],text=True)
        reloc=subprocess.check_output(['readelf','-rW',str(p)],text=True)
    symbols={};objects=collections.defaultdict(list)
    for line in symtext.splitlines():
        t=line.split()
        if len(t)>=8 and t[3]=='OBJECT':
            addr,size=int(t[1],16),int(t[2]);symbols[t[7]]=(addr,size);objects[addr].append(t[7])
    rel={int(a,16):int(b,16) for a,b in re.findall(r'^([0-9a-f]+)\s+\S+\s+R_X86_64_RELATIVE\s+([0-9a-f]+)',reloc,re.M)}
    def string(addr):
        p=addr+0x1000;require(0<=p<len(menu),'Bad string pointer')
        end=menu.index(0,p,min(p+1024,len(menu)))
        return menu[p:end].decode('utf-8')
    totals=collections.Counter();actions=set();action_rows=0;pages=[]
    for name in PAGES:
        addr,size=symbols[name];require(size%64==0,'Bad page size')
        counts=collections.Counter();rows=[]
        for a in range(addr,addr+size,64):
            r=menu[a+0x1000:a+0x1040];require(len(r)==64 and r[0]<len(KINDS),'Bad descriptor')
            k=KINDS[r[0]];counts[k]+=1;totals[k]+=1
            row={'label':string(rel[a+8]),'kind':k,'live_enabled':False}
            if r[0]==0 or (r[0]==4 and r[2]):
                actions.add(r[2]);action_rows+=1
                if r[0]==4: row['has_action_on_selection']=True
            if r[0] in (2,3,4):
                row['candidate_symbols']=objects.get(rel.get(a+16),[])
            if r[0]==3:
                lo,hi,step=struct.unpack_from('<iii',r,24)
                row['display_bounds']={'min':lo,'max':hi,'step':step}
            rows.append(row)
        page={'table':name,'count':size//64,'kinds':dict(counts)}
        if include_rows:page['rows']=rows
        pages.append(page)
    return {'schema_version':1,'loader_sha256':LOADER,'live_enabled':False,'entries':sum(totals.values()),'kinds':dict(totals),'action_rows':action_rows,'distinct_action_tags':len(actions),'pages':pages}

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('elf',type=Path);p.add_argument('--include-rows',action='store_true');p.add_argument('--output',type=Path,required=True);a=p.parse_args()
    a.output.write_text(json.dumps(extract(a.elf.read_bytes(),a.include_rows),indent=2)+'\n')
if __name__=='__main__': main()
