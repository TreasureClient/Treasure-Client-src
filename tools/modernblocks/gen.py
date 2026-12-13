import sys,os,shutil,struct,collections,io,contextlib,re,json
sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    from tex import *
import bake as BK, model as M, png
REPOS=['../treasure-client-src/','../treasure-client-src-JS/']
n12=set(open('n12111.txt').read().split())
IMPROVE='mangrove_propagule mangrove_roots mangrove_leaves bush seagrass barrel smoker blast_furnace lectern lantern soul_lantern sweet_berry_bush weeping_vines twisting_vines composter bee_nest beehive honey_block blackstone amethyst_cluster large_amethyst_bud medium_amethyst_bud small_amethyst_bud copper_bulb exposed_copper_bulb weathered_copper_bulb oxidized_copper_bulb pointed_dripstone cave_vines pink_petals reinforced_deepslate deepslate_redstone_ore pale_moss_carpet pale_hanging_moss open_eyeblossom firefly_bush suspicious_sand suspicious_gravel'.split()
G=miss+IMPROVE
assert len(set(G))==len(G)
tags={}
def tag(n):
    n=n.replace('minecraft:','').lstrip('#')
    if n not in tags:
        s=set()
        for v in json.load(open('a263/data/minecraft/tags/block/'+n+'.json',encoding='utf8'))['values']:
            v=v if isinstance(v,str) else v['id']
            s|=tag(v) if v.startswith('#') else {v.replace('minecraft:','')}
        tags[n]=s
    return tags[n]
PICK,AXE,SHOV=tag('mineable/pickaxe'),tag('mineable/axe'),tag('mineable/shovel')
CLIMB=tag('climbable')
SND={'WOOD':'W','GRAVEL':'G','GRASS':'P','STONE':'S','METAL':'M','GLASS':'L','WOOL':'C','SAND':'A','SNOW':'N','LADDER':'D','ANVIL':'V','SLIME_BLOCK':'I'}
def snd(s):
    if s in SND: return SND[s]
    if any(k in s for k in('WOOD','STEM','SHELF','SIGN','LADDER','BAMBOO','SCAFF','FUNGUS','CHISELED_BOOK','HEART')): return 'W'
    if any(k in s for k in('WOOL','CARPET','SPONGE','CLOTH')): return 'C'
    if any(k in s for k in('COPPER','CHAIN','LANTERN','NETHERITE','IRON','VAULT','HEAVY','SPAWNER')): return 'M'
    if any(k in s for k in('AMETHYST','GLASS')): return 'L'
    if 'SUSPICIOUS_SAND' in s: return 'A'
    if any(k in s for k in('GRAVEL','MUD','DIRT')): return 'G'
    if 'SNOW' in s: return 'N'
    if any(k in s for k in('LITTER','LEAVES','PETAL','MOSS','ROOT','VINE','LICHEN','CROP','AZALEA','DRIPLEAF','CORAL','BLOSSOM','GRASS','BUSH','SPROUT','FLOWER','KELP','SCULK','PROPAGULE','CANDLE','FROG','LILY','CACTUS','RESIN','MUSHROOM','STRAW','SHRUB','BERRY')): return 'P'
    if any(k in s for k in('HONEY','SLIME')): return 'I'
    return 'S'
# ---------------------------------------------------------------- shapes drawn by code
special={}
for l in open('special.txt'):
    p=l.rstrip('\n').split('\t')
    if p[0]=='N': cur=special.setdefault((p[1],p[2]),[])
    else:
        v=[tuple(float(x) for x in q.split()) for q in p[2:6]]; vs=[(q[:3],q[3:]) for q in v]
        n=BK.normal([a[0] for a in vs]); f=BK.near(n)
        ar=[max(a[0][i] for a in vs)-min(a[0][i] for a in vs) for i in range(3)]
        if sorted(ar)[1]<1e-4: continue # no area
        cur.append(dict(tex=p[1],face=f,cull=None,tint=-1,shade=True,v=BK.order(f,vs)))
spn=set(k[0] for k in special)
def spfor(b,p):
    if b=='bell': return special[('bell','')]
    if b not in spn: return []
    for (n,s),q in special.items():
        if n==b and all(p.get(k)==v for k,v in pd(s).items()): return q
    raise Exception(b+str(p))
SPART={'copper_chest':'blocks/copper_block','exposed_copper_chest':'blocks/exposed_copper','weathered_copper_chest':'blocks/weathered_copper','oxidized_copper_chest':'blocks/oxidized_copper'}
# ---------------------------------------------------------------- textures
copyt={} # new sprite -> (source png)
def T(t):
    if t is None: return None
    if t.startswith('blocks/'): return t
    if t.startswith('block/'):
        n=t[6:]
        if n in ex: return 'blocks/'+n
        if t in m and n!='respawn_anchor_bottom': return 'blocks/'+m[t]
        copyt['blocks/'+n]=N+t+'.png'; return 'blocks/'+n
    n='blocks/tcv_'+t.split('/')[-1]; copyt[n]=N+t+'.png'; return n
