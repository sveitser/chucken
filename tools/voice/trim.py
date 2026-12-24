# trim.py: the model sometimes says a short card and then babbles on. Cut poor clips at their first pause, as take 7.
import glob,json,os,numpy as np,soundfile as sf
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); DECK=REPO+'/app/src/main/assets/deck.tsv'
N={l.split('\t')[0]:len(l.split('\t')[6].split()) for l in list(open(DECK))[1:]}
best={}
for i in open('redo.txt').read().split():
    for f in sorted(glob.glob(f'gen/{i}-[1-6].wav')):
        a,sr=sf.read(f); w=sr//50; lvl=np.sqrt(np.convolve(a**2,np.ones(w)/w,'same')); top=np.percentile(lvl,95); loud=lvl>top*.08
        s=np.argmax(loud); n=N[i]; need=int(.05*sr); t=s+int(.13*n*sr); end=None
        while t<min(len(a)-need,s+int((.45*n+.25)*sr)):
            if not loud[t:t+need].any(): end=t; break
            t+=w//4
        # Only worth it if real sound follows the pause.
        if end and loud[end+need:].sum()>.15*sr: best.setdefault(i,(f,a[:end+need],sr))
for i,(f,a,sr) in best.items(): a=a.copy(); a[-sr//50:]*=np.linspace(1,0,sr//50); sf.write(f'gen/{i}-7.wav',a,sr)
print('trimmed',len(best))
