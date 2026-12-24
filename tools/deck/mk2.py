import re,json,math,collections,ToJyutping,sys
exec(open('mk.py').read().split("cc=opencc")[0].split("amb=[]")[0]); amb=[]
src=open('mk.py').read(); exec(src[src.index('def tone'):src.index('cc=opencc')])
OV.update({'不是':'bù shì','早上好':'zǎoshang hǎo','借过一下':'jièguò yīxià','好久不见':'hǎojiǔ bù jiàn','恭喜发财':'gōngxǐ fācái','好不好':'hǎo bu hǎo','是不是':'shì bu shì','听不懂':'tīng bu dǒng','再说':'zài shuō','一遍':'yī biàn','不会':'bù huì','意思':'yìsi','下个星期':'xià ge xīngqī','几点':'jǐ diǎn','三点':'sān diǎn','五分钟':'wǔ fēnzhōng','一个':'yī ge','两个':'liǎng ge','老婆':'lǎopo','打包带':'dǎbāo dài','公共汽车':'gōnggòng qìchē','多一点':'duō yīdiǎn','真的':'zhēn de','我爱你':'wǒ ài nǐ','好烦':'hǎo fán','去过':'qùguo','很多':'hěn duō','刚刚好':'gānggāng hǎo','一百':'yībǎi','十块钱':'shí kuài qián','躲起来':'duǒ qǐlai','洗衣服':'xǐ yīfu','太贵':'tài guì','借过':'jièguò','多少':'duōshao','六':'liù','女人':'nǚrén','粥':'zhōu','好吃':'hǎochī','食':'shí','好玩':'hǎowán','头':'tóu','猫':'māo','没':'méi','比':'bǐ','这':'zhè','见':'jiàn','打包带走':'dǎbāo dàizǒu','怎么样':'zěnmeyàng','等一等':'děng yi děng','喝水':'hē shuǐ','关灯':'guān dēng','开灯':'kāi dēng','扔掉':'rēngdiào','这里':'zhèlǐ','那里':'nàlǐ','哪里':'nǎlǐ','听':'tīng','字':'zì','吃完':'chī wán','会':'huì','教':'jiāo','地方':'dìfang','人家':'rénjia','远':'yuǎn','闷':'mèn','写':'xiě','差':'chà','结果':'jiéguǒ','吧':'ba','生意':'shēngyi','吐':'tù','假':'jiǎ','追':'zhuī','好处':'hǎochù','尽量':'jǐnliàng','恶心':'ěxin','吵':'chǎo','拽':'zhuǎi','那':'nà','红':'hóng','想一想':'xiǎng yi xiǎng','这次':'zhè cì','穿衣服':'chuān yīfu','没空':'méi kòng','租房子':'zū fángzi','晚一点':'wǎn yīdiǎn','一千':'yīqiān','一万':'yīwàn','踢足球':'tī zúqiú','吃火锅':'chī huǒguō','小声点':'xiǎoshēng diǎn','看电视':'kàn diànshì','一毛钱':'yī máo qián','爸爸妈妈':'bàba māma','我会':'wǒ huì','试一下':'shì yīxià','吓了一跳':'xià le yī tiào','别闹':'bié nào','十五分':'shíwǔ fēn','太酷':'tài kù','说得对':'shuō de duì','先拍':'xiān pāi','闲着':'xiánzhe','太棒了':'tài bàng le','馄饨面':'húntun miàn','有空':'yǒu kòng'})
import opencc; cc=opencc.OpenCC('s2tw')
P=re.compile(r'[，？！]')
def pinyin_of(zh):
    out=[]
    for part in re.split('(，)',re.sub('[？！]','',zh)):
        if part=='，': out[-1]+=','
        else: out+= [w if re.match('[A-Za-z]',w) else py(w) for w in jieba.cut(part,HMM=False)]
    s=' '.join(out)
    for a,b in (('xiānggǎng','Xiānggǎng'),('zhōngguó','Zhōngguó'),('guǎngdōnghuà','Guǎngdōnghuà'),('rìběn','Rìběn'),('shèngdànjié','Shèngdànjié'),('shāoé',"shāo'é"),('shēngrìkuàilè','shēngrì kuàilè'),('zhōngwén','Zhōngwén'),('yīngwén','Yīngwén'),('pǔtōnghuà','Pǔtōnghuà')): s=s.replace(a,b)
    return s+{'？':'?','！':'!'}.get(zh[-1],'')
