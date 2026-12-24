# choose the best clip per card, clean it up and write it as an asset
import json,glob,os,re,subprocess,sys,collections,ToJyutping,concurrent.futures as c
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); DECK=REPO+'/app/src/main/assets/deck.tsv'
R={l.split('\t')[0]:l.rstrip('\n').split('\t') for l in list(open(DECK))[1:]}
def base(s):  # merge what Hong Kong speech merges, drop the tone
    s=re.sub(r'\d','',s); s=re.sub('^ng','',s); s=re.sub('^n','l',s); s=re.sub('^gw(?=o)','g',s); return 'm' if s in('','m') else s
def score(want,hyp,f):
    """Edits from what was heard to the card, per syllable. A character may be read any way it can be, and a missing syllable is worse than a misheard one."""
    got=[{f(j) for x in v for j in x.split()} for _,v in ToJyutping.get_jyutping_candidates(hyp) if v]; got=[g for g in got if g]
    d=[float(j) for j in range(len(got)+1)]
    for i,w in enumerate(want,1):
        p,d[0]=d[0],i*1.5
        for j,g in enumerate(got,1): p,d[j]=d[j],min(d[j]+1.5,d[j-1]+1,p+(f(w) not in g))
    return d[-1]/len(want),len(got)
# Videos with a sped-up voice are understood perfectly and sound like helium. Ordinary people stay below this.
PITCH=json.load(open('pitch.json')) if os.path.exists('pitch.json') else {}; HELIUM=370
C=collections.defaultdict(list)
for f in ['c-real.json']+sorted(glob.glob('c-gen*.json')):
    for x in json.load(open(f)):
        if 'per' not in x: continue
        want=R[x['id']][6].split(); (x['err'],heard),(x['tone'],_)=score(want,x['hyp'],base),score(want,x['hyp'],str)
        # A trimmed clip has to hold the whole card.
        if x['f'].endswith(('-7.wav','-8.wav')) and heard<len(want): continue
        x['src']='yt' if 'yt~' in x['f'] else 'cv' if 'cv~' in x['f'] else 'gen'
        C[x['id']].append(x)
model={};people={};redo=[]
for i,r in R.items():
    n=len(r[6].split())
    p=[x for x in C[i] if x['src']!='gen' and x['err']==0 and (PITCH.get(x['f']) or 0)<HELIUM and .14<=x['per']<=.5]
    if p: people[i]=min(p,key=lambda x:(x['src']!='yt',x['tone'],abs(x['per']-.24)))
    g=[x for x in C[i] if x['src']=='gen']
    def cost(x): return (x['err']+max(0,x['per']-(.5 if n>2 else .8))*2+max(0,.12-x['per'])*5, x['tone'], x['per'])
    if g:
        b=min(g,key=cost); b['cost']=round(cost(b)[0],2)
        if b['cost']<1.3: model[i]=b
        if b['cost']>0.05: redo.append(i)
json.dump(dict(model=model,people=people),open('picked.json','w'),ensure_ascii=False); open('redo.txt','w').write(' '.join(redo))
k=lambda d:dict(collections.Counter(R[i][7] for i in d))
print('model',len(model),k(model),'people',len(people),k(people),collections.Counter(x['src'] for x in people.values()),'redo',len(redo),k(redo),'no clip',len(R)-len(model))
if '-w' in sys.argv:
    O=REPO+'/app/src/main/assets/voice'; M='written.json'; done=json.load(open(M)) if os.path.exists(M) else {}
    # Gentle, or soft first consonants go with the silence.
    T='silenceremove=start_periods=1:start_threshold=-55dB:start_silence='
    def enc(a):
        k,f=a
        subprocess.run(['ffmpeg','-y','-v','error','-i',f,'-af',f'aresample=48000,highpass=f=70,{T}0.15,areverse,{T}0.2,areverse,loudnorm=I=-17:TP=-1.5,aresample=48000,afade=t=in:d=0.01','-ac','1','-c:a','libopus','-b:a','48k','-map_metadata','-1',f'{O}/{k}.ogg'],check=True)
    J={f'model/{i}':x['f'] for i,x in model.items()}|{f'people/{i}':x['f'] for i,x in people.items()}
    # Only what changed, so that git does not store the same clip twice.
    for k in set(done)-set(J):
        if os.path.exists(f'{O}/{k}.ogg'): os.remove(f'{O}/{k}.ogg')
        del done[k]
    J={k:f for k,f in J.items() if done.get(k)!=f or not os.path.exists(f'{O}/{k}.ogg')}
    for d in('model','people'): os.makedirs(f'{O}/{d}',exist_ok=True)
    with c.ThreadPoolExecutor(2) as e: list(e.map(enc,J.items()))
    json.dump(done|J,open(M,'w')); print('wrote',len(J))
    for d in('model','people'): print(d,len(os.listdir(f'{O}/{d}')),round(sum(os.path.getsize(f'{O}/{d}/{f}') for f in os.listdir(f'{O}/{d}'))/1e6,1),'MB')
