import re,json,math,collections,csv,sys
sys.path.insert(0,'.')
import ToJyutping
from pypinyin import lazy_pinyin,Style
from pypinyin.contrib.tone_convert import to_tone
from opencc import OpenCC
sys.path.insert(0,'sent')
cc=OpenCC('s2t')
P='啊呀啦喇囉嘅㗎架喎咩呢吖嘞囖吓𡃉嚹𠸏咋啫嗎'
ns={}
src=open('sent/cand.py').read(); exec(src[src.index('P='):src.index('f=collections')].replace("P='","P='"),{'re':re},ns) if 0 else None
exec(compile("import re\n"+src[src.index("P='"):src.index('f=collections')],'n','exec'))
f=collections.Counter()
for a,b in json.load(open('sent/clause.json')): f[norm(a)]+=b
u=collections.Counter()
for t,n,_ in json.load(open('sent/utt.json')): u[norm(t)]+=n
W=json.load(open('dict/hkcancor.json')); fr={k:v[0] for k,v in W.items()}; fr['嘢']=1500; fr['咁']=fr.get('噉',0)+fr.get('咁',0)
def seg(s):
    b=[(0,0)]+[(-1e9,0)]*len(s)
    for i in range(len(s)):
        for l in range(1,6):
            w=s[i:i+l]
            if i+l>len(s):break
            p=math.log(fr[w]/150000) if w in fr else -13*l
            if b[i][0]+p>b[i+l][0]: b[i+l]=(b[i][0]+p,i)
    o=[];i=len(s)
    while i:o.append(s[b[i][1]:i]);i=b[i][1]
    return o
han=lambda c:'\u3400'<=c<='\u9fff' or ord(c)>0xffff
def score(y):
    h=''.join(c for c in y if han(c)); k=norm(y); w=[math.log(fr.get(x,.5)) for x in seg(h)]
    return 1.0*math.log(1+f[k]+25*u[k]) + .55*min(w)+.25*sum(w)/len(w) - .22*len(h)
# readings: final particles and spoken forms the dictionary misses
FIX=json.load(open('sent/fix.json'))
def jp(y):
    r=jp0(y)
    for a,b in (('唔係呀','m4 hai6 aa3'),):
        if y==a: r=b
    q=[c for c in y if han(c)]; t=r.split(); assert len(q)==len(t),(y,r)
    def put(sub,rd):
        i=''.join(q).find(sub)
        while i>=0:
            t[i:i+len(sub)]=rd.split(); i=''.join(q).find(sub,i+1)
    for a,b in {'呢度':'ni1 dou6','返到':'faan1 dou3','聽到':'teng1 dou2','抖':'tau2','呃':'ngaak1','人話我':'jan4 waa6 ngo5','會咁':'wui5 gam2','使咁':'sai2 gam2','好咁':'hou2 gam2','咁講':'gam2 gong2','咁話':'gam2 waa6','咁我':'gam2 ngo5'}.items(): put(a,b)
    if y in ('咁又係','咁又點呀？'): t[0]='gam2'
    if y in ('就係咁簡單','就係咁多喇'): t[2]='gam3'
    return ' '.join(t)
def jp0(y):
    if y in FIX: return FIX[y]
    o=[]
    for c,r in ToJyutping.get_jyutping_list(y):
        if han(c): o.append((r or '?').split()[0])
    return ' '.join(o)
