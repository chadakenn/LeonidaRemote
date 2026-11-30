"""Decode display resources from a user-supplied v0.3 beta ELF, offline only."""
import argparse
import hashlib
import json
import struct
from pathlib import Path

FINGERPRINT = '3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c'
LAYOUTS = [(4,1),(8,1),(24,2),(24,2),(4,1),(0,1),(8,1),(4,1),(4,1)]
TABLES = ['wardrobe_labels','outfit_like_labels','location_like_labels','collectible_like_labels','character_labels','blip_labels','hud_like_labels','screen_effect_like_labels','wardrobe_variant_like_labels']

def require(ok, msg):
    if not ok: raise ValueError(msg)

def label(raw):
    return raw.split(b'\0',1)[0].decode('utf-8')

def decode(data, full=False):
    require(hashlib.sha256(data).hexdigest()==FINGERPRINT,'Unsupported loader fingerprint')
    a=data[0xacc10:0x70db85]; d=data[0x70db90:0x783590]; s=data[0x783590:0x821570]
    require((a[:4],d[:4],s[:4])==(b'LAN1',b'LDT1',b'LSP1'),'Resource magic mismatch')
    ver,n,off,idxn,idxoff,pooloff,size=struct.unpack_from('<7I',a,4)
    require(ver==1 and off==64 and off+n*32==idxoff and idxoff+idxn*8==pooloff and size==len(a),'Animation layout')
    nodes=list(struct.iter_unpack('<II24s',a[off:idxoff])); visited=set(); leafkeys=set(); clipped=0
    def walk(i,depth=0):
        nonlocal clipped
        require(depth<64 and 0<=i<n and i not in visited,'Invalid animation tree')
        visited.add(i); x,c,name=nodes[i]; name=label(name)
        require(bool(name),'Empty node label')
        if c:
            require(x>i and x+c<=n,'Invalid child range')
            children=[walk(j,depth+1) for j in range(x,x+c)]
            total=sum(t[0] for t in children)
            row={'label':name,'children':[t[1] for t in children]} if full else None
        else:
            require(x not in leafkeys,'Duplicate terminal key'); leafkeys.add(x)
            clipped+=name.endswith('~'); total=1; row={'label':name} if full else None
        return total,row
    roots=[walk(i) for i in range(14)]
    require(len(visited)==n,'Unreachable animation nodes')
    strings=[]; pool=a[pooloff:]; pos=0; prev=-1
    for key,p in struct.iter_unpack('<II',a[idxoff:pooloff]):
        require(key>prev and p==pos and p<len(pool),'Invalid string index'); prev=key
        end=pool.index(0,p); name=pool[p:end].decode('utf-8'); pos=end+1
        require(bool(name),'Empty indexed string')
        if full: strings.append(name)
    require(pos==len(pool),'Unconsumed string pool')
    animation={'nodes':n,'terminal_entries':len(leafkeys),'truncated_terminal_labels':clipped,'indexed_strings':idxn,'categories':[{'label':label(nodes[i][2]),'count':r[0]} for i,r in enumerate(roots)]}
    if full: animation.update(tree=[r[1] for r in roots],indexed_labels=strings)
    require(struct.unpack_from('<I',d,4)[0]==len(d) and struct.unpack_from('<II',d,12)==(512,9),'Data header')
    tables=[]; cursor=1
    for i,(prefix,fields) in enumerate(LAYOUTS):
        first,pages=struct.unpack_from('<II',d,20+i*8)
        require(first==cursor and pages>0 and (first+pages)*512<=len(d),'Data page range');cursor+=pages
        rows=[]
        for pg in range(first,first+pages):
            page=d[pg*512:(pg+1)*512]; count=struct.unpack_from('<H',page)[0]; pos=2
            for _ in range(count):
                pos+=prefix; vals=[]
                for _ in range(fields):
                    end=page.index(0,pos); vals.append(page[pos:end].decode('utf-8')); pos=end+1
                rows.append(tuple(vals))
            require(not any(page[pos:]),'Unexpected page trailing data')
        row={'table':i,'description':TABLES[i],'pages':pages,'records':len(rows),'unique_label_tuples':len(set(rows))}
        if full: row['labels']=rows
        tables.append(row)
    require(cursor*512==len(d),'Unconsumed data pages')
    ver,size,_,nc,co,nr,ro,stride=struct.unpack_from('<8I',s,4)
    require(ver==1 and size==len(s) and co==64 and co+nc*32==ro and stride==48 and ro+nr*stride==size,'Spawn layout')
    groups=[]; names=set(); cursor=0
    for i in range(nc):
        first,count,raw=struct.unpack_from('<II24s',s,co+32*i)
        require(first==cursor and first+count<=nr,'Spawn class range');cursor+=count
        items=[]
        for j in range(first,first+count):
            name=label(s[ro+j*stride+8:ro+(j+1)*stride]); require(name and name not in names,'Duplicate or empty spawn name');names.add(name);items.append(name)
        row={'label':label(raw),'count':count}
        if full: row['names']=items
        groups.append(row)
    require(cursor==nr,'Unconsumed spawn records')
    return {'schema_version':1,'loader_sha256':FINGERPRINT,'live_enabled':False,'animation':animation,'data_tables':tables,'spawn':{'records':nr,'categories':groups}}

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('elf',type=Path);p.add_argument('--output',type=Path,required=True);p.add_argument('--include-labels',action='store_true');a=p.parse_args()
    require(a.elf.stat().st_size==8568568,'Unsupported size');a.output.write_text(json.dumps(decode(a.elf.read_bytes(),a.include_labels),indent=2)+'\n')
if __name__=='__main__':main()
