import sys,os,time,torch,soundfile as sf
from qwen_tts import Qwen3TTSModel
# generate.py <take> <batch> <limit> [ids-file]: speak cards into gen/. Without ids, only those that have no clip in the app yet.
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); DECK=REPO+'/app/src/main/assets/deck.tsv'
take,bs,lim=map(int,sys.argv[1:4]); only=set(open(sys.argv[4]).read().split()) if len(sys.argv)>4 else None
os.makedirs('gen',exist_ok=True)
torch.set_num_threads(4)
def spoken(c,j):
    s=j.split(); o='';i=0
    for ch in c:
        if '\u3400'<=ch<='\u9fff':
            if ch=='咁' and i<len(s) and s[i].strip('?!,.')=='gam2': ch='噉'
            i+=1
        elif ch.isascii() and ch.isalnum(): return c   # mixed text: leave alone
        o+=ch
    return o
R=[l.rstrip('\n').split('\t') for l in list(open(DECK))[1:]]
R=[(r[0],spoken(r[5],r[6])) for r in sorted(R,key=lambda r:(r[7]=='word',len(r[5]))) if (r[0] in only if only else not os.path.exists(REPO+f'/app/src/main/assets/voice/model/{r[0]}.ogg'))]
R=[(i,t if t[-1] in '？！。?!' else t+'。') for i,t in R if not os.path.exists(f'gen/{i}-{take}.wav')][:lim]
t0=time.time(); m=Qwen3TTSModel.from_pretrained('hk',device_map='cpu',dtype=torch.bfloat16); print('load',int(time.time()-t0),len(R),flush=True)
tot=0
for b in range(0,len(R),bs):
    c=R[b:b+bs]; torch.manual_seed(1000*take+b); t0=time.time()
    w,sr=m.generate_custom_voice(text=[t for _,t in c],speaker='hk_voice_343',language='chinese',max_new_tokens=14+6*max(len(t) for _,t in c))
    for (i,_),x in zip(c,w): sf.write(f'gen/{i}-{take}.tmp.wav',x,sr); os.replace(f'gen/{i}-{take}.tmp.wav',f'gen/{i}-{take}.wav')
    s=sum(len(x) for x in w)/sr; print(b,len(c),f'{time.time()-t0:.0f}s for {s:.0f}s audio at {time.strftime("%T")}',[(t,round(len(x)/sr,1)) for (_,t),x in zip(c,w)][:8],flush=True)
