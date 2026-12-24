# check.py: recognise clips, compare by Jyutping with the card. usage: check.py out.json files...
import sys,json,re,glob,os,subprocess,numpy as np,sherpa_onnx,ToJyutping,concurrent.futures as c
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); DECK=REPO+'/app/src/main/assets/deck.tsv'
R={}
for l in list(open(DECK))[1:]:
    r=l.rstrip('\n').split('\t'); R[r[0]]=r
rec=sherpa_onnx.OfflineRecognizer.from_sense_voice(model='asr/model.int8.onnx',tokens='asr/tokens.txt',language='yue',use_itn=False,num_threads=2)
def load(f): return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f,'-ar','16000','-ac','1','-f','f32le','-'],capture_output=True).stdout,np.float32)
def syl(t): return [j for _,x in ToJyutping.get_jyutping_list(t) if x for j in x.split()]
def base(s):  # merge what Hong Kong speech merges, drop the tone
    s=re.sub(r'\d','',s); s=re.sub('^ng','',s); s=re.sub('^n','l',s); s=re.sub('^gw(?=o)','g',s); return 'm' if s in('','m') else s
def ed(a,b):
    d=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        p,d[0]=d[0],i
        for j,y in enumerate(b,1): p,d[j]=d[j],min(d[j]+1,d[j-1]+1,p+(x!=y))
    return d[-1]
def one(f):
    i=re.split('~',os.path.basename(f))[1] if '~' in f else re.sub(r'-\d\.wav$','',os.path.basename(f))
    a=load(f); r=R[i]; want=r[6].split()
    if len(a)<800: return dict(f=f,id=i,err=1,dur=0,hyp='')
    s=rec.create_stream(); s.accept_waveform(16000,np.concatenate([np.zeros(4000,np.float32),a,np.zeros(4000,np.float32)])); rec.decode_stream(s); h=s.result.text
    got=syl(h); lvl=np.sqrt(np.convolve(a**2,np.ones(320)/320,'same')); on=np.where(lvl>max(.02*lvl.max(),1e-4)*2.5)[0]
    n=len(want)
    return dict(f=f,id=i,kind=r[7],card=r[5],hyp=h,err=ed([base(x) for x in want],[base(x) for x in got])/n,tone=ed(want,got)/n,dur=round(len(a)/16000,2),voiced=round((on[-1]-on[0])/16000,2),per=round((on[-1]-on[0])/16000/n,2))
fs=sys.argv[2:]
with c.ThreadPoolExecutor(2) as e: out=list(e.map(one,fs))
json.dump(out,open(sys.argv[1],'w'),ensure_ascii=False)
print(len(out),'clips; exact syllables',sum(x['err']==0 for x in out),'; <=.25',sum(x['err']<=.25 for x in out),'; >.5',sum(x['err']>.5 for x in out))
