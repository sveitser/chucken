# pitch.py <out.json> <clips>: typical pitch in Hz, to find people whose voice was sped up. Needs librosa and ffmpeg.
import sys,json,os,subprocess
os.environ.setdefault('OMP_NUM_THREADS','1'); os.environ.setdefault('OPENBLAS_NUM_THREADS','1')
import numpy as np,librosa
from concurrent.futures import ProcessPoolExecutor
def one(f):
    raw=subprocess.run(['ffmpeg','-v','error','-i',f,'-ac','1','-ar','16000','-f','f32le','-'],capture_output=True).stdout
    if len(raw)<4000: return f,None
    y=librosa.util.normalize(np.frombuffer(raw,np.float32))
    p,voiced,sure=librosa.pyin(y,fmin=65,fmax=1000,sr=16000,frame_length=1024,hop_length=256)
    p=p[voiced&(sure>.3)] if (voiced&(sure>.3)).sum()>4 else p[voiced]
    return f,float(np.median(p)) if len(p)>3 else None
if __name__=='__main__':
    with ProcessPoolExecutor() as x: json.dump(dict(x.map(one,sys.argv[2:],chunksize=8)),open(sys.argv[1],'w'))
