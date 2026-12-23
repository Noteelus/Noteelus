import pickle, collections, sys, json
files,deps=pickle.load(open('/private/tmp/claude-501/s/745823837104/scratchpad/graph_all.pkl','rb'))
cfg=json.load(open(sys.argv[1]))
RULES=cfg['rules']; OV=cfg.get('overrides',{}); RANK={m:i for i,layer in enumerate(cfg['layers']) for m in layer}
def rel(r): return '.'.join(files[r]['pkg'].split('.')[3:])
def mod(r):
    base=r.split('/')[-1]
    if base in OV: return OV[base]
    p=rel(r); best=None
    for k,v in RULES.items():
        if p==k or p.startswith(k+'.') or k=='':
            if best is None or len(k)>len(best[0]): best=(k,v)
    return best[1]
isTest=lambda r: files[r]['set'].endswith('Test')
stat=collections.Counter(); statl=collections.Counter()
for r,f in files.items():
    if not isTest(r): stat[mod(r)]+=1; statl[mod(r)]+=f['lines']
print('MODULE sizes (main sets):')
for m in sorted(RANK,key=lambda m:RANK[m]): print(f"  L{RANK[m]:<2} {m:22} {stat[m]:4} files {statl[m]:7} lines")
viol=collections.defaultdict(list); modedges=collections.Counter()
for s,d in deps.items():
    if isTest(s): continue
    for t,syms in d.items():
        if isTest(t): continue
        a,b=mod(s),mod(t)
        if a==b: continue
        modedges[(a,b)]+=1
        if RANK[b]>=RANK[a]: viol[(a,b)].append((s,t,syms))
tot=sum(len(v) for v in viol.values())
print('\nVIOLATIONS (file-edges):',tot)
def short(r): return r.split('/')[0][:3]+':'+r.split('/')[-1]
mode=sys.argv[2] if len(sys.argv)>2 else 'full'
for (a,b),l in sorted(viol.items(), key=lambda x:-len(x[1])):
    print(f"\n## {a} -> {b}: {len(l)}")
    if mode=='full':
        bydst=collections.defaultdict(lambda:[set(),set()])
        for s,t,syms in l: bydst[short(t)][0].update(syms); bydst[short(t)][1].add(short(s))
        for t,(sy,srcs) in sorted(bydst.items(), key=lambda x:-len(x[1][1])):
            print(f"     {t} {sorted(sy)[:7]}  <- {len(srcs)} files: {sorted(srcs)[:4]}")
if mode=='deps':
    print('\nMODULE DEPS:')
    out=collections.defaultdict(list)
    for (a,b),c in modedges.items():
        if RANK[b]<RANK[a]: out[a].append(f"{b}({c})")
    for m in sorted(RANK,key=lambda m:RANK[m]): print(f"  {m}: {', '.join(sorted(out[m]))}")
