# frequency.py: how often everyday Hong Kong speech (HKCanCor) uses each word, for the stats page. Needs pycantonese.
import collections,os,pycantonese
SAME=str.maketrans({'噉':'咁','啊':'呀','吖':'呀','架':'㗎','喀':'㗎','畀':'俾'}) # as Stats.kt folds them
c=collections.Counter(t.word.translate(SAME) for t in pycantonese.hkcancor().tokens() if any('\u3400'<=x<='\u9fff' or ord(x)>0xffff for x in t.word))
O=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../app/src/main/assets/frequency.tsv')
with open(O,'w') as f:
    f.write(f'total\t{sum(c.values())}\n'); f.writelines(f'{w}\t{n}\n' for w,n in c.most_common() if n>1)
