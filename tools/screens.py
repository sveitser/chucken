# screens.py <out.png> <name>...: put screenshots from app/build/screens side by side, four to a row.
import os,sys
from PIL import Image
D=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../app/build/screens')
im=[Image.open(f'{D}/{n}.png').convert('RGB') for n in sys.argv[2:]]; im=[i.resize((420,i.height*420//i.width)) for i in im]
h=max(i.height for i in im)+10; o=Image.new('RGB',(430*min(4,len(im)),h*((len(im)+3)//4)),'gray')
for k,i in enumerate(im): o.paste(i,(k%4*430,k//4*h))
o.save(sys.argv[1])
