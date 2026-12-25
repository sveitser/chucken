"""Jyutping, pinyin and traditional characters for new cards. Proofread what comes out."""
import re

import jieba
import opencc
import ToJyutping
from pypinyin import Style, lazy_pinyin

HAN = re.compile(r"[\u3400-\u9fff]")

# ---- Cantonese ----

# Readings the dictionary gets wrong in running speech.
SPOKEN = {
    "聽到": "teng1 dou2", "睇到": "tai2 dou2", "見到": "gin3 dou2", "搵到": "wan2 dou2", "買到": "maai5 dou2", "唔到": "m4 dou2",
    "搞到": "gaau2 dou3", "食到": "sik6 dou3", "笑到": "siu3 dou3", "貴到": "gwai3 dou3", "攰到": "gui6 dou3", "執到": "zap1 dou2",
    "拎到": "ling1 dou2", "望到": "mong6 dou2", "收到": "sau1 dou2", "做到": "zou6 dou2", "撚": "lan2", "咯": "lo1", "哎呀": "aai1 jaa1",
    "唉": "aai1", "嚟": "lai4", "啲位": "di1 wai2", "夠位": "gau3 wai2", "腍": "nam4",
    "一生人": "jat1 saang1 jan4", "班友": "baan1 jau2", "返": "faan1", "坐": "co5", "呃": "aak1", "靜靜地": "zing6 zing2 dei2",
    "個樣": "go3 joeng2", "呀嘛": "aa1 maa3", "最正": "zeoi3 zeng3", "好正": "hou2 zeng3", "幾正": "gei2 zeng3", "咁正": "gam3 zeng3",
    "正呀": "zeng3 aa3", "上一上": "soeng5 jat1 soeng5", "上嚟": "soeng5 lai4", "上去": "soeng5 heoi3", "落嚟": "lok6 lai4", "喇喎": "laa3 wo3",
    "傻佬": "so4 lou2", "老味": "lou5 mei2", "老母": "lou5 mou2", "嗰陣": "go2 zan6", "嗰陣時": "go2 zan6 si4", "而家": "ji4 gaa1",
}
# 咁 is gam3 before what it measures and gam2 otherwise.
MEASURED = re.compile("咁(多|少|大|細|好|耐|快|慢|貴|平|遠|近|高|矮|長|短|早|遲|夜|晏|難|易|重|輕|靚|正|叻|勁|衰|差|蠢|傻|懶|忙|攰|凍|熱|冷|辣|甜|鹹|香|臭|滑|淺|深|新|舊|年輕|有|冇|鍾意|開心|唔|容易|"
                      "辛苦|麻煩|奇怪|誇張|威|惡|嬲|乖|嘈|靜|窮|肥|瘦|尷尬|似|緊張|簡單|複雜|得意|勤力|特別|神奇|搞笑|心急|快樂|危險|乞|鬼|撚|仆|精神|紅|認真|好彩|傷心|恐怖|低|濕|乾|"
                      "痛|悶|癲|惡劣|嚴重|順利|方便|舒服|大方|大把|想|憎|怕|驚|癡|黐|化|笨|弱|強|硬|軟|密|厚|薄|闊|窄|細心|小氣|幸福|慘|啱|複|趕|急|煩|高興|灰|激|專業|專心|受歡迎|出名|成功|準|準時|狼|狠|毒)")


def jyutping(text):
    text = [[c, (r or "?").split()[0]] for c, r in ToJyutping.get_jyutping_list(text)]
    chars = "".join(c[-1] for c, _ in text)
    for word, reading in SPOKEN.items():
        for m in re.finditer(word, chars):
            for i, r in enumerate(reading.split()):
                text[m.start() + i][1] = r
    for m in re.finditer("咁", chars):
        text[m.start()][1] = "gam3" if MEASURED.match(chars, m.start()) else "gam2"
    # This, unless it ends a phrase.
    for m in re.finditer("呢", chars):
        text[m.start()][1] = "ni1" if HAN.match(chars, m.end()) else "ne1"
    return " ".join(r for c, r in text if HAN.fullmatch(c))


# ---- Mandarin ----

