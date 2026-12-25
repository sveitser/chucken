"""build.py <clips> <cut>: add the cards of cards.txt that are new to the deck, sort it from easy to hard, and note in sources.tsv
where the app finds each clip: zip, start, size, first and last frame, steps of volume. Needs ToJyutping, pypinyin, jieba and what pool.py needs.

Cards already in the deck, by their Cantonese, keep their text, so it can run again for new ones."""
import concurrent.futures, json, os, re, sys

import jieba
import opencc
import pyarrow.parquet as pq
import ToJyutping
from pypinyin import Style, lazy_pinyin

import find
import pool

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "../../app/src/main/assets")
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


def names(clips, chosen):
    """The dataset's full names of clips."""
    for path in find.tables(clips):
        for name in pq.ParquetFile(path).read(columns=["audio_filename"])["audio_filename"].to_pylist():
            clip = name.rsplit("/", 1)[1][:-4].lstrip("0")
            if clip in chosen:
                yield name, clip


def main():
    clips, out = sys.argv[1:3]
    deck, sources = f"{ASSETS}/deck.tsv", f"{ASSETS}/sources.tsv"
    head, *rows = [l.rstrip("\n").split("\t") for l in open(deck)]
    ids = {r[5]: r[0] for r in rows}
    n = max(int(r[0][1:]) for r in rows)
    cards = [l.rstrip("\n").split("|") for l in open(f"{HERE}/cards.txt")]
    for clip, cantonese, english, simplified, note in cards:
        if cantonese not in ids:
            n += 1
            ids[cantonese] = f"y{n}"
            rows.append([f"y{n}", english, simplified, s2t.convert(simplified), pinyin(simplified), cantonese, jyutping(cantonese), note])
            print(*rows[-1][:1], cantonese, "|", rows[-1][6], "\n    ", rows[-1][3], "|", rows[-1][4])

    cuts = {r["clip"].lstrip("0"): r for r in json.load(open(f"{out}/report.json"))}
    level = {c[1]: pool.difficulty(c[1], cuts[c[0]]["seconds"]) for c in cards if c[0] in cuts}
    # Easiest first. A card not cut this time keeps its place at the front.
    rows.sort(key=lambda r: level.get(r[5], 0))
    with open(deck, "w") as f:
        f.writelines("\t".join(r) + "\n" for r in [head, *rows])

    known = dict(l.split("\t", 1) for l in open(sources)) if os.path.exists(sources) else {}
    card_of = {c[0]: ids[c[1]] for c in cards if c[0] in cuts}
    # Where a clip is never changes, only how it is cut.
    for clip, card in list(card_of.items()):
        if card in known:
            where = known[card].split("\t")[:3]
            known[card] = "\t".join(map(str, (*where, cuts[clip]["first"], cuts[clip]["last"], cuts[clip]["steps"]))) + "\n"
            del card_of[clip]
    full = dict(names(clips, card_of))

    def source(where):
        name, path, offset, size, method = where
        assert method == 8, name
        cut = cuts[full[name]]
        return card_of[full[name]], "\t".join(map(str, (path, find.data_start(path, offset), size, cut["first"], cut["last"], cut["steps"]))) + "\n"

    with concurrent.futures.ThreadPoolExecutor(4) as e:
        known.update(e.map(source, find.locate(clips, full)))
    with open(sources, "w") as f:
        f.writelines(f"{r[0]}\t{known[r[0]]}" for r in rows)


if __name__ == "__main__":
    main()
