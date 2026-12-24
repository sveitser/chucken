import pycantonese,collections,re,json,os
D=os.path.dirname(pycantonese.__file__)+'/data'
c=collections.Counter(); rd={}
for n in ('hkcancor','cantomap'):
    p=D+'/'+n
    try:
        d=pycantonese.hkcancor() if n=='hkcancor' else pycantonese.read_chat(p) 
    except Exception as e:
        print(n,e,os.listdir(p)[:5]); continue
    k=0
    for u in d.tokens(by_utterance=True):
        t=''.join(x.word for x in u if x.word not in '.,?!'); 
        if u and u[-1].word=='?': t+='？'
        c[t]+=1;k+=1
        rd.setdefault(t,' '.join(x.jyutping or '' for x in u))
    print(n,k)
json.dump([(t,n,rd[t]) for t,n in c.most_common() if t],open('utt.json','w'),ensure_ascii=False)
print(' '.join(f'{t}{n}' for t,n in c.most_common(400) if len(t)>=3))
