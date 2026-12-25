"""build.py <cut>: turn cards.txt into deck rows and the cut clips into assets. Needs ToJyutping, opencc, pypinyin, jieba and ffmpeg.

Cards already in the deck, by their Cantonese, are left alone, so it can run again for new ones."""
import concurrent.futures, os, re, subprocess, sys

import jieba
import opencc
import ToJyutping
from pypinyin import Style, lazy_pinyin

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "../../app/src/main/assets")
CUT = sys.argv[1]
s2t = opencc.OpenCC("s2t")
HAN = re.compile(r"[\u3400-\u9fff]")

# Readings the dictionary gets wrong in running speech.
SPOKEN = {
    "呢度": "ni1 dou6", "嗰度": "go2 dou6", "喺度": "hai2 dou6", "聽到": "teng1 dou2", "睇到": "tai2 dou2", "見到": "gin3 dou2",
    "搞到": "gaau2 dou3", "食到": "sik6 dou3", "笑到": "siu3 dou3", "貴到": "gwai3 dou3", "攰到": "gui6 dou3", "執到": "zap1 dou2",
    "拎到": "ling1 dou2", "望到": "mong6 dou2", "收到": "sau1 dou2", "咁樣": "gam2 joeng2", "咁得": "gam2 dak1", "撚": "lan2",
    "咁點": "gam2 dim2", "咁你": "gam2 nei5", "咁我哋": "gam2 ngo5 dei6", "咁兩個": "gam2 loeng5 go3", "咁今晚": "gam2 gam1 maan5",
    "咁咪": "gam2 mai5", "就咁煎": "zau6 gam2 zin1", "咁嘅": "gam2 ge3", "咯": "lo1", "哎呀": "aai1 jaa1", "唉": "aai1", "嚟": "lai4",
    "啲位": "di1 wai2", "夠位": "gau3 wai2", "喂我部": "wai2 ngo5 bou6", "喂喂": "wai2 wai2", "俾返": "bei2 faan1", "拎返": "ling1 faan1", "腍": "nam4", "一生人": "jat1 saang1 jan4",
    "班友": "baan1 jau2",
}
# Mandarin words that pypinyin gives in full tones or runs together.
PINYIN = {
    "péngyǒu": "péngyou", "xǐhuān": "xǐhuan", "zhīdào": "zhīdao", "dōngxī": "dōngxi", "shíhòu": "shíhou", "xièxiè": "xièxie",
    "máfán": "máfan", "piàoliàng": "piàoliang", "yīxià": "yíxià", "yīyàng": "yíyàng", "bùshì": "bú shì", "bùyào": "bú yào",
    "xiānshēng": "xiānsheng", "érzǐ": "érzi", "yǐzǐ": "yǐzi", "shīfù": "shīfu", "nàgè": "nàge", "zhègè": "zhège", "yīgè": "yí gè",
    "shìbúshì": "shì bu shì", "kěbùkěyǐ": "kě bu kěyǐ", "zhībùzhīdào": "zhī bu zhīdao", "jiè bú jièqián": "jiè bu jiè qián",
    "yìbǎifēn": "yìbǎi fēn", "yīfèn": "yí fèn", "jǐzhī": "jǐ zhī", "bāzhǐ": "bā zhī", "nà zhǐ": "nà zhī", "jiùxíngle": "jiù xíng le",
    "bùguānwǒshì": "bù guān wǒ shì", "bǎoxiǎngōngsī": "bǎoxiǎn gōngsī", "méishénme": "méi shénme", "shígè": "shí gè", "jiǔgè": "jiǔ gè",
    "sìgè": "sì gè", "liǎnggè": "liǎng gè", "měigè": "měi gè", "yígè": "yí gè", "yígèyuè": "yí gè yuè", "fàngbùxià": "fàng bu xià",
    "fúwùtàidù": "fúwù tàidù", "jiēdiànhuà": "jiē diànhuà", "dǎdiànhuà": "dǎ diànhuà", "dǎlegè": "dǎ le gè", "dàoshíhòu": "dào shíhou",
    "tǎorényàn": "tǎo rén yàn", "jiùxué rén": "jiù xué rén", "búhuì": "bú huì", "shíjǐzhāng": "shíjǐ zhāng", "yītiāndàowǎn": "yì tiān dào wǎn",
    "chīshǐ": "chī shǐ", "jiùyào": "jiù yào", "zhèjiā": "zhè jiā", "búgòu": "bú gòu", "liàngchē": "liàng chē", "sānnián": "sān nián",
    "nǎwèi": "nǎ wèi", "zhècì": "zhè cì", "chībùwán": "chī bu wán", "yīzhěngtiān": "yì zhěng tiān", "gē": "lo", "bā pó": "bāpó", "yěhǎo": "yě hǎo",
    "wǒhuì": "wǒ huì", "zàishìyīxià": "zài shì yíxià", "gànshénme": "gàn shénme", "yíjiā": "Yíjiā", "yìbǎikuài": "yìbǎi kuài",
    "yīwànduōkuài": "yíwàn duō kuài", "zǐ shǔ bāo": "zǐshǔ bāo", "bùhǎoyìsī": "bù hǎoyìsi", "yīdié": "yì dié", "duānshànglái": "duān shànglái",
    "zhèn zhàng": "zhènzhàng", "háiyào": "hái yào", "shēnzhèn": "Shēnzhèn", "bùxiǎng": "bù xiǎng", "děnghuì'er": "děng huìr",
    "fàngjìnqù": "fàng jìnqù", "zhōnghuán": "Zhōnghuán", "jīnzhōng": "Jīnzhōng", "liǎngbǎiduō": "liǎngbǎi duō", "zhèbāng": "zhè bāng",
    "yīngwén": "Yīngwén", "hǎinán": "Hǎinán", "dǎdǎzì": "dǎda zì", "dǎdǎ xìn": "dǎda xìn", "tīngtīng": "tīngting", "jǐwànkuài": "jǐwàn kuài",
    "yīdà hé": "yí dà hé", "dàoxiāng": "Dàoxiāng", "tuì yī tuì": "tuì yi tuì", "dǐngbúzhù": "dǐng bu zhù", "xiānggǎng": "Xiānggǎng",
    "liǎngcì": "liǎng cì", "dìyīcì": "dì yī cì", "dìyīyǎn": "dì yī yǎn", "shífēnzhōng": "shí fēnzhōng", "tīng búdào": "tīng bu dào",
    "yīxiē": "yìxiē", "qùsǐba": "qù sǐ ba", "wa": "wà", "shíjǐkuài": "shíjǐ kuài", "nǐhǎo": "nǐ hǎo", "ruǎn làn": "ruǎnlàn",
    "sìshísuì": "sìshí suì", "sì shíjǐ": "sìshí jǐ", "dòu gàn": "dòugān", "fàngzài": "fàng zài", "cúnzài": "cún zài", "kànkàn": "kànkan",
}


