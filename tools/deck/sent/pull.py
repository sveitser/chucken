import sys,json,urllib.request,pyarrow.parquet as pq,concurrent.futures as c,requests,io
i,cols,out,lim=sys.argv[1],sys.argv[2].split(','),sys.argv[3],int(sys.argv[4])
urls=[f['url'] for f in json.load(urllib.request.urlopen(f'https://datasets-server.huggingface.co/parquet?dataset={i}'))['parquet_files']]
class R(io.RawIOBase):
    def __init__(s,u):
        s.s=requests.Session();r=s.s.head(u,allow_redirects=True,timeout=20);s.u=r.url;s.n=int(r.headers['content-length']);s.p=0
    def seekable(s):return True
    def readable(s):return True
    def tell(s):return s.p
    def seek(s,o,w=0):s.p=o if w==0 else s.p+o if w==1 else s.n+o;return s.p
    def readinto(s,b):
        if s.p>=s.n or not len(b):return 0
        d=s.s.get(s.u,headers={'Range':f'bytes={s.p}-{min(s.n,s.p+len(b))-1}'},timeout=30).content;b[:len(d)]=d;s.p+=len(d);return len(d)
def f(u):
    p=pq.ParquetFile(R(u),buffer_size=0);n=p.schema_arrow.names
    use=[x for x in cols if x in n] 
    if not use: print(n);return []
    return p.read(columns=use).to_pylist()
with c.ThreadPoolExecutor(8) as e, open(out,'w') as o:
    k=0
    for rows in e.map(f,urls[:lim]):
        for r in rows: o.write(json.dumps(r,ensure_ascii=False)+'\n');k+=1
    print(i,len(urls),'files',k,'rows')
