# check.py: write down what a speech recogniser hears in each clip. usage: check.py out.json files...
import sys,json,re,glob,os,subprocess,numpy as np,sherpa_onnx,concurrent.futures as c
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); DECK=REPO+'/app/src/main/assets/deck.tsv'
R={}
for l in list(open(DECK))[1:]:
    r=l.rstrip('\n').split('\t'); R[r[0]]=r
rec=sherpa_onnx.OfflineRecognizer.from_sense_voice(model='asr/model.int8.onnx',tokens='asr/tokens.txt',language='yue',use_itn=False,num_threads=2)
def load(f): return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f,'-ar','16000','-ac','1','-f','f32le','-'],capture_output=True).stdout,np.float32)
def one(f):
    i=re.split('~',os.path.basename(f))[1] if '~' in f else re.sub(r'-\d\.wav$','',os.path.basename(f))
    a=load(f); r=R[i]
    if len(a)<800: return dict(f=f,id=i,dur=0,hyp='')
    s=rec.create_stream(); s.accept_waveform(16000,np.concatenate([np.zeros(4000,np.float32),a,np.zeros(4000,np.float32)])); rec.decode_stream(s); h=s.result.text
    lvl=np.sqrt(np.convolve(a**2,np.ones(320)/320,'same')); on=np.where(lvl>max(.02*lvl.max(),1e-4)*2.5)[0]
    n=len(r[6].split())
    return dict(f=f,id=i,kind=r[7],card=r[5],hyp=h,dur=round(len(a)/16000,2),voiced=round((on[-1]-on[0])/16000,2),per=round((on[-1]-on[0])/16000/n,2))
fs=sys.argv[2:]
with c.ThreadPoolExecutor(2) as e: out=list(e.map(one,fs))
json.dump(out,open(sys.argv[1],'w'),ensure_ascii=False)
print(len(out),'clips')