PY={"nǎ'ér":"nǎr","zhè'ér":"zhèr","dàihuì'er":"dàihuìr",'péngyǒu':'péngyou','xǐhuān':'xǐhuan','zhīdào':'zhīdao','xièxiè':'xièxie','míngzì':'míngzi','dōngxī':'dōngxi','rènshí':'rènshi','shíhòu':'shíhou','kèqì':'kèqi','qīngchǔ':'qīngchu','shūfú':'shūfu','máfán':'máfan','gàosù':'gàosu','kànkàn':'kànkan','xiǎngxiǎng':'xiǎngxiang','wènwèn':'wènwen','děngděng':'děngdeng','guàngguàng':'guàngguang','bāngbāngwǒ':'bāngbang wǒ','xiāoxī':'xiāoxi','xiūxī':'xiūxi','rìběn':'Rìběn','wàngjiǎo':'Wàngjiǎo','guǎngdōnghuà':'Guǎngdōnghuà','pǔtōnghuà':'Pǔtōnghuà','yīxià':'yíxià','yīyàng':'yíyàng','kěbù yídìng':'kě bù yídìng','duìbùqǐ':'duìbuqǐ','yīdiǎn':'yìdiǎn','yī biàn':'yí biàn','nánpéngyǒu':'nánpéngyou','biéguǎn wǒ':'bié guǎn wǒ','bùhǎo':'bù hǎo','bùkěnéng':'bù kěnéng','nòng hǎo':'nòng hǎo','zhǎochá':'zhǎochá',"wǒ'àinǐ":'wǒ ài nǐ','hǎoxiǎngnǐ':'hǎo xiǎng nǐ','shuōdéduì':'shuō de duì','tǐngbùcuò':'tǐng búcuò','hěnnánshuō':'hěn nán shuō','gěiwǒfā':'gěi wǒ fā','hǎokāixīn':'hǎo kāixīn','hǎofán':'hǎo fán','dōuxíng':'dōu xíng','bùzǎole':'bù zǎo le','qùbùqù':'qù bú qù','xǐbùxǐhuān':'xǐ bù xǐhuan','suànleba':'suàn le ba','biéshǎle':'bié shǎ le','biénào':'bié nào','biékū':'bié kū','biéshēngqì':'bié shēngqì','biéchǎo':'bié chǎo','biéguǎn':'bié guǎn','biélǐ':'bié lǐ','shì búshì':'shì bú shì','búdào':'bú dào','bùtàihǎo':'bú tài hǎo','bùxiǎng':'bù xiǎng','bùhǎokàn':'bù hǎokàn','búshìgùyì':'bú shì gùyì','zhǐyǒu':'zhǐyǒu','zhèmewǎn':'zhème wǎn','hǎohǎoxiào':'hǎo hǎoxiào','duōyìdiǎn':'duō yìdiǎn','cuòchē':'cuò chē','shuìbùzhe':'shuì bu zháo','chībùwán':'chī bu wán','kànbújiàn':'kàn bu jiàn','láibùjí':'lái bu jí','shòubùliǎo':'shòu bu liǎo','jièguòyīxià':'jièguò yíxià','shuōzhēnde':'shuō zhēn de','xiǎngdéměi':'xiǎng de měi','zuòdéhǎo':'zuò de hǎo','hǎotīng':'hǎotīng','hǎojiǔbújiàn':'hǎojiǔ bú jiàn','hǎokùn':'hǎo kùn','hǎocǎn':'hǎo cǎn','tārén':'tā rén','shēngrìkuàilè':'shēngrì kuàilè','shèngdànkuàilè':'Shèngdàn kuàilè','làngfèishíjiān':'làngfèi shíjiān','zàiliáo':'zài liáo','bùrú':'bùrú','zhèjiā':'zhè jiā','hǎoduō':'hǎo duō','dōng xī':'dōngxi','zìjǐ':'zìjǐ','piányi':'piányi','biéjù':'bié jù','piàoliàng':'piàoliang','bùyòng':'búyòng','bùzhīdào':'bù zhīdao','bùhǎoyìsī':'bù hǎoyìsi','wúsuǒwèi':'wúsuǒwèi','xíngbùxíng':'xíng bu xíng','jǐdiǎn':'jǐ diǎn','méikòng':'méi kòng','bùyuǎn':'bù yuǎn','xué guǎng':'xué Guǎng'}
def tidy(o):
    for a,b in PY.items(): o=re.sub(r'(?<![^\W])'+re.escape(a)+r'(?![^\W])',b,o)
    o=o.replace(' - ','-').replace('shuō dé','shuō de').replace('dǔ dé','dǔ de').replace('rèn bù rènshi','rèn bu rènshi').replace('a chūkǒu','A chūkǒu')
    o=re.sub(r'\bbù(?= [^ āáǎēéěīíǐōóǒūúǔǖǘǚ]*[àèìòùǜ])','bú',o)
    return o
