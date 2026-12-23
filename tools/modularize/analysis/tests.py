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
tests=[r for r in files if isTest(r)]
# shared helpers: test files depended on by other test files
used_by=collections.defaultdict(set)
for s in tests:
    for t in deps.get(s,{}):
        if isTest(t): used_by[t].add(s)
home=collections.Counter(); homel=collections.Counter(); conflicts=[]; intern_cross=collections.Counter()
thome={}
for s in tests:
    mods=collections.Counter(); imods=collections.defaultdict(set)
    for t,syms in deps.get(s,{}).items():
        if isTest(t): continue
        m=mod(t); mods[m]+=1
        isy={x for x in syms if x in files[t]['intern']}
        if isy: imods[m].update(isy)
    if not mods: h='(none)'
    else: h=max(mods,key=lambda m:RANK[m])
    thome[s]=h
    home[h]+=1; homel[h]+=files[s]['lines']
    other={m:v for m,v in imods.items() if m!=h}
    if other:
        conflicts.append((s,h,other))
        for m,v in other.items(): intern_cross[m]+=len(v)
print('TEST HOME (by highest module depended on):')
for m in sorted(home,key=lambda m:RANK.get(m,-1)): print(f"  {m:22} {home[m]:4} files {homel[m]:7} lines")
print('\nshared test helpers (test files used by >=3 other tests):')
for t,u in sorted(used_by.items(), key=lambda x:-len(x[1]))[:45]:
    if len(u)>=3: print(f"  {len(u):4}  {t.replace('desktopTest/kotlin/com/melanoxy/noteelus/','')}  ({files[t]['lines']} l) homes={dict(collections.Counter(thome[x] for x in u).most_common(4))}")
print('\ntests using INTERNAL symbols of a module other than home:',len(conflicts),'of',len(tests))
print('internal symbols to expose, per owning module:',dict(intern_cross))
for s,h,o in conflicts[:25]:
    print('  ',s.split('/')[-1],'home',h,{m:sorted(v)[:4] for m,v in o.items()})