LIGHT = """爸爸 妈妈 哥哥 姐姐 弟弟 妹妹 爷爷 奶奶 叔叔 朋友 喜欢 知道 东西 时候 谢谢 麻烦 漂亮 先生 儿子 椅子 师傅 告诉 明白 意思 事情 地方 舒服 便宜 觉得 认识 休息 衣服 头发 眼睛 耳朵 嘴巴
鼻子 肚子 孩子 房子 车子 桌子 杯子 盘子 筷子 勺子 鞋子 裤子 帽子 袜子 裙子 日子 样子 位子 胖子 傻子 骗子 疯子 影子 被子 瓶子 盒子 袋子 箱子 句子 本子 笼子 刀子 叶子 兔子 猴子 狮子 鸽子 饺子 包子 粽子 橘子
柿子 栗子 名字 学生 医生 大夫 姑娘 老婆 太太 太阳 月亮 晚上 早上 上面 下面 里面 外面 前面 后面 旁边 里头 外头 木头 石头 骨头 罐头 馒头 舌头 枕头 拳头 点心 生意 工夫 关系 故事 消息 商量 打听 打扮 收拾
窗户 客气 厉害 聪明 糊涂 热闹 干净 新鲜 暖和 凉快 结实 老实 奇怪_ 年纪 力气 脾气 运气 福气 味道 价钱_ 行李 钥匙 豆腐 葡萄 玻璃 蘑菇 萝卜 黄瓜 西瓜 冬瓜 南瓜 蛤蜊 螃蟹_ 苍蝇 蚊子 虫子 队伍 部分 
怎么 什么 这么 那么 多么 我们 你们 他们 她们 它们 咱们 人家 家伙 亲戚 丈夫 媳妇 婆婆 公公 舅舅 姑姑 阿姨_ 宝宝 宝贝_ 娃娃 猩猩 星星 吓唬 折腾 琢磨 唠叨 啰嗦 招呼 应付 对付 耽误 答应 记得 懂得 舍得 值得 
晓得 免得 省得 显得 算了 为了 除了 好了 完了 得了 罢了 看看 听听 想想 说说 试试 走走 坐坐 聊聊 谈谈 问问 尝尝 等等_ 似的 来着 站着 坐着 看着 等着 拿着 跟着 接着 带着 活着 忙着 躺着 盯着 真的 有的 过来 过去 
起来 出来 出去 进来 进去 回来 回去 下来_ 下去_ 上来_ 上去_""".split()
LIGHT = {w for w in LIGHT if not w.endswith("_")}
# Written as one word although they have 一 or 不 in them.
ONE_WORD = set("一起 一定 一样 一直 一般 一些 一点 一下 一共 一切 一边 一旦 一向 万一 统一 唯一 不过 不错 不同 不然 不如 不管 不但 不仅 不断 不久 不停 不幸 不满 差不多 对不起 不得了 不得不 了不起 只不过".split())
WHOLE = set("为什么 怎么样 图书馆 没关系 星期一 星期二 星期三 星期四 星期五 星期六 星期天 星期日 巧克力 冰淇淋 小朋友 老人家 机器人 出租车 公交车 自行车 摩托车 方便面 白富美 白费力气 护照 身份证 信用卡 银行卡 三明治 茶餐厅".split())
READ = {
    "合得来": "hédelái", "听得到": "tīng de dào", "看得到": "kàn de dào", "大姑娘": "dà gūniang", "小火": "xiǎohuǒ", "大火": "dàhuǒ", "自信心": "zìxìnxīn", "手信": "shǒuxìn", "豉油": "chǐyóu", "个半": "gè bàn", "没试过": "méi shì guò", "顿饭": "dùn fàn",
    "他妈的": "tāmāde", "都": "dōu", "三长两短": "sāncháng-liǎngduǎn", "个月": "gè yuè", "豆干": "dòugān", "八卦": "bāguà", "电话簿": "diànhuàbù", "这次": "zhè cì", "那次": "nà cì", "每个": "měi gè", "这种": "zhè zhǒng", "那种": "nà zhǒng", "一辈子": "yíbèizi", "会儿": "huìr", "那": "nà", "学人": "xué rén",
    "长得": "zhǎng de", "似乎": "sìhū", "多少": "duōshao", "便宜": "piányi", "一会儿": "yíhuìr", "哪儿": "nǎr", "这儿": "zhèr", "那儿": "nàr", "长着": "cháng zhe", "干吗": "gànmá",
    "干嘛": "gànmá", "哇": "wà", "咯": "lo", "哦": "o", "喔": "o", "呗": "bei", "嘛": "ma", "嗯": "ǹg", "旺角": "Wàngjiǎo", "香港": "Xiānggǎng", "英国": "Yīngguó", "中国": "Zhōngguó", "日本": "Rìběn", "台湾": "Táiwān",
    "深圳": "Shēnzhèn", "中环": "Zhōnghuán", "金钟": "Jīnzhōng", "铜锣湾": "Tóngluówān", "尖沙咀": "Jiānshāzuǐ", "九龙": "Jiǔlóng", "新界": "Xīnjiè", "澳门": "Àomén", "北京": "Běijīng", "上海": "Shànghǎi", "广东话": "Guǎngdōnghuà",
    "粤语": "Yuèyǔ", "普通话": "pǔtōnghuà", "英文": "Yīngwén", "中文": "Zhōngwén", "英语": "Yīngyǔ", "日文": "Rìwén", "韩国": "Hánguó", "美国": "Měiguó", "泰国": "Tàiguó", "加拿大": "Jiānádà", "澳洲": "Àozhōu", "海南": "Hǎinán",
    "大陆": "dàlù", "圣诞": "Shèngdàn", "圣诞节": "Shèngdànjié", "不好意思": "bù hǎoyìsi", "强积金": "qiángjījīn", "大不了": "dàbuliǎo", "受不了": "shòu bu liǎo", "死了": "sǐ le", "还给": "huán gěi", "还钱": "huán qián",
    "倒霉": "dǎoméi", "睡着": "shuìzháo", "着急": "zháojí", "着凉": "zháoliáng", "着火": "zháohuǒ", "空儿": "kòngr", "一点儿": "yìdiǎnr", "有点儿": "yǒudiǎnr", "事儿": "shìr", "玩儿": "wánr",
}
for w in [*READ, *LIGHT, *ONE_WORD, *WHOLE]:
    jieba.add_word(w, 100000)