dim={}
def vscale(t):
    if not t.startswith('entity/'): return 1
    if t not in dim: w,h,_=png.read(N+t+'.png'); dim[t]=(w,h)
    w,h=dim[t]; assert h<=w,t; return h/w
def norm(qs):
    out=[]
    for q in qs:
        s=vscale(q['tex']); out.append((T(q['tex']),q['face'],q['cull'],q['tint'],(q.get('sd',q['face']) if q['shade'] else None),tuple((tuple(round(c*512) for c in p),(round(w[0]*1024),round(w[1]*s*1024))) for p,w in q['v'])))
    return tuple(out)
bk={}
def bakec(v):
    k=(v['model'],v.get('x',0),v.get('y',0),v.get('uvlock',False))
    if k not in bk: q,ao,p=BK.bake(*k); bk[k]=(norm(q),ao,T(p))
    return bk[k]
# ---------------------------------------------------------------- blocks
FACEI={f:i for i,f in enumerate(BK.F)}
recs={};shapes={};kinds={};sets={};geoms={};texs={};B=[]
def ix(d,k): return d.setdefault(k,len(d))
SPLITP={'sea_pickle'}
for b in G:
    bl=blocks[b]; st=[]
    for s in bl['states']:
        p=pd(s[0])
        if p.get('waterlogged')=='true' and b not in SPLITP: continue
        parts=[]; ao=True; part=None; first=True
        for a in applied(b,p):
            alt=[]
            for v in a:
                q,o,pt=bakec(v)
                if first: ao=o;first=False
                part=part or pt; alt.append((v.get('weight',1),q))
            if any(x[1] for x in alt): parts.append(tuple(alt))
        sp=spfor(b,p)
        if sp: parts.append(((1,norm(sp)),)); part=part or parts[-1][0][1][0][0]
        # merge plain parts into one
        plain=tuple(q for pt in parts if len(pt)==1 for q in pt[0][1]); parts=([((1,plain),)] if plain else [])+[pt for pt in parts if len(pt)>1]
        light,damp,sol=int(s[2]),int(s[3]),int(s[4])
        assert 'ERR' not in s[6:8],(b,s)
        rec=(light,damp,1 if sol else 0,ix(shapes,s[6]),ix(shapes,s[7]))
        st.append((p,s[1]=='1',(tuple(parts),ao),ix(recs,rec),part))
    props=[k for k in st[0][0] if k!='waterlogged' or b in SPLITP]
    vals={k:list(dict.fromkeys(x[0][k] for x in st)) for k in props}
    rel=[]
    for k in props:
        grp={}
        for x in st: grp.setdefault(tuple(x[0][j] for j in props if j!=k),set()).add((x[2],x[3]))
        if any(len(g)>1 for g in grp.values()): rel.append(k)
    n=1
    for k in rel: n*=len(vals[k])
    var=[None]*n; dft=0
    for x in st:
        i=0
        for k in rel: i=i*len(vals[k])+vals[k].index(x[0][k])
        if var[i] is None: var[i]=x
        else: assert (var[i][2],var[i][3])==(x[2],x[3]),(b,x[0])
        if x[1]: dft=i; 
    assert all(var),b
    rl=[];
    for x in var:
        if rl and rl[-1][0]==x[3]: rl[-1][1]+=1
        else: rl.append([x[3],1])
    kind=';'.join(k+'='+','.join(vals[k]) for k in rel)+'|'+' '.join(str(a) if c==1 else '%d*%d'%(a,c) for a,c in rl)
    ki=ix(kinds,kind)
    # model set: textures become slot numbers
    slot={}; vs=[]
    particle=var[dft][4] or next((x[4] for x in var if x[4]),None); assert particle,b
    for x in var:
        ps=[]
        for pt in x[2][0]:
            al=[]
            for w,q in pt: al.append((w,ix(geoms,tuple((ix(slot,t),f,c,ti,sh,v) for t,f,c,ti,sh,v in q))))
            ps.append(tuple(al))
        vs.append(tuple(ps))
    ps=ix(slot,particle); si=ix(sets,(var[dft][2][1],ps,tuple(vs)))
    B.append(dict(name=b,kind=ki,n=n,d=dft,set=si,tex=[ix(texs,t) for t in slot],ts=list(slot)))
# ---------------------------------------------------------------- items
TT=['thirdperson_lefthand','thirdperson_righthand','firstperson_lefthand','firstperson_righthand','head','gui','ground','fixed']
def itemmodel(j):
    while j['type'].split(':')[1] not in('model','special'):
        j=j.get('cases',[{}])[0].get('model') or j.get('fallback') or j.get('on_false') or j['models'][0]
    return j
