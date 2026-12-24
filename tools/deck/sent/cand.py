import json,re,collections
P='啊呀啦喇囉嘅㗎架喎咩呢吖嘞囖吓𡃉嚹𠸏咋啫喇嗎'
def norm(s):
    s=re.sub(r'[^\u3400-\u9fff\U00020000-\U0002ffff]','',s).replace('"噉','噉').replace('咁樣','噉樣').replace('乜嘢','咩').replace('甚麼','咩').replace('咩嘢','咩').replace('左','咗').replace('比','俾').replace('黎','嚟').replace('洗','使').replace('依家','而家').replace('噉','咁').replace('曬','晒').replace('哂','晒').replace('哋','地').replace('吓','下').replace('嘢','野').replace('喺','係').replace('梗','緊')
    return s.rstrip(P) or s
f=collections.Counter()
for a,b in json.load(open('clause.json')): f[norm(a)]+=b
u=collections.Counter()
for t,n,_ in json.load(open('utt.json')): u[norm(t)]+=n
pool={}
def add(t,src):
    t=t.strip().replace(' ','')
    h=re.sub(r'[^\u3400-\u9fff\U00020000-\U0002ffff]','',t)
    if 3<=len(h)<=12 and not re.search('[A-Za-z0-9]',t): pool.setdefault(norm(t),(t,src))
for l in open('yue'): add(l.rstrip('\n').split('\t')[2],'t')
for l in open('whk.jl'): add(json.loads(l)['text'],'w')
for t,n,_ in json.load(open('utt.json')):
    if n>1: add(t,'c')
r=[(f[k]+25*u[k],t,s) for k,(t,s) in pool.items() if len(k)>1]
r.sort(reverse=True)
json.dump(r,open('cand.json','w'),ensure_ascii=False)
print(len(pool),sum(x[0]>0 for x in r))
print(' '.join(f'{t}{n}' for n,t,s in r[:1100]))
