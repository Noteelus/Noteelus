# Read-only analysis: file-level dependency graph of composeApp main source sets.
import os, re, sys, collections, pickle
SRC='/Users/maguillaud/Documents/AndroidStudioProjects/Noteelus/composeApp/src'
SETS=['commonMain','nonWebMain','desktopMain','androidMain','iosMain','wasmJsMain','desktopTest','iosTest']
BASE='com.melanoxy.noteelus'
decl=re.compile(r'^(?:@[\w.]+(?:\([^)]*\))?\s+)*(?:(?:public|internal|private|expect|actual|data|sealed|enum|value|annotation|abstract|open|inline|infix|operator|suspend|const|lateinit|tailrec|external|fun|override)\s+)*(class|interface|object|fun|val|var|typealias)\s+(?:<[^>]*>\s+)?(?:[\w.<>?, *]+\.)?`?(\w+)`?')
files={}
for s in SETS:
    for d,_,fs in os.walk(os.path.join(SRC,s,'kotlin')):
        for f in fs:
            if not f.endswith('.kt'): continue
            p=os.path.join(d,f)
            txt=open(p,encoding='utf-8',errors='ignore').read()
            pkg=''
            m=re.search(r'^package\s+([\w.]+)',txt,re.M)
            if m: pkg=m.group(1)
            names=set(); priv=set(); intern=set()
            for line in txt.split('\n'):
                if not line or line[0] in ' \t}/*': continue
                m=decl.match(line)
                if m:
                    names.add(m.group(2))
                    if re.match(r'^(?:@[\w.]+(?:\([^)]*\))?\s+)*private\b',line): priv.add(m.group(2))
                    if re.match(r'^(?:@[\w.]+(?:\([^)]*\))?\s+)*internal\b',line): intern.add(m.group(2))
            imports=re.findall(r'^import\s+([\w.]+)(\.\*)?',txt,re.M)
            body=re.sub(r'^(import|package)\s.*$','',txt,flags=re.M)
            body=re.sub(r'//.*$','',body,flags=re.M)
            toks=set(re.findall(r'[A-Za-z_]\w*',body))
            rel=os.path.relpath(p,SRC)
            files[rel]=dict(set=s,pkg=pkg,names=names,pub=names-priv,imports=imports,toks=toks,intern=intern,lines=txt.count('\n')+1,
                            internal=len(re.findall(r'^\s*(?:@[\w.]+(?:\([^)]*\))?\s+)*internal\b',txt,re.M)))
# index: (pkg,name)->files
idx=collections.defaultdict(set)
for r,f in files.items():
    for n in f['pub']: idx[(f['pkg'],n)].add(r)
pkgs=set(f['pkg'] for f in files.values())
def visible(src,dst):
    # a file in set A can see declarations of set B?
    a=files[src]['set']; b=files[dst]['set']
    if b=='commonMain': return True
    if a==b: return True
    if b=='nonWebMain' and a in('desktopMain','androidMain','iosMain','desktopTest','iosTest'): return True
    if a=='desktopTest' and b=='desktopMain': return True
    if a=='iosTest' and b=='iosMain': return True
    return False
deps=collections.defaultdict(lambda: collections.defaultdict(set))  # src -> dst -> symbols
for r,f in files.items():
    wild=[f['pkg']]
    for imp,star in f['imports']:
        if not imp.startswith(BASE): continue
        if star:
            wild.append(imp); continue
        parts=imp.split('.')
        # find longest prefix that's a package
        for i in range(len(parts)-1,0,-1):
            pk='.'.join(parts[:i])
            if pk in pkgs:
                name=parts[i]
                for t in idx.get((pk,name),()):
                    if t!=r and visible(r,t): deps[r][t].add(name)
                break
    for pk in wild:
        for n in f['toks']:
            for t in idx.get((pk,n),()):
                if t!=r and visible(r,t):
                    if pk==f['pkg'] and n in f['names']: continue  # own decl (overload/actual) – skip
                    deps[r][t].add(n)
pickle.dump((files,{k:dict(v) for k,v in deps.items()}),open('/private/tmp/claude-501/s/745823837104/scratchpad/graph_all.pkl','wb'))
print(len(files),'files',sum(len(v) for v in deps.values()),'edges')