disp={};items=[];flat={}
NOITEM={'jigsaw','test_block','test_instance_block'}
for b in G:
    if b in IMPROVE or b not in noit or b in NOITEM: continue
    j=itemmodel(json.load(open('a263/assets/minecraft/items/'+b+'.json',encoding='utf8'))['model'])
    mn=M.strip(j.get('base') or j['model']); chain=[];q=mn;gen_=False
    while q:
        q=M.strip(q)
        if q.startswith('builtin/'): gen_=True;break
        c=M.load(M.A+'models/'+q+'.json'); chain.append(c); q=c.get('parent')
    if gen_ and j['type'].endswith('model'):
        t=M.texof(M.model(mn)[0],'#layer0')
        if t.startswith('item/'):
            if not os.path.exists(S+'items/'+t[5:]+'.png'): copyt['items/'+t[5:]]=N+t+'.png'
            t='items/'+t[5:]
        else: t=T(t)
        flat[b]=t; continue
    d={}
    for c in reversed(chain): d.update(c.get('display',{}))
    for h in('thirdperson','firstperson'):
        if h+'_lefthand' not in d and h+'_righthand' in d: d[h+'_lefthand']=d[h+'_righthand']
    dv=[]
    for t in TT:
        e=d.get(t,{}); dv+= e.get('rotation',[0,0,0])+[max(-5,min(5,x/16)) for x in e.get('translation',[0,0,0])]+[min(4,x) for x in e.get('scale',[1,1,1])]
    if j['type'].endswith('special'):
        dp=[x for x in blocks[b]['states'] if x[1]=='1'][0]; p=pd(dp[0])
        if b=='piglin_head': p['rotation']='8'
        if 'chest' in b: p.update(type='single',facing='south')
        if b=='decorated_pot' : p['facing']='south'
        if b.endswith('statue'): p.update(facing='north',copper_golem_pose='standing')
        q=norm(spfor(b,p))
    else: q=norm(BK.bake(mn)[0])
    assert q,b
    slot={}; g=ix(geoms,tuple((ix(slot,t),f,c,ti,sh,v) for t,f,c,ti,sh,v in q))
    items.append((b,g,[ix(texs,t) for t in slot],ix(disp,tuple(float(x) for x in dv))))
own=set(x[0] for x in items)|set(flat)
# ---------------------------------------------------------------- flags, materials
USE=('_door','_trapdoor','_fence_gate','_button','_sign','_shelf','_chest'); USE1={'loom','grindstone','stonecutter','crafter','bell','barrel','smoker','blast_furnace','shulker_box'}
WATER={'seagrass','tall_seagrass','kelp_plant','sea_pickle'}
lay={}
def alpha(t):
    if t not in lay:
        p=copyt.get(t) or S+t+'.png'; lay[t]=set(a[3] for a in png.read(p)[2])
    return lay[t]
lines=[]
for x in B:
    b=x['name']; bl=blocks[b]; fl=''
    if b in own: fl+='I'
    if b not in n12: fl+='N'
    if b.endswith(USE) or b in USE1: fl+='U'
    if b in WATER or 'coral' in b: fl+='W'
    if b in CLIMB: fl+='C'
    al=set().union(*[alpha(t) for t in x['ts']])
    if al-{0,255} and 'piglin' not in b: fl+='T'; print('see-through',b)
    elif al-{255}: fl+='M' if ('leaves' in b or b=='mangrove_roots') else 'K'
    if bl['off']=='true': fl+='O'
    if b.endswith('_sign'): fl+='S'
    nocol=all(s[6]=='' for s in bl['states'])
    if bl['cls'] and [l for l in [bl['rep']] if l=='true']: mat='V'
    elif b.endswith('_leaves'): mat='E'
    elif nocol: mat='P' if b not in PICK else 'R'
    elif b in PICK: mat='R'
    elif b in AXE: mat='W'
    elif b in SHOV: mat='G'
    elif 'wool' in b: mat='C'
    elif bl['hard'] in('0.0','0.1','0.2','0.3','0.4'): mat='I'
    else: mat='W'
    lines.append(';'.join([b,bl['hard'],bl['res'],mat,snd(bl['sound']),bl['color'],fl,str(x['kind']),str(x['d'])]))
