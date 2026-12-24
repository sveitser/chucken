import re,jieba,opencc,collections,logging
jieba.setLogLevel(logging.ERROR)
from pypinyin import lazy_pinyin,Style
from pypinyin.contrib.tone_convert import tone3_to_tone,to_tone
ced=collections.defaultdict(list)
for l in open('dict/cedict.txt'):
    m=re.match(r'(\S+) (\S+) \[(.*?)\] /(.*)/',l)
    if m and not re.match(r'(old |archaic |Japanese |erhua )?variant of|surname',m[4]) : ced[m[2]].append((m[3],m[4]))
OV={'谁':'shéi','还':'hái','长':'cháng','地':'de','了':'le','的':'de','吗':'ma','过':'guo','好':'hǎo','和':'hé','都':'dōu','给':'gěi','要':'yào','看':'kàn','听':'tīng','说':'shuō','只有':'zhǐyǒu','得':'de','大':'dà','行':'xíng','晚':'wǎn','还是':'háishi','东西':'dōngxi','中午':'zhōngwǔ','地铁':'dìtiě','生气':'shēngqì','一点':'yīdiǎn','快':'kuài','一下':'yīxià','零':'líng','喝':'hē','凉快':'liángkuai','这个':'zhège','那个':'nàge','那里':'nàli','这里':'zhèli','哪里':'nǎli','老公':'lǎogōng','对':'duì','别':'bié','走':'zǒu','跑步':'pǎobù','打':'dǎ','累':'lèi','叉子':'chāzi','脏':'zāng','难':'nán','背':'bèi','两':'liǎng','个':'gè','肚子':'dùzi','几':'jǐ','为':'wèi','多':'duō','少':'shǎo','把':'bǎ','去':'qù','来':'lái','在':'zài','不':'bù','一':'yī','钱':'qián','点':'diǎn','脚':'jiǎo','丑':'chǒu','冷':'lěng','坐':'zuò','用':'yòng','做':'zuò','站':'zhàn','想':'xiǎng','爱':'ài','高':'gāo','新':'xīn','早':'zǎo','胖':'pàng','躲':'duǒ','起来':'qǐlai','打包':'dǎbāo','喝早茶':'hē zǎochá','买单':'mǎidān','左转':'zuǒ zhuǎn','右转':'yòu zhuǎn','没关系':'méi guānxi','没有':'méiyǒu','有没有':'yǒu méiyǒu','晚上':'wǎnshang','早上':'zǎoshang','漂亮':'piàoliang','便宜':'piányi','慢走':'màn zǒu','你好':'nǐ hǎo','不行':'bùxíng','扔掉':'rēngdiào','只':'zhǐ','有时候':'yǒu shíhou','睡觉':'shuìjiào'}
amb=[]
def tone(p):
    out=''
    for s in p.replace('u:','v').split():
        t=to_tone(re.sub('5$','',s.lower()))
        if out and re.match('[aoeāáǎàōóǒòēéěè]',t): out+="'"
        out+=t
    return out
def py(w):
    if w in OV: return OV[w]
    r=list(dict.fromkeys(a.lower() for a,_ in ced.get(w,[])))
    if len(r)==1: return tone(r[0])
    if len(w)>1 and not r: amb.append(f'{w}?')
    elif r: amb.append(f'{w}:{r}')
    return ''.join(lazy_pinyin(w,style=Style.TONE))
cc=opencc.OpenCC('s2tw'); cc2=lambda s: cc.convert(s)
rows=[l.rstrip('\n').split('|') for l in open('deck.txt')]
c=collections.Counter(r[2] for r in rows); print('same cantonese:',[k for k,v in c.items() if v>1]); c=collections.Counter(r[1] for r in rows); print('same mandarin:',[k for k,v in c.items() if v>1])
with open('deck.tsv','w') as f:
    f.write('id\tenglish\tsimplified\ttraditional\tpinyin\tcantonese\tjyutping\n')
    for i,(en,zh,yue,jp) in enumerate(rows,1):
        p=' '.join(py(w) for w in jieba.cut(re.sub('[？！]','',zh),HMM=False))+(zh[-1].replace('？','?').replace('！','!') if zh[-1] in '？！' else '')
        f.write('\t'.join((str(i),en,zh,cc2(zh),p,yue,jp))+'\n')
print('ambiguous',*dict.fromkeys(amb))
