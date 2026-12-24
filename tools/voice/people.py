# people.py [folder]: find recordings of real people saying a card, by caption, and save them as <source>~<card>~<row>.mp3.
# Reads the datasets over HTTP range requests: only the caption column, then only the rows that match. About two minutes.
import collections,io,json,os,sys,concurrent.futures as c,urllib.request,requests,pyarrow.parquet as pq
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); DECK=REPO+'/app/src/main/assets/deck.tsv'
OUT=sys.argv[1] if len(sys.argv)>1 else 'real'; os.makedirs(OUT,exist_ok=True)
SETS=[('yt','ming030890/youtube_caption_yue','caption',6),('cv','JackyHoCL/common_voice_22_yue','sentence',4)] # at most this many clips a card
class Remote(io.RawIOBase):
    def __init__(s,u): s.s=requests.Session(); r=s.s.head(u,allow_redirects=True,timeout=20); s.u=r.url; s.n=int(r.headers['content-length']); s.p=0
    def seekable(s): return True
    def readable(s): return True
    def tell(s): return s.p
    def seek(s,o,w=0): s.p=o if w==0 else s.p+o if w==1 else s.n+o; return s.p
    def readinto(s,b):
        if s.p>=s.n or not len(b): return 0
        d=s.s.get(s.u,headers={'Range':f'bytes={s.p}-{min(s.n,s.p+len(b))-1}'},timeout=60).content; b[:len(d)]=d; s.p+=len(d); return len(d)
# Only spellings of the same word are folded. Anything looser matches the wrong card.
SAME=str.maketrans({'啊':'呀','吖':'呀','噉':'咁','架':'㗎','嚟':'黎','來':'黎','俾':'畀','依':'呢'})
def key(s): return ''.join(x for x in s.lower().translate(SAME) if x.isalnum())
cards=collections.defaultdict(list)
for l in list(open(DECK))[1:]: r=l.split('\t'); cards[key(r[5])].append(r[0])
def files(i): return [x['path'] for x in json.load(urllib.request.urlopen(f'https://huggingface.co/api/datasets/{i}/tree/main/data',timeout=20)) if x['path'].endswith('.parquet') and 'invalid' not in x['path'] and 'other' not in x['path']]
def opened(i,f): return pq.ParquetFile(Remote(f'https://huggingface.co/datasets/{i}/resolve/main/{f}'),buffer_size=0)
def find(a):
    try: return a,[(k,d) for k,x in enumerate(opened(a[1],a[2]).read(columns=[a[3]]).column(0).to_pylist()) for d in cards.get(key(x),[])]
    except Exception as e: print(a[2],repr(e)[:100],flush=True); return a,[]
def save(a):
    (s,i,f),rows=a; n0=0
    try:
        p=opened(i,f)
        for g in range(p.num_row_groups):
            n=p.metadata.row_group(g).num_rows; m=[z for z in rows if n0<=z[0]<n0+n]
            if m:
                t=p.read_row_group(g,columns=['audio'])
                for k,d in m:
                    b=t.slice(k-n0,1).to_pylist()[0]['audio']['bytes']
                    if b: open(f'{OUT}/{s}~{d}~{k}.mp3','wb').write(b)
            n0+=n
    except Exception as e: print(f,repr(e)[:100],flush=True)
if __name__=='__main__':
    with c.ThreadPoolExecutor(6) as e:
        jobs=[(s,i,f,col,most) for s,i,col,most in SETS for f in files(i)]; got=collections.Counter(); want=collections.defaultdict(list)
        for (s,i,f,_,most),rows in e.map(find,jobs):
            for k,d in rows:
                if got[s,d]<most: got[s,d]+=1; want[s,i,f].append((k,d))
        list(e.map(save,want.items()))
    print(len(os.listdir(OUT)),'clips of',len({x.split('~')[1] for x in os.listdir(OUT)}),'cards')