def jyutping(text):
    out = [[c, (r or "?").split()[0]] for c, r in ToJyutping.get_jyutping_list(text) if HAN.fullmatch(c)]
    chars = "".join(c for c, _ in out)
    for word, reading in SPOKEN.items():
        for m in re.finditer(word, chars):
            for i, r in enumerate(reading.split()):
                out[m.start() + i][1] = r
    return " ".join(r for _, r in out)


def pinyin(text):
    out = ""
    for w in jieba.cut(text, HMM=False):
        if re.fullmatch(r"[，。！？、：]+", w):
            out = out.rstrip() + {"，": ", ", "、": ", ", "：": ": ", "。": ". ", "！": "! ", "？": "? "}[w[0]]
            continue
        parts = lazy_pinyin(w, style=Style.TONE)
        word = "".join(("'" if i and p[0] in "aāáǎàeēéěèoōóǒò" else "") + p for i, p in enumerate(parts))
        out += word + " "
    falling = "[àèìòùǜ]"
    out = re.sub(rf"\bbù(?= ?[^ āáǎēéěīíǐōóǒūúǔǖǘǚ]*{falling})", "bú", out)
    for a, b in PINYIN.items():
        out = re.sub(rf"(?<!\w){a}(?!\w)", b, out)
    return out.strip()


def encode(job):
    clip, card = job
    chain = "highpass=f=70,loudnorm=I=-17:TP=-1.5,aresample=48000,afade=t=in:d=0.01"
    subprocess.run(["ffmpeg", "-nostdin", "-y", "-v", "error", "-i", f"{CUT}/{clip.zfill(12)}.wav", "-af", chain, "-ac", "1", "-c:a", "libopus", "-b:a", "48k",
                    "-map_metadata", "-1", f"{ASSETS}/voice/people/{card}.ogg"], check=True, timeout=30)


def main():
    deck = f"{ASSETS}/deck.tsv"
    rows = [l.rstrip("\n").split("\t") for l in open(deck)]
    known = {r[5] for r in rows}
    n = max([int(r[0][1:]) for r in rows if re.fullmatch(r"y\d+", r[0])], default=0)
    new, jobs = [], []
    for clip, cantonese, english, simplified, note in (l.rstrip("\n").split("|") for l in open(f"{HERE}/cards.txt")):
        if cantonese in known:
            continue
        n += 1
        new.append([f"y{n}", english, simplified, s2t.convert(simplified), pinyin(simplified), cantonese, jyutping(cantonese), "sentence", note])
        jobs.append((clip, f"y{n}"))
    with concurrent.futures.ThreadPoolExecutor(4) as e:
        list(e.map(encode, jobs))
    with open(deck, "a") as f:
        f.writelines("\t".join(r) + "\n" for r in new)
    for r in new:
        print(r[0], r[5], "|", r[6], "\n    ", r[3], "|", r[4])


main()
