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
main=collections.defaultdict(set); test=collections.defaultdict(set)
for s,d in deps.items():
    for t,syms in d.items():
        if isTest(t): continue
        if isTest(s):
            # tests: internal used from any module that is not the test's future home is unknown here; count all cross-module later
            continue
        a,b=mod(s),mod(t)
        if a!=b:
            for x in syms:
                if x in files[t]['intern']: main[b].add((t.split('/')[-1],x))
print('MAIN code: internal top-level symbols referenced from another module (must become public):', sum(len(v) for v in main.values()))
for m in sorted(main,key=lambda m:-len(main[m])): print(f"   {m:20} {len(main[m])}")
tot=sum(f['internal'] for r,f in files.items() if not isTest(r))
print('total internal declarations in main code (incl. members):',tot)
