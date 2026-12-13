import re,json,collections,zipfile,sys
src=open('../treasure-client-src/src/game/java/net/minecraft/block/ViaBlocks.java',encoding='utf8').read()
def arr(n):
    m=re.search(r'String\[\] '+n+r' = \{(.*?)\n?\t?\};',src,re.S); return re.findall(r'"([a-z0-9_]+)"',m.group(1))
have=set(sum((arr(n) for n in ['NAMES','SLAB_NAMES','WALL_NAMES','STAIR_NAMES','CROSS_NAMES','TRAPDOOR_NAMES','EXTRA_NAMES']),[]))
blocks={};order=[];flat=set()
for l in open('dump263.txt',encoding='utf8'):
    p=l.rstrip('\n').split('\t')
    if p[0]=='B': cur=blocks[p[1]]=dict(cls=p[2],hard=p[3],res=p[4],tool=p[5],sound=p[6],color=p[7],fric=p[8],off=p[9],rs=p[10],title=p[11],rep=p[12],states=[]);order.append(p[1])
    elif p[0]=='S': cur['states'].append(p[1:])
    else: flat.update(re.findall(r'minecraft:(\w+)',p[3]))
if __name__=='__main__':
    miss=[b for b in order if b not in have and b not in flat]
    n12=set(open('n12111.txt').read().split())
    print(len(have),len(flat),len(miss),len([m for m in miss if m in n12]))
    g=collections.defaultdict(list)
    for m in miss: g[blocks[m]['cls']+' '+blocks[m]['rs']].append(m+('' if m in n12 else '*'))
    for k,v in sorted(g.items(),key=lambda x:-len(x[1])): print(k,len(v),len(blocks[v[0].strip('*')]['states']),':',' '.join(v))
    print('not real names', [h for h in have if h not in blocks])
