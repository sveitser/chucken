import re,json,collections,ToJyutping
han=lambda c:'\u3400'<=c<='\u9fff' or ord(c)>0xffff
wl=json.load(open('dict/wordslist.json')); hk=json.load(open('dict/hkcancor.json'))
print(type(wl),len(wl),list(wl.items())[:2] if isinstance(wl,dict) else wl[:3])
rows=[l.rstrip('\n').split('|') for l in open('all.txt')]
print(len(rows),[r for r in rows if len(r)!=4])
for k,n in((0,'en'),(1,'zh'),(2,'yue')):
    print('dup',n,[x for x,v in collections.Counter(r[k] for r in rows).items() if v>1])
for en,zh,y,jp in rows:
    s=jp.split(); w=re.sub('[？！]','',y)
    if len(s)!=sum(map(han,w)): print('COUNT',en,y,jp); continue
    t=[x for c,r in ToJyutping.get_jyutping_list(w) if han(c) for x in (r or '?').split()]
    d=[f'{c}:{a}/{b}' for c,a,b in zip(w,s,t) if a!=b]
    ref=wl.get(w) if isinstance(wl,dict) else None
    if d or (ref and jp not in ref): print(en,'|',w,jp,d,'words.hk',ref)
