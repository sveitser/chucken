import re,ToJyutping,pypinyin
from pypinyin import pinyin,Style
from pypinyin.contrib.tone_convert import to_tone
han=lambda c:'\u3400'<=c<='\u9fff' or ord(c)>0xffff or c=='零'
import opencc; cc=opencc.OpenCC('s2tw')
seen={};print('--- jyutping differences (mine / tool)')
rows=[l.rstrip('\n').split('|') for l in open('deck.txt')]
for i,(en,zh,yue,jp) in enumerate(rows,1):
    n=sum(map(han,yue)); syl=jp.split()
    if n!=len(syl): print('COUNT',en,yue,jp)
    t=[r for c,r in ToJyutping.get_jyutping_list(yue) if han(c)]
    t=[x for r in t for x in (r or '?').split()]
    d=[f'{a}/{b}' for a,b in zip(syl,t) if a!=b]
    if d: print(' ',i,en,yue,*d)
    if en in seen: print('DUP',en)
    seen[en]=1
print(len(rows)); print('--- pinyin')
print(' | '.join(zh+' '+' '.join(x[0] for x in pinyin(re.sub('[？！]','',zh),style=Style.TONE)) for _,zh,_,_ in rows if len(zh)>1))
print('--- trad'); print(' '.join(cc.convert(zh) for _,zh,_,_ in rows if cc.convert(zh)!=zh))
