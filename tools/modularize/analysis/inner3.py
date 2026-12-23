import pickle, collections, sys, json
sys.setrecursionlimit(100000)
files,deps=pickle.load(open('/private/tmp/claude-501/s/745823837104/scratchpad/graph_all.pkl','rb'))
g2,ea=pickle.load(open('/private/tmp/claude-501/s/745823837104/scratchpad/g2.pkl','rb'))
cfg=json.load(open(sys.argv[1])); target=sys.argv[2]; PKD=int(sys.argv[3]); MAXL=int(sys.argv[4])
RULES=cfg['rules']; OV=cfg.get('overrides',{})
def rel(r): return '.'.join(files[r]['pkg'].split('.')[3:])
def mod(r):
    base=r.split('/')[-1]
    if base in OV: return OV[base]
    p=rel(r); best=None
    for k,v in RULES.items():
        if p==k or p.startswith(k+'.') or k=='':
            if best is None or len(k)>len(best[0]): best=(k,v)
    return best[1]
nodes=[r for r in files if not files[r]['set'].endswith('Test') and mod(r)==target]
ns=set(nodes)
g={n:set() for n in nodes}
for n in nodes:
    for t in deps.get(n,{}):
        if t in ns: g[n].add(t)
    for t in ea.get(n,()):
        if t in ns: g[n].add(t)
index={}; low={}; onst=set(); st=[]; sccs=[]; c=[0]
def strong(v):
    work=[(v,iter(g[v]))]; index[v]=low[v]=c[0]; c[0]+=1; st.append(v); onst.add(v)
    while work:
        node,it=work[-1]; adv=False
        for w in it:
            if w not in index:
                index[w]=low[w]=c[0]; c[0]+=1; st.append(w); onst.add(w); work.append((w,iter(g[w]))); adv=True; break
            elif w in onst: low[node]=min(low[node],index[w])
        if adv: continue
        work.pop()
        if work: low[work[-1][0]]=min(low[work[-1][0]],low[node])
        if low[node]==index[node]:
            comp=[]
            while True:
                w=st.pop(); onst.discard(w); comp.append(w)
                if w==node: break
            sccs.append(comp)
for v in nodes:
    if v not in index: strong(v)
big=sorted(sccs,key=lambda s:-sum(files[r]['lines'] for r in s))
tot=sum(files[r]['lines'] for r in nodes)
print(target,len(nodes),'files',tot,'lines; SCCs>1:',[ (len(s),sum(files[r]['lines'] for r in s)) for s in big if len(s)>1][:12])
core=set(big[0])
# files below the core (core depends on them, transitively) vs above (depend on core) vs independent
comp_of={}
for i,s in enumerate(sccs):
    for r in s: comp_of[r]=i
def reach(start,gr):
    seen=set(start); stk=list(start)
    while stk:
        x=stk.pop()
        for y in gr[x]:
            if y not in seen: seen.add(y); stk.append(y)
    return seen
rg={n:set() for n in nodes}
for n in nodes:
    for t in g[n]: rg[t].add(n)
below=reach(core,g)-core; above=reach(core,rg)-core; indep=ns-core-below-above
def summ(name,S):
    by=collections.Counter()
    for r in S: by['.'.join(rel(r).split('.')[:4])]+=files[r]['lines']
    print(f"\n{name}: {len(S)} files {sum(files[r]['lines'] for r in S)} lines")
    for k,v in by.most_common(40): print(f"     {v:6} {k}")
E=collections.defaultdict(list)
def pk(r): return '.'.join(rel(r).split('.')[:PKD])
for n in core:
    for t,syms in deps.get(n,{}).items():
        if t in core and pk(n)!=pk(t): E[(pk(n),pk(t))].append((n.split('/')[0][:3]+':'+n.split('/')[-1][:-3], t.split('/')[-1][:-3], sorted(syms)[:5]))
for (a,b),l in sorted(E.items(), key=lambda x:(x[0][0],x[0][1])):
    print(f"\n## {a} -> {b}: {len(l)} (reverse {len(E.get((b,a),[]))})")
    if len(l)<=MAXL or len(l)<=len(E.get((b,a),[])):
        for x in sorted(l)[:MAXL]: print('    ',x[0],'->',x[1],x[2])
