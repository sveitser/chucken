package dev.canto

/** Which tones a syllable has in what people say, so that nobody has to choose from others. tools/street/heard.py counts them. */
internal object Heard {
    private const val ALL = """
aa12356 aai13 aak1 aam1 aan3 aap23 aat3 aau23 ai12 ak1 am3 au12 baa12346 baai1236 baak236 baan126 baat3 baau123 bai36 bak1 bam1 ban1236 bang1 bat16
be1 bei1236 beng236 bik1 bin1236 bing1236 bit16 biu12 bo13 bok36 bong126 bou1236 bui136 buk16 bun1236 but6 caa14 caai124 caak136 caam1234 caan124
caang123 caap3 caat23 caau124 cai134 cak1 cam14 can1234 cang4 cap1 cat1 cau1234 ce1234 cek3 ceng12 ceoi1234 ceon124 ceot1 ci12345 cik1 cim14 cin124
cing1234 cit3 ciu134 co1235 coek3 coeng1234 coi234 cong1234 cou12345 cuk1 cung1245 cyu2345 cyun1234 cyut3 daa2 daai236 daam126 daan1236 daap36 daat6
dai12346 dak16 dan6 dang1236 dat6 dau1236 de1 dei26 dek6 deng126 deoi1236 deon126 di14 dik16 dim236 din1236 ding1236 dip26 dit136 diu1236 do126 doe1
doi26 dok6 dong1236 dou1236 duk16 dung1236 dyun1236 dyut6 e6 ei6 faa123 faai3 faan12346 faat3 fai13 fan123456 fat16 fau246 fe1 fei124 fo123 fong1234
fu123456 fui13 fuk16 fun12 fung12346 fut3 gaa123 gaai123 gaak3 gaam123 gaan123 gaang1 gaap23 gaau123 gai123 gam1236 gan126 gang123 gap1 gat1 gau1236
ge23 gei1236 geng123 geoi1236 gep6 gik16 gim123 gin1236 ging1236 gip13 git36 giu123 go1234 goe3 goek3 goeng1 goi123 gok13 gon123 gong123 got3 gou123
gu1234 gui6 guk126 gun123 gung12346 gwaa123 gwaai123 gwaan13 gwaat3 gwai1236 gwan1236 gwang1 gwat16 gwo23 gwok3 gwong12 gyun1236 haa12456 haai2456
haak13 haam2346 haan146 haang14 haap36 haau1236 hai26 hak1 ham12346 han246 hang1246 hap126 hat16 hau2456 hei123 hek3 heng16 heoi123 him123 hin123
hing13 hip3 hit3 hiu123 ho1246 hoeng123 hoi126 hok36 hon123456 hong1246 hot3 hou2346 huk16 hung1234 hyun123 hyut3 jaa1356 jaak3 jam1246 jan123456 jap6
jat126 jau123456 je2456 jeng4 jeoi6 jeon6 ji123456 jik16 jim123456 jin12346 jing12346 jip6 jit6 jiu123456 jo1 joek36 joeng12456 juk126 jung12456
jyu12456 jyun123456 jyut36 kaa13 kaak1 kaat1 kaau3 kai123 kam124 kan45 kap16 kat1 kau134 ke24 kei1245 kek6 keoi15 kim4 king14 kit3 kiu24 koek3 koeng45
koi3 kok3 kong3 ku1 kui2 kuk1 kung4 kut3 kwaa13 kwaang13 kwai145 kwan1234 kwok3 kwong34 kyun4 kyut3 laa1234 laai126 laak36 laam2456 laan1456 laang15
laap6 laat6 lai456 lak6 lam24 lan2 lap1 lat1 lau12456 le12 lei12456 lek1 leng345 leoi456 leon246 leot26 li1 lik16 lim1245 lin246 ling1456 lip6 lit6
liu2456 lo1234 loek26 loeng2456 loi4 lok136 long2456 lou12456 lu4 luk16 lung12456 lyun1246 lyut36 m4 maa123456 maai456 maan2456 maang456 maau146
mai456 mak6 man12456 mang4 mat126 mau456 me1 mei12456 meng26 mi4 mik6 min2456 ming456 mit6 miu2456 mo124 mok126 mong1456 mou12456 mui12456 muk6
mun2456 mung1246 mut36 naa45 naai245 naam45 naan46 naap6 naat36 naau46 nai4 nam2456 nan2 nang4 nap1 nau12 ne1 nei1456 neoi1245 ng456 ngaa45 ngaai46
ngaak126 ngaam14 ngaan45 ngaang26 ngaau45 ngai456 ngan246 ngau145 ngo2456 ngoi46 ngok36 ngon6 ngong4 ngou46 ni1 nik1 nim126 nin24 ning246 nip6 niu56
no46 noeng24 noi26 nok6 nong4 nou456 nung4 nyun56 o124 oi123 ok3 on13 ou3 paa1234 paai1234 paak13 paan13 paang145 paau1234 pai1 pan34 pang4 pat1 pe1
pei1234 pek3 peng4 pik1 pin1234 ping34 pit3 piu13 po234 pok13 pong4 pou12345 pui345 puk1 pun1234 pung234 put3 saa123 saai134 saam1 saan123 saang12
saap3 saat3 saau23 sai1236 sak1 sam1236 san1246 sang1 sap16 sat16 sau12346 se123456 sei123 sek36 seng124 seoi123456 seon12346 seot16 si123456 sik16
sim24 sin1236 sing12346 sip3 sit36 siu1236 so124 soek3 soeng123456 soi1 sok3 song123 sou123 suk16 sung134 syu12346 syun1234 syut3 taa1 taai23
taam12345 taan1234 taap3 taat1 tai1234 tan1 tang4 tau1234 tek3 teng15 teoi1234 teon5 tik1 tim124 tin14 ting12345 tip13 tit3 tiu1234 to145 toi124 tok3
tong1234 tou2345 tung1234 tyun45 tyut3 uk1 waa1246 waai146 waak6 waan12456 waang4 waat236 wai123456 wan12456 wang4 wat16 wik6 wing456 wo13456 wok6
wong12456 wu1246 wui2456 wun246 wut6 zaa13 zaai136 zaak236 zaam236 zaan236 zaang1 zaap36 zaat3 zaau236 zai12346 zak1 zam123 zan136 zang16 zap1 zat16
zau1236 ze123456 zek13 zeng236 zeoi1236 zeon1236 zi1236 zik16 zim1236 zin1236 zing1236 zip3 zit36 ziu1236 zo236 zoe14 zoek236 zoeng1236 zoi1236 zok36
zong1236 zou126 zuk16 zung1236 zyu1236 zyun1236 zyut36
"""

    private val tones = ALL.split(' ', '\n').filter { it.isNotEmpty() }.associate { it.trimEnd(Char::isDigit) to it.filter(Char::isDigit).map(Char::digitToInt).toSet() }

    /** Of a syllable without its tone. */
    fun tones(base: String): Set<Int> = tones[base].orEmpty()
}
