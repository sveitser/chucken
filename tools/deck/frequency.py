# frequency.py <hkcancor.json from freq.py>: how often everyday Hong Kong speech uses each word, for the stats page.
import collections,json,os,sys
SAME=str.maketrans({'噉':'咁','啊':'呀','吖':'呀','架':'㗎','喀':'㗎','畀':'俾'}) # as Stats.kt folds them
c=collections.Counter()
for w,(n,_) in json.load(open(sys.argv[1])).items(): c[w.translate(SAME)]+=n
O=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../app/src/main/assets/frequency.tsv')
with open(O,'w') as f:
    f.write(f'total\t{sum(c.values())}\n'); f.writelines(f'{w}\t{n}\n' for w,n in c.most_common() if n>1)