def py(z):
    if 'py:'+z in FIX: return FIX['py:'+z]
    import jieba; jieba.setLogLevel(60); [jieba.del_word(x) for x in ("你好","好吃到","真可","好开","我会","是不是","好不好","能不能","有没有","好饿")]; o=''
    for w in jieba.cut(z,HMM=False):
        if re.match(r'^[，。！？,!? ]+$',w): o=o.rstrip()+{'，':', ','。':'.','！':'!','？':'?'}.get(w,w); continue
        s=lazy_pinyin(w,style=Style.TONE)
        o+=(' ' if o and not o.endswith(' ') else '')+''.join((("'" if i and x[0] in 'aāáǎàeēéěèoōóǒò' else '')+x) for i,x in enumerate(s))
    return tidy(o.strip())
if __name__=='__main__':
    OLDS='36 57 65 87 88 106 180 181 188 213 248 252 317 341 360 420 549 554 596 600 621 641 657 665 673 710 664 652 712 755 743'.split()
    ALIAS={'點算好呀？':'433','你喺邊呀？':'263','食咗飯未呀？':'609','我好掛住你呀':'610','算吧啦':'703','係咪你㗎？':'392','你去邊呀？':'262','真係可惜':'644','早抖喇':'812','可唔可以平啲呀？':'378','我學緊講廣東話':'661'}
    S=[l.rstrip('\n').split('|') for l in open('sent/s.txt')]; S.sort(key=lambda r:-score(r[2]))
    old=[l.rstrip('\n').split('\t') for l in open('sent/old.tsv')][1:]
    old=[r for r in old if not r[0].startswith('p') and not (r[0][0]=='s' and int(r[0][1:])>43)]
    for r in old:
        if r[7]=='everyday': r[7]='sentence' if r[0] in OLDS else 'word'
    k2=lambda y:norm(y)
    by={k2(r[5]):r for r in old if r[7]=='word' or r[7]=='sentence'}
    byid={r[0]:r for r in old}
    out=[];n=0;used=set()
    for en,zh,y in S:
        o=by.get(k2(y)) or byid.get(ALIAS.get(y))
        if o and o[0] not in used and len(''.join(filter(han,y)))>=3: i=o[0];used.add(i)
        else: n+=1;i=f'p{n}'
        out.append([i,en,zh,cc.convert(zh),py(zh),y,jp(y),'sentence',''])
    SL=[l.rstrip('\n').split('|') for l in open('sent/slang2.txt')]
    sl=[r for r in old if r[7]=='slang']+[[f's{44+i}',en,zh,cc.convert(zh),py(zh),y,jp(y),'slang',note] for i,(en,zh,y,note) in enumerate(SL)]
    sent=sorted(out+[r for r in old if r[7]=='sentence' and r[0] not in used],key=lambda r:-score(r[5]))
    for r in sent: r[4]=tidy(r[4]).replace('piāo bú','piào bu').replace('tóutòng','tóuténg' if '疼' in r[2] else 'tóutòng')
    rows=sent+[r for r in old if r[7]=='word' and r[0] not in used]+sl
    open('sent/deck.tsv','w').write('id\tenglish\tsimplified\ttraditional\tpinyin\tcantonese\tjyutping\tkind\tnote\n'+''.join('\t'.join(r)+'\n' for r in rows))
    print(len(out),'merged',len(used),len(rows))
    for c in(0,1,2,5):
        d=collections.defaultdict(list)
        for r in rows:d[r[c]].append(r[0]+':'+r[5])
        print(c,[(k,v) for k,v in d.items() if len(v)>1])
    if len(sys.argv)>1:
        for r in out+sl[43:]: print(r[0],r[5],r[6],'|',r[2],r[4],sep=' ')
