#!/usr/bin/env python3
"""Moves one theme section of MainActivity into its own class (used for the MainActivity split, ACIKLAR #13).
Usage: python scripts/tema-bol.py '<json config>' from home/src/main/java/app/sedir/home; see the commit that moved Caz for a config."""
import io,re,sys,json
cfg=json.loads(sys.argv[1])
f='MainActivity.java'; s=io.open(f,encoding='utf-8').read(); L=s.split('\n')
st=next(i for i,l in enumerate(L) if l.startswith(cfg['start']))
en=next(i for i,l in enumerate(L) if i>st and l.startswith('    // =================='))
block=L[st:en]
while block and block[-1].strip()=='': block.pop()
body='\n'.join(block[1:])
for o in cfg.get('drop',[]):
    assert body.count(o)==1,o; body=body.replace(o,'')
ren=cfg['ren']
for k in sorted(ren,key=len,reverse=True): body=re.sub(r'\b'+k+r'\b',ren[k],body)
body=body.replace('(this,','(home,').replace('(this)','(home)').replace('this::openMusicPanel','home::openMusicPanel')
for m in cfg['m']: body=re.sub(r'(?<![.\w])'+m+r'\(','home.'+m+'(',body)
for m in cfg['f']: body=re.sub(r'(?<![.\w"])'+m+r'\b(?![(":])','home.'+m,body)
for m in cfg['static']: body=re.sub(r'(?<![.\w"])'+m+r'\b','MainActivity.'+m,body)
body=re.sub(r'^    private ','    ',body,flags=re.M)
imports=cfg['imports']
cls='package app.sedir.home;\n\n'+'\n'.join('import %s;'%i for i in imports)+'\n\n/**\n * '+cfg['doc']+'\n */\nfinal class '+cfg['cls']+' {\n    private final MainActivity home;\n\n    '+cfg['cls']+'(MainActivity home) { this.home = home; }\n\n'+body+'\n}\n'
io.open(cfg['cls']+'.java','w',encoding='utf-8',newline='').write(cls)
L=L[:st]+['    // ================================================================== '+cfg['title']+': '+cfg['cls']+'.java','    private '+cfg['cls']+' '+cfg['var']+';','']+cfg.get('keep',[])+L[en:]
s='\n'.join(L)
for o,n in cfg['repl']:
    assert s.count(o)==1,o; s=s.replace(o,n)
for name in cfg['m']+cfg['f']+cfg['static']:
    pat=re.compile(r'^(    )private ((?:static |final |volatile )*[\w<>\[\]., ?]+? (?:[\w, ]*\b)?'+name+r'\b)',re.M)
    s,n=pat.subn(r'\1\2',s,count=1)
left=re.findall(r'\b'+cfg['prefix']+r'[A-Z]\w*',s)
left=[x for x in left if x not in cfg.get('allow',[])]
assert not left, set(left)
io.open(f,'w',encoding='utf-8',newline='').write(s)
print('ok', len(block))
