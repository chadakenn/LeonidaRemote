"""Validate catalog structure and optionally check the user-supplied original ELF."""
import argparse, hashlib, json, re, subprocess, tempfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--elf',type=Path)
    args=parser.parse_args()
    p=json.loads((ROOT/'profiles/leonida-v0.3-beta.json').read_text())
    rows=p['features']
    def check(condition,message):
        if not condition: raise SystemExit(message)
    check(p['schema_version']==1,'Unknown profile schema')
    check(len(rows)==len({r['id'] for r in rows}),'Duplicate IDs')
    for r in rows:
        check(r['live_enabled'] is False,'Unverified live command: '+r['id'])
        check(r['kind'] in ('toggle','action','parameter'),'Invalid kind')
        check(r['evidence'] in ('label-and-symbol','code-reference'),'Invalid evidence')
    check({'player.god','player.never_wanted','vehicle.god','vehicle.repair','world.teleport_waypoint'} <= {r['id'] for r in rows},'Missing existing API ID')
    if args.elf:
        data=args.elf.read_bytes()
        check(hashlib.sha256(data).hexdigest()==p['loader_sha256'],'Unsupported loader')
        menu=data[0x19720:0xacc10]
        check(hashlib.sha256(menu).hexdigest()==p['menu_sha256'],'Unsupported embedded menu')
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'menu.elf'; path.write_bytes(menu)
            labels=set(subprocess.check_output(['strings','-n','4',str(path)],text=True).splitlines())
            sym=set()
            for line in subprocess.check_output(['readelf','-sW',str(path)],text=True).splitlines():
                cols=line.split()
                if len(cols)>=8 and cols[0].endswith(':'): sym.add(cols[7])
            missing=[]
            for r in rows:
                if r['label'] not in labels: missing.append(r['id']+': label '+r['label'])
                for s in r['candidate_symbols']:
                    if s not in sym: missing.append(r['id']+': symbol '+s)
            check(not missing,'Missing evidence: '+ '; '.join(missing))
    print(f'Validated {len(rows)} disabled feature candidates')
if __name__=='__main__': main()
