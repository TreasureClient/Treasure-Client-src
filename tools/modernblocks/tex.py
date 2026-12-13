import sys; sys.path.insert(0,'.')
import io,contextlib,os,re
with contextlib.redirect_stdout(io.StringIO()):
    from have import *
import png
D=S+'blocks/'; N=A+'textures/'
idx={}
import pickle
for f in ex:
    w,h,p=png.read(D+f+'.png'); idx.setdefault((w,h,bytes(v for q in p for v in q)),f)
new=[];m={}
for t in need:
    if t=='all': continue
    w,h,p=png.read(N+t+'.png'); k=(w,h,bytes(v for q in p for v in q)); al=set(q[3] for q in p)
    if k in idx: m[t]=idx[k]
    else: new.append((t,w,h,sorted(al-{0,255})[:3]))
print('same',m); print('NEW',len(new)); print(' '.join(a[0][6:] for a in new)); print('odd', [a for a in new if a[1]!=16 or a[2]%a[1] or a[3] or a[1]!=a[2]])
