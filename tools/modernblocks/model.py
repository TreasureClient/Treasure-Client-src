import json,os,functools
A='a263/assets/minecraft/'
def load(p):
    with open(p,encoding='utf8') as f: return json.load(f)
def strip(s): return s[10:] if s.startswith('minecraft:') else s
@functools.lru_cache(None)
def model(name):
    name=strip(name)
    m=load(A+'models/'+name+'.json'); tex={}; els=None; ao=True; chain=[]
    while m is not None:
        chain.append(m); p=m.get('parent')
        if not p or strip(p).startswith('builtin/'): break
        m=load(A+'models/'+strip(p)+'.json')
    for m in chain:
        for k,v in m.get('textures',{}).items(): tex.setdefault(k,v)
        if els is None and 'elements' in m: els=m['elements']
    for m in chain:
        if 'ambientocclusion' in m: ao=m['ambientocclusion'];break
    return tex,els or [],ao
def texof(tex,ref):
    n=0
    while isinstance(ref,str) and ref.startswith('#') and n<20: ref=tex.get(ref[1:]);n+=1
    if isinstance(ref,dict): ref=ref['sprite']
    return None if ref is None or ref.startswith('#') else strip(ref)
def match(when,props):
    if 'OR' in when: return any(match(w,props) for w in when['OR'])
    if 'AND' in when: return all(match(w,props) for w in when['AND'])
    for k,v in when.items():
        v=str(v).lower() if isinstance(v,bool) else str(v); neg=v.startswith('!'); vs=(v[1:] if neg else v).split('|')
        if (props.get(k) in vs)==neg: return False
    return True
@functools.lru_cache(None)
def bs(name): return load(A+'blockstates/'+name+'.json')
def applied(name,props):
    """list of alternatives-lists: each entry = list of (weight, variant) """
    d=bs(name); out=[]
    if 'variants' in d:
        for k,v in d['variants'].items():
            if k=='' or k=='normal' or all(props.get(a.split('=')[0])==a.split('=')[1] for a in k.split(',')):
                out.append(v if isinstance(v,list) else [v]); break
        else: raise Exception('no variant '+name+str(props))
    else:
        for p in d['multipart']:
            if 'when' not in p or match(p['when'],props): out.append(p['apply'] if isinstance(p['apply'],list) else [p['apply']])
    return out
def pd(s): return dict(x.split('=') for x in s.split(',')) if s else {}