hk=json.load(open('dict/hkcancor.json')); wk=json.load(open('dict/existingwordcount.json')); wl=json.load(open('dict/wordslist.json'))
V=str.maketrans({'俾':'畀','揾':'搵','來':'嚟','重':'仲','哩':'呢','裏':'裡','噉':'噉','琴':'尋'})
H=collections.Counter()
for w,(n,_) in hk.items(): H[w.translate(V) if w not in('重要','對唔住') else w]+=n; 
for w,(n,_) in hk.items():
    if w not in H: H[w]=n
hT=sum(H.values()); wT=sum(wk.values())
def z(n,t): return math.log10((n+.5)/t*1e6)
def word(w):
    h=z(H.get(w,0),hT); k=z(wk.get(w,0),wT)
    return h if len(w)==1 else .6*h+.4*k   # words.hk counts substrings, which inflates single characters
vocab=set(H)|set(wk)
def score(y):
    s=re.sub('[？！]','',y)
    if s=='蚊': return 0.6   # the corpora mostly mean dollars
    exact=word(s) if s in vocab else -9
    if len(s)<2: return exact
    if len(s)>3:                          # a sentence is as rare as its rarest word, split however suits it best
        w=[9]+[-9]*len(s)
        for j in range(1,len(s)+1):
            for i in range(max(0,j-3),j):
                if s[i:j] in H and (i,j)!=(0,len(s)): w[j]=max(w[j],min(w[i],word(s[i:j])))
        exact=max(exact,w[-1]-.7)
    best={0:(0,[])}                       # fewest words covering the phrase
    for i in range(len(s)):
        if i not in best: continue
        for j in range(i+1,min(len(s),i+5)+1):
            if s[i:j] in vocab or j==i+1:
                c=(best[i][0]+1,best[i][1]+[s[i:j]])
                if j not in best or c[0]<best[j][0]: best[j]=c
    parts=best[len(s)][1]
    return exact if len(parts)==1 and len(s)<4 else max(exact,min(word(w) for w in (parts if len(parts)>1 else s))-.25)   # a phrase comes after its rarest word
rows=[l.rstrip('\n').split('|') for l in open('all.txt')]; sl=[l.rstrip('\n').split('|') for l in open('slang.txt')]
assert all(len(r)==4 for r in rows) and all(len(r)==5 for r in sl),[r for r in rows+sl if len(r) not in(4,5)]
rows.sort(key=lambda r:-score(r[2]))
for n,k in((0,'en'),(1,'zh'),(2,'yue')): print('dup',k,[x for x,v in collections.Counter(r[n] for r in rows+sl).items() if v>1])
han=lambda c:'\u3400'<=c<='\u9fff' or ord(c)>0xffff
for en,zh,y,jp,_ in sl:
    t=[x for c,r in ToJyutping.get_jyutping_list(y) if han(c) for x in (r or '?').split()]
    mine=[s for s,c in zip(jp.split(),[c for c in y if han(c) or c.isdigit()]) if han(c)]
    if t!=mine or y in wl and jp not in wl[y]: print('slang?',y,mine,t,wl.get(y))
with open('deck.tsv','w') as f:
    f.write('id\tenglish\tsimplified\ttraditional\tpinyin\tcantonese\tjyutping\tkind\tnote\n')
    for i,r in enumerate(rows,1): f.write('\t'.join([str(i),r[0],r[1],cc.convert(r[1]),pinyin_of(r[1]),r[2],r[3],'everyday',''])+'\n')
    for i,r in enumerate(sl,1): f.write('\t'.join([f's{i}',r[0],r[1],cc.convert(r[1]),pinyin_of(r[1]),r[2],r[3],'slang',r[4]])+'\n')
print(len(rows),len(sl),'ambiguous',*dict.fromkeys(amb))
print('TOP',' '.join(r[2] for r in rows[:110])); print('MID',' '.join(r[2] for r in rows[400:430])); print('END',' '.join(r[2] for r in rows[-40:]))