FALLING = re.compile("[àèìòùǜ]")
VOWEL = "aāáǎàeēéěèoōóǒò"
PLAIN = str.maketrans("āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ", "aaaaeeeeiiiioooouuuuüüüü")
NUMBER = "零一二两三四五六七八九十百千万亿几"


def tokens(text):
    """Short words, so that no more than two or three syllables run together."""
    for w in jieba.cut(text, HMM=False):
        if w in READ or w in WHOLE or w in ONE_WORD or not HAN.match(w):
            yield w
        elif re.fullmatch(f"[{NUMBER}]+", w):
            yield w
        elif re.search("[一不]", w) or (w[0] in NUMBER and w not in LIGHT and w not in {"百货", "千万", "万圣节", "几乎", "二手"}):
            yield from (p for p in re.split(f"([不]|[{NUMBER}]+)", w) if p)
        elif len(w) == 2 and w not in LIGHT and (w[0] in "我你他她它很辆" or w[0] in "也就" and w not in {"也许", "就是", "就算", "就业", "就近"}):
            yield from w
        elif len(w) > 2:
            # The longest known words from the left, or the last two if one would be left alone.
            i = 0
            while i < len(w):
                n = next((n for n in (3, 2) if w[i : i + n] != w and len(w) - i >= n and jieba.get_FREQ(w[i : i + n])), 1)
                yield w[i : i + n]
                i += n
        else:
            yield w


def syllables(word, after, before):
    """Pinyin of word, one item a character, knowing the characters around it."""
    if word in READ:
        return READ[word]
    full = lazy_pinyin(before + word + after, style=Style.TONE)
    out = lazy_pinyin(word, style=Style.TONE)
    if len(word) == 1 and len(full) == len(before + word + after):
        out = [full[len(before)]]
    if word in LIGHT:
        out[-1] = out[-1].translate(PLAIN)
    elif len(word) == 2 and word[0] == word[1]:
        if word not in {"天天", "慢慢", "好好", "刚刚", "常常", "人人", "偏偏", "明明", "渐渐", "仅仅", "往往", "个个", "样样", "次次", "日日", "晚晚", "大大", "多多", "少少", "平平", "安安"}:
            out[1] = out[1].translate(PLAIN)
    following = [*out[1:], lazy_pinyin(after, style=Style.TONE)[0] if after and HAN.match(after) else ""]
    for i, c in enumerate(word):
        nearby = (before + word + after)[len(before) + i - 1 : len(before) + i + 2] if before or i else ""
        falls = bool(FALLING.search(following[i])) or (word + after)[i + 1 : i + 2] == "个"
        if c in "一不" and len(nearby) == 3 and nearby[0] == nearby[2]:
            out[i] = "yi" if c == "一" else "bu"
        elif c == "不" and len(nearby) == 3 and nearby[2] in "到了完住起下出见动懂清着惯够" and nearby[0] in "听看想吃找买受睡做说分见放等坐顶忍记认打收赶搞挤拿走站停睁装住喝":
            out[i] = "bu"
        elif c == "不":
            out[i] = "bú" if falls else "bù"
        elif c == "一" and (before + word)[len(before) + i - 1 : len(before) + i] not in tuple("第十百零期初") and following[i] and not re.match("[零一二三四五六七八九月]", (word + after)[i + 1 :]):
            out[i] = "yí" if falls else "yì"
        elif c == "一":
            out[i] = "yī"
        elif c == "得" and word == "得" and before:
            out[i] = "de"
        elif c in "着了的地吧吗呢啊啦嘛呀" and word == c:
            out[i] = {"着": "zhe", "了": "le", "的": "de", "地": "de" if before and after else "dì", "吧": "ba", "吗": "ma", "呢": "ne", "啊": "a", "啦": "la", "嘛": "ma", "呀": "ya"}[c]
        elif c == "个" and word == "个":
            out[i] = "gè"
        elif c == "只" and word == "只" and before and before in NUMBER + "这那每":
            out[i] = "zhī"
    return "".join(("'" if i and p[0] in VOWEL else "") + p for i, p in enumerate(out))


def pinyin(text):
    out, words, at = "", list(tokens(text)), 0
    for w in words:
        if re.fullmatch(r"[，。！？、：…]+", w):
            out = out.rstrip() + {"，": ", ", "、": ", ", "：": ": ", "。": ". ", "！": "! ", "？": "? ", "…": "… "}[w[0]]
        elif HAN.match(w):
            out += syllables(w, text[at + len(w) : at + len(w) + 1], text[max(0, at - 1) : at]) + " "
        else:
            out += w.strip() + (" " if w.strip() else "")
        at += len(w)
    return out.strip()


to_traditional = opencc.OpenCC("s2tw")


def traditional(text):
    return to_traditional.convert(text)