ids=sum(-(-x['n']//16) for x in B)
print('blocks',len(B),'ids',ids,'states',sum(x['n'] for x in B),'kinds',len(kinds),'sets',len(sets),'geoms',len(geoms),'quads',sum(len(g) for g in geoms),'tex',len(texs),'new tex',len(copyt),'recs',len(recs),'shapes',len(shapes),'items3d',len(items),'flat',len(flat),'disp',len(disp))
print('material',collections.Counter(l.split(';')[3] for l in lines)); print('P',[l.split(';')[0] for l in lines if l.split(';')[3]=='V'])
print('flat',flat)
if len(sys.argv)<2: sys.exit()
# ---------------------------------------------------------------- write
o=io.BytesIO(); w=lambda f,*a:o.write(struct.pack('>'+f,*a))
def u(s): e=s.encode(); w('H',len(e)); o.write(e)
o.write(b'TCB1'); w('H',len(texs)); [u(t) for t in texs]
w('H',len(geoms))
for g in geoms:
    w('H',len(g))
    for s,f,c,ti,sh,v in g:
        w('BBbB',s,FACEI[f]|((FACEI[c] if c else 7)<<3),ti,(FACEI[sh]+1 if sh else 0))
        for p,q in v: w('3h2h',*p,*q)
w('H',len(sets))
for ao,ps,vs in sets:
    w('BBH',1 if ao else 0,ps,len(vs))
    for v in vs:
        w('B',len(v))
        for al in v:
            w('B',len(al)); [w('BH',a,g) for a,g in al]
w('H',len(disp)); [w('72f',*d) for d in disp]
w('H',len(B))
for x in B: u(x['name']); w('HB',x['set'],len(x['tex'])); [w('H',t) for t in x['tex']]
w('H',len(items))
for n,g,t,d in items: u(n); w('HHB',g,d,len(t)); [w('H',k) for k in t]
data=o.getvalue(); import zlib; print('bin',len(data),'zip',len(zlib.compress(data,9)))
def q(s): assert '"' not in s and '\\' not in s; return s
def const(name,ls,doc):
    out='\t/** '+doc+' */\n\tstatic final String[] '+name+' = {\n'; cur=None;ch=[]
    for l in ls: # (the first entry can be empty: no shape)
        if cur is not None and len(cur)+len(l)+1>30000: ch.append(cur);cur=None
        cur=l if cur is None else cur+'~'+l
    ch.append(cur); return out+',\n'.join('\t\t"'+q(c)+'"' for c in ch)+'\n\t};\n'
java='''package net.minecraft.block;

/**
 * Treasure Client: every modern block {@link BlockViaGen} adds, with its real states, light,
 * hardness, sound and shape. Made by tools/modernblocks/gen.py; don't edit it by hand. Entries are
 * separated by '~'. Keep the order: a block's numeric ids come from its place in the list.
 */
final class ViaGenData {

	private ViaGenData() {
	}

'''+const('BLOCKS',lines,'name;hardness;blast resistance;material;sound;map colour;flags;kind;default variant')+'\n'+const('KINDS',list(kinds),'"property=value,value;property=...|record record*count": variants are counted with the last property changing fastest')+'\n'+const('RECORDS',[' '.join(map(str,r)) for r in recs],'light, light blocked, full solid cube, collision shape, outline shape')+'\n'+const('SHAPES',list(shapes),'boxes in 1/16 of a block: "x y z x y z|..."')+'}\n'
for R in REPOS:
    A2=R+'desktopRuntime/resources/assets/minecraft/'
    with open(R+'src/game/java/net/minecraft/block/ViaGenData.java','w',encoding='utf8',newline='\r\n') as f: f.write(java)
    os.makedirs(A2+'tcblocks',exist_ok=True); open(A2+'tcblocks/models.bin','wb').write(data)
    for t,src_ in copyt.items():
        d=A2+'textures/'+t+'.png'; W,H,px=png.read(src_)
        if H<W: png.write(d,W,W,px+[(0,0,0,0)]*(W*(W-H)))
        else: shutil.copyfile(src_,d)
        if os.path.exists(src_+'.mcmeta'):
            an=json.load(open(src_+'.mcmeta')).get('animation')
            if an is not None: json.dump({'animation':an},open(d+'.mcmeta','w'))
    for b,t in flat.items(): open(A2+'models/item/'+b+'.json','w',newline='\r\n').write('{\n    "parent": "item/generated",\n    "textures": {\n        "layer0": "'+t+'"\n    }\n}\n')
    shutil.copyfile(A+'textures/colormap/dry_foliage.png',A2+'textures/colormap/dry_foliage.png')
    for lf in (A2+'lang/en_us.lang',R+'javascript/lang/en_us.lang'):
        if not os.path.exists(lf): print('no lang',lf); continue
        s=open(lf,'rb').read(); nl=b'\r\n' if b'\r\n' in s else b'\n'; have_=set(re.findall(rb'^(tile\.[a-z0-9_]+\.name)=',s,re.M)); add=b''
        for x in B:
            k=('tile.%s.name'%x['name']).encode()
            if k not in have_: add+=k+b'='+blocks[x['name']]['title'].encode()+nl
        if add: open(lf,'wb').write(s+(b'' if s.endswith(b'\n') else nl)+add)
print('written')
