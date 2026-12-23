import pickle, collections, sys, re, os
sys.setrecursionlimit(100000)
files,deps=pickle.load(open('/private/tmp/claude-501/s/745823837104/scratchpad/graph.pkl','rb'))
SRC='/Users/maguillaud/Documents/AndroidStudioProjects/Noteelus/composeApp/src'
# expect/actual coupling
exp=collections.defaultdict(set); act=collections.defaultdict(set)
for r,f in files.items():
    txt=open(os.path.join(SRC,r),encoding='utf-8',errors='ignore').read()
    for m in re.finditer(r'^(?:@[\w.]+(?:\([^)]*\))?\s+)*(?:(?:public|internal)\s+)?(expect|actual)\s+(?:(?:public|internal|data|sealed|enum|value|annotation|abstract|open|inline|suspend|fun|const)\s+)*(?:class|interface|object|fun|val|var|typealias)\s+(?:<[^>]*>\s+)?(?:[\w.<>?, *]+\.)?(\w+)',txt,re.M):
        (exp if m.group(1)=='expect' else act)[(f['pkg'],m.group(2))].add(r)
pairs=0
ea=collections.defaultdict(set)
for k,afs in act.items():
    for e in exp.get(k,()):
        for a in afs:
            ea[e].add(a); ea[a].add(e); pairs+=1
print('expect decls',len(exp),'actual keys',len(act),'pairs',pairs, 'actual w/o expect', len([k for k in act if k not in exp]))
g=collections.defaultdict(set)
for s,d in deps.items():
    for t in d: g[s].add(t)
for a,bs in ea.items():
    for b in bs: g[a].add(b)
pickle.dump((dict(g),{k:sorted(v) for k,v in ea.items()}),open('/private/tmp/claude-501/s/745823837104/scratchpad/g2.pkl','wb'))
# Tarjan iterative
index={}; low={}; onst=set(); st=[]; sccs=[]; c=[0]
def strong(v):
    work=[(v,iter(g.get(v,())))]
    index[v]=low[v]=c[0]; c[0]+=1; st.append(v); onst.add(v)
    while work:
        node,it=work[-1]
        adv=False
        for w in it:
            if w not in index:
                index[w]=low[w]=c[0]; c[0]+=1; st.append(w); onst.add(w)
                work.append((w,iter(g.get(w,())))); adv=True; break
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
for v in files:
    if v not in index: strong(v)
big=sorted([s for s in sccs if len(s)>1],key=len,reverse=True)
print('SCC count >1:',len(big),'sizes',[len(s) for s in big][:40])
def short(r): return r.replace('kotlin/com/melanoxy/noteelus/','')
for s in big[:3]:
    lines=sum(files[r]['lines'] for r in s)
    print('\n=== SCC size',len(s),'lines',lines)
    by=collections.Counter()
    bl=collections.Counter()
    for r in s:
        k=(files[r]['set'], '.'.join(files[r]['pkg'].split('.')[3:6]))
        by[k]+=1; bl[k]+=files[r]['lines']
    for k,v in sorted(by.items(), key=lambda x:(x[0][0],x[0][1])): print('  ',k,v,'files',bl[k],'lines')
