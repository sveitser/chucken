import re,json,collections,multiprocessing as m,os,time
F='forum.jl';N=os.path.getsize(F);K=4;t0=time.time()
sp=re.compile(r'[，。！？!?,.\s、；;:：…~～"“”「」()（）]+')
han=re.compile(r'^[\u3400-\u9fff\U00020000-\U0002ffff]{3,12}$')
def f(k):
    # 1 in 2 blocks is plenty for ranking
    c=collections.Counter()
    with open(F,'rb') as h:
        h.seek(N*k//K);h.readline() if k else 0
        end=N*(k+1)//K
        while h.tell()<end and time.time()-t0<50:
            for l in h.readlines(1<<22):
                s=l.decode('utf8','ignore').strip()[12:-2]
                c.update({x for x in sp.split(s) if 3<=len(x)<=12 and han.match(x)})
            h.seek(min(end,h.tell()+(1<<22)));h.readline()
    return collections.Counter({a:b for a,b in c.items() if b>2})
with m.Pool(K) as p:
    c=sum(p.map(f,range(K)),collections.Counter())
json.dump(c.most_common(),open('clause.json','w'),ensure_ascii=False)
print(len(c),time.time()-t0)
print(' '.join(f'{a}{b}' for a,b in c.most_common(700)))
