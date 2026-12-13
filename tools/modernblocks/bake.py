import math,json,sys
sys.path.insert(0,'.')
import model as M
F=['down','up','north','south','west','east']; DIR={'down':(0,-1,0),'up':(0,1,0),'north':(0,0,-1),'south':(0,0,1),'west':(-1,0,0),'east':(1,0,0)}
# vertex order of EnumFaceDirection (x,y,z pick: 0=min 1=max)
VO={'down':[(0,0,1),(0,0,0),(1,0,0),(1,0,1)],'up':[(0,1,0),(0,1,1),(1,1,1),(1,1,0)],'north':[(1,1,0),(1,0,0),(0,0,0),(0,1,0)],'south':[(0,1,1),(0,0,1),(1,0,1),(1,1,1)],'west':[(0,1,0),(0,0,0),(0,0,1),(0,1,1)],'east':[(1,1,1),(1,0,1),(1,0,0),(1,1,0)]}
def proj(f,p):
    x,y,z=p
    return {'down':(x,16-z),'up':(x,z),'north':(16-x,16-y),'south':(x,16-y),'west':(z,16-y),'east':(16-z,16-y)}[f]
def rotm(ax,deg):
    r=math.radians(deg);c,s=math.cos(r),math.sin(r)
    if deg%90==0: c,s=round(c),round(s)
    return {'x':((1,0,0),(0,c,-s),(0,s,c)),'y':((c,0,s),(0,1,0),(-s,0,c)),'z':((c,-s,0),(s,c,0),(0,0,1))}[ax]
def mul(a,b): return tuple(tuple(sum(a[i][k]*b[k][j] for k in range(3)) for j in range(3)) for i in range(3))
def app(m,v): return tuple(sum(m[i][k]*v[k] for k in range(3)) for i in range(3))
def vsub(a,b): return tuple(x-y for x,y in zip(a,b))
def vadd(a,b): return tuple(x+y for x,y in zip(a,b))
def near(n): return max(F,key=lambda f:(sum(a*b for a,b in zip(DIR[f],n))+(1e-6*(5-F.index(f)))))
def normal(v):
    a,b=vsub(v[0],v[1]),vsub(v[2],v[1]); n=(b[1]*a[2]-b[2]*a[1],b[2]*a[0]-b[0]*a[2],b[0]*a[1]-b[1]*a[0]); l=math.sqrt(sum(q*q for q in n)) or 1
    return tuple(q/l for q in n)
def order(f,vs):
    """vs: list of (pos,uv) in winding order; start at the corner the game expects first"""
    ps=[v[0] for v in vs]; mn=[min(p[i] for p in ps) for i in range(3)]; mx=[max(p[i] for p in ps) for i in range(3)]
    want=[tuple((mx if c[i] else mn)[i] for i in range(3)) for c in VO[f]]
    best=min(range(4),key=lambda s:(round(sum(sum((a-b)**2 for a,b in zip(ps[(i+s)%4],want[i])) for i in range(4)),4),s))
    return [vs[(i+best)%4] for i in range(4)]
def bake(name,x=0,y=0,uvlock=False):
    tex,els,ao=M.model(name); R=mul(rotm('y',-y),rotm('x',-x)); out=[]
    for e in els:
        a,b=e['from'],e['to']; r=e.get('rotation'); er=None
        if r:
            if 'axis' in r: er=rotm(r['axis'],r.get('angle',0)); axes=[r['axis']] if r.get('angle',0) else []
            else:
                er=mul(rotm('z',r.get('z',0)),mul(rotm('y',r.get('y',0)),rotm('x',r.get('x',0)))); axes=[k for k in 'xyz' if r.get(k,0)]
            o=r.get('origin',[8,8,8]); sc=(1,1,1)
            if r.get('rescale'):
                # each axis is stretched so the rotated element still reaches as far as before
                sc=tuple(1/max(abs(er[j][i]) for j in range(3)) for i in range(3))
        for f,fc in e['faces'].items():
            uv=fc.get('uv')
            if uv is None:
                p0,p1=proj(f,a),proj(f,b); uv=[min(p0[0],p1[0]),min(p0[1],p1[1]),max(p0[0],p1[0]),max(p0[1],p1[1])]
            q=fc.get('rotation',0)//90; vs=[]
            for i,c in enumerate(VO[f]):
                p=tuple((b if c[k] else a)[k] for k in range(3)); s=(i+q)%4
                w=(uv[0] if s in(0,1) else uv[2], uv[1] if s in(0,3) else uv[3])
                if er: p=vadd(app(er,tuple(sc[k]*(p[k]-o[k]) for k in range(3))),o)
                vs.append((p,w))
            cf=fc.get('cullface')
            if cf in('bottom',): cf='down'
            nf=near(app(R,DIR[f]))
            if uvlock and (x or y):
                for k in range(4):
                    ok=True
                    for t in((0,0,0),(16,16,16),(16,0,3),(2,9,16)):
                        pu=proj(f,t); pv=proj(nf,vadd(app(R,vsub(t,(8,8,8))),(8,8,8))); u=(pu[0]-8,pu[1]-8)
                        for _ in range(k): u=(-u[1],u[0])
                        if abs(u[0]+8-pv[0])+abs(u[1]+8-pv[1])>1e-3: ok=False
                    if ok: break
                else: raise Exception('uvlock '+name)
                def ru(w,k=k):
                    u=(w[0]-8,w[1]-8)
                    for _ in range(k): u=(-u[1],u[0])
                    return (u[0]+8,u[1]+8)
                vs=[(p,ru(w)) for p,w in vs]
            vs=[(vadd(app(R,vsub(p,(8,8,8))),(8,8,8)),w) for p,w in vs]
            n=normal([v[0] for v in vs]); fa=near(n)
            if cf: cf=near(app(R,DIR[cf]))
            sh=fa
            if 'shade_direction_override' in e or 'shade_direction_override' in fc: sh=near(app(R,DIR[e.get('shade_direction_override',fc.get('shade_direction_override'))]))
            t=M.texof(tex,fc['texture'])
            if t is not None and '/' not in t: t=M.texof(tex,'#'+t)
            out.append(dict(tex=t,face=fa,sd=sh,cull=cf,tint=fc.get('tintindex',-1),shade=e.get('shade',True),v=order(fa,vs)))
    p=M.texof(tex,'#particle')
    return out,ao,p
