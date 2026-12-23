import pickle, collections, sys
files,deps=pickle.load(open('/private/tmp/claude-501/s/745823837104/scratchpad/graph.pkl','rb'))
def key(r):
    p=files[r]['pkg'].split('.')[3:]
    if not p: return '(root)'
    if p[0]=='data':
        if len(p)>=3 and p[1]=='local': return 'data.local'
        if len(p)>=3 and p[1]=='repository': return '.'.join(p[:3])
        return '.'.join(p[:2])
    if p[0]=='ui':
        if len(p)>=2 and p[1]=='icons': return 'ui.icons'
        if len(p)>=3 and p[1] in('components','screens'): return '.'.join(p[:3])
        return '.'.join(p[:2])
    return p[0]
E=collections.defaultdict(list)
for s,d in deps.items():
    for t,syms in d.items():
        a,b=key(s),key(t)
        if a!=b: E[(a,b)].append((s,t,syms))
def short(r): return r.split('/')[0][:3]+':'+r.split('/')[-1]
seen=set()
only=set(sys.argv[1:])
for (a,b),l in sorted(E.items()):
    if (b,a) in E and (b,a) not in seen:
        seen.add((a,b))
        x,y=(a,b),(b,a)
        if len(E[x])>len(E[y]): x,y=y,x
        if only and not (a in only or b in only): continue
        print(f"\n## {y[0]} -> {y[1]}: {len(E[y])} file-edges | back: {x[0]} -> {x[1]}: {len(E[x])}")
        for s,t,syms in sorted(E[x])[:14]:
            print(f"     {short(s)} -> {short(t)}  {sorted(syms)[:6]}")
        if len(E[x])>14: print('     ...',len(E[x])-14,'more')
