import pycantonese,collections,json
c=pycantonese.hkcancor(); cnt=collections.Counter(); jy=collections.defaultdict(collections.Counter)
for t in c.tokens():
    w=t.word
    if any('\u3400'<=x<='\u9fff' or ord(x)>0xffff for x in w): cnt[w]+=1; jy[w][t.jyutping]+=1
print('hkcancor types',len(cnt),'tokens',sum(cnt.values()))
json.dump({w:[n,jy[w].most_common(1)[0][0]] for w,n in cnt.items()},open('dict/hkcancor.json','w'),ensure_ascii=False)
have={l.split('|')[2].strip('？！') for l in open('deck.txt')}
try: wc=json.load(open('dict/wordcount.json')); print('wordshk',len(wc),list(wc.items())[:5])
except Exception as e: print(e); wc={}
miss=[(w,n) for w,n in cnt.most_common(1500) if w not in have]
print(len(miss)); print(' '.join(f'{w}{n}' for w,n in miss[:900]))
