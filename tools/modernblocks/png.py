import zlib,struct
def read(p):
    d=open(p,'rb').read(); assert d[:8]==b'\x89PNG\r\n\x1a\n',p; i=8; idat=b'';pal=None;trns=None
    while i<len(d):
        n,t=struct.unpack('>I4s',d[i:i+8]); c=d[i+8:i+8+n]; i+=12+n
        if t==b'IHDR': w,h,bd,ct,_,_,il=struct.unpack('>IIBBBBB',c)
        elif t==b'PLTE': pal=c
        elif t==b'tRNS': trns=c
        elif t==b'IDAT': idat+=c
    assert il==0,p
    raw=zlib.decompress(idat); ch={0:1,2:3,3:1,4:2,6:4}[ct]; bpp=max(1,ch*bd//8); st=(w*ch*bd+7)//8; prev=bytearray(st); out=[]; o=0
    for y in range(h):
        f=raw[o]; l=bytearray(raw[o+1:o+1+st]); o+=1+st
        for x in range(st):
            a=l[x-bpp] if x>=bpp else 0; b=prev[x]; c=prev[x-bpp] if x>=bpp else 0
            if f==1: v=a
            elif f==2: v=b
            elif f==3: v=(a+b)//2
            elif f==4:
                q=a+b-c; pa,pb,pc=abs(q-a),abs(q-b),abs(q-c); v=a if pa<=pb and pa<=pc else b if pb<=pc else c
            else: v=0
            l[x]=(l[x]+v)&255
        prev=l
        for x in range(w):
            if bd==16: s=[l[(x*ch+k)*2] for k in range(ch)]
            elif bd==8: s=l[x*ch:x*ch+ch]
            else: s=[(l[x*bd//8]>>(8-bd-(x*bd%8)))&((1<<bd)-1)]
            if ct==3: k=s[0]; px=(pal[k*3],pal[k*3+1],pal[k*3+2],trns[k] if trns and k<len(trns) else 255)
            elif ct==0:
                g=s[0]*255//((1<<min(bd,8))-1); a=255
                if trns and struct.unpack('>H',trns[:2])[0]==s[0]: a=0
                px=(g,g,g,a)
            elif ct==4: px=(s[0],s[0],s[0],s[1])
            elif ct==2:
                a=255
                if trns and tuple(s)==tuple(struct.unpack('>3H',trns)): a=0
                px=(s[0],s[1],s[2],a)
            else: px=tuple(s)
            if px[3]==0: px=(0,0,0,0)
            out.append(px)
    return w,h,out
def write(p,w,h,px):
    raw=b''.join(b'\0'+bytes(v for q in px[y*w:y*w+w] for v in q) for y in range(h))
    def ch(t,c): return struct.pack('>I',len(c))+t+c+struct.pack('>I',zlib.crc32(t+c))
    open(p,'wb').write(b'\x89PNG\r\n\x1a\n'+ch(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))+ch(b'IDAT',zlib.compress(raw,9))+ch(b'IEND',b''))
