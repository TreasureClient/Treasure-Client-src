import sys; sys.path.insert(0,'.')
import io,contextlib
with contextlib.redirect_stdout(io.StringIO()):
    from scan import *
ok=set(arr('SLAB_NAMES')+arr('WALL_NAMES')+arr('STAIR_NAMES')+arr('TRAPDOOR_NAMES'))
out=[]
for b in order:
    if b in have and b not in ok:
        sg={}
        for st in blocks[b]['states']:
            if 'waterlogged=true' in st[0]: continue
            sg.setdefault((json.dumps(applied(b,pd(st[0]))),st[2],st[4],st[6],st[7]),st[0])
        if len(sg)>1: out.append((b,len(sg),re.sub(r'=[^,]*','',blocks[b]['states'][0][0])))
print('HAVE with states:'); print(out)
v=open('../treasure-client-src/src/game/java/net/minecraft/item/ViaItems.java',encoding='utf8').read()
vi=set(re.findall(r'"([a-z0-9_]+)"',re.search(r'NAMES = \{(.*?)\};',v,re.S).group(1)))
import os
its=set(f[:-5] for f in os.listdir('a263/assets/minecraft/items'))
noit=[b for b in miss if b in its and b not in vi]
print('no item',len(noit),[b for b in noit if not re.search('_(stairs|slab)$',b)])
print('viaitem',[b for b in miss if b in vi][:400])
print('hardpick',[b for b in miss if blocks[b]['tool']=='false' and blocks[b]['sound'] not in('WOOD','GRASS')][:80])
ks=set();tx=set()
for b in miss+[x[0] for x in out]:
  for st in blocks[b]['states']:
    for a in applied(b,pd(st[0])):
      for q in a:
        t,e,ao=model(q['model'])
        for el in e:
          ks|=set(el); r=el.get('rotation')
          if r: ks|={'R'+k for k in r}; 
          if r and (r.get('angle',0) not in(0,22.5,-22.5,45,-45) or 'x' in r or 'y' in r): ks.add('ODD '+b)
          for f,fv in el['faces'].items(): ks|={'F'+k for k in fv}; tx.add((texof(t,fv['texture'])))
print(sorted(ks)); 
S='../treasure-client-src/desktopRuntime/resources/assets/minecraft/textures/'
ex=set(f[:-4] for f in os.listdir(S+'blocks') if f.endswith('.png'))
need=sorted(t for t in tx if not(t.startswith('block/') and t[6:] in ex))
print(len(tx),len(need)); print(need)
