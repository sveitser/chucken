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
    # What something is, not a compound the dictionary knows.
    "會話": "wui5 waa6", "係咁嘅": "hai6 gam2 ge3", "幾大": "gei2 daai6", "日本人": "jat6 bun2 jan4", "牛肉": "ngau4 juk6", "喇嘛": "laa1 maa3", "啫": "ze1",
    "影相": "jing2 soeng2", "影個相": "jing2 go3 soeng2", "靚相": "leng3 soeng2", "睇相": "tai2 soeng2", "考試": "haau2 si3", "咪係": "mai6 hai6", "咪拉": "mai6 laai1",
    "有個牌": "jau5 go3 paai2", "調轉": "diu6 zyun3", "呢排": "ni1 paai4", "嗰排": "go2 paai4", "上邊": "soeng6 bin6", "過路處": "gwo3 lou6 cyu3",
    "背晒": "bui6 saai3", "背歌": "bui6 go1", "背日文": "bui6 jat6 man2", "使魔": "si3 mo1", "着西裝": "zoek3 sai1 zong1", "約咗女": "joek3 zo2 neoi2",
    "講一聲": "gong2 jat1 seng1", "種聲": "zung2 seng1", "聽到聲": "teng1 dou2 seng1", "嘅聲": "ge3 seng1", "啲聲": "di1 seng1", "大狀": "daai6 zong2",
    "收樓": "sau1 lau2", "此刻": "ci2 hak1", "一刻": "jat1 hak1", "散啲": "saan2 di1", "放個假": "fong3 go3 gaa3", "蝕": "sit6", "彈嗰": "taan4 go2", "百零": "baak3 leng4",
    "過夜": "gwo3 je6", "哦": "o4", "嘅腸": "ge3 coeng2", "咩腸": "me1 coeng2", "仆街": "puk1 gaai1", "條隊": "tiu4 deoi2", "排咁耐隊": "paai4 gam3 noi6 deoi2",
    "輕輕": "heng1 heng1", "攣": "lyun1", "個盤": "go3 pun2", "咁近": "gam3 kan5", "上車": "soeng5 ce1", "上錯車": "soeng5 co3 ce1", "上碟": "soeng5 dip2", "上船": "soeng5 syun4",
    "上一層": "soeng5 jat1 cang4", "上呢個": "soeng5 ni1 go3", "上咗": "soeng5 zo2", "片": "pin2", "位": "wai2", "位置": "wai6 zi3", "估到": "gu2 dou2", "黑到": "hak1 dou2",
    "觸到": "zuk1 dou2", "完成到": "jyun4 sing4 dou2", "得到": "dak1 dou2", "撞到": "zong6 dou2", "打擾到": "daa2 jiu2 dou2", "認到": "jing6 dou2", "食到嘅": "sik6 dou2 ge3",
    "接受到": "zip3 sau6 dou2", "抽到": "cau1 dou2", "影響到": "jing2 hoeng2 dou2", "開通到": "hoi1 tung1 dou2", "遇到": "jyu6 dou2", "晚會": "maan5 wui5", "人會": "jan4 wui5",
    "女女": "neoi4 neoi2", "轉身": "zyun2 san1", "上我": "soeng5 ngo5", "先上": "sin1 soeng5", "車上": "ce1 soeng5",
}
# A whole one, after a verb or before what it measures.
SPOKEN |= {f"成{w}": f"seng4 {r}" for w, r in {"車": "ce1", "手": "sau2", "首": "sau2", "三": "saam1", "幾": "gei2", "個": "go3", "日": "jat6", "晚": "maan5", "年": "nin4", "塊": "faai3", "間": "gaan1"}.items()}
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
    # A bit, after a verb.
    for m in re.finditer("(?<![以之地天樓留鄉])(?<=[\u3400-\u9fff])下(?![面次個一邊底落載晝半層])|下(?=下)", chars):
        text[m.start()][1] = "haa5"
    # A room or a shop, unless it is time.
    for m in re.finditer("間", chars):
        text[m.start()][1] = "gaan3" if chars[m.start() - 1 : m.start()] in ("時", "期", "中") and m.start() else "gaan1"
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
    "没得选": "méi dé xuǎn", "最长": "zuì cháng", "蒲台岛": "Pútáidǎo", "重重": "chóngchóng", "提前": "tíqián", "提早": "tízǎo", "天黑前": "tiānhēi qián", "教": "jiāo", "切": "qiē", "切成": "qiēchéng", "切开": "qiēkāi", "一切": "yíqiè", "炒散": "chǎo sǎn", "调中火": "tiáo zhōnghuǒ", "冰沙": "bīngshā", "有只小猫": "yǒu zhī xiǎomāo", "有时候": "yǒu shíhou", "这时候": "zhè shíhou", "小时候": "xiǎoshíhou", "女孩子": "nǚháizi", "所有": "suǒyǒu", "讲清楚": "jiǎng qīngchu", "清楚": "qīngchu", "想清楚": "xiǎng qīngchu", "上错车": "shàngcuò chē", "一点点": "yìdiǎndiǎn", "第六": "dì liù", "三分之一": "sān fēn zhī yī", "太多路": "tài duō lù", "怪不得": "guàibude", "认不认得出": "rèn bu rèn de chū", "红磡": "Hóngkàn", "南头古城": "Nántóu Gǔchéng", "梅西": "Méixī", "达尔文": "Dá'ěrwén", "温哥华": "Wēngēhuá", "德国": "Déguó", "法国": "Fǎguó", "法文": "Fǎwén", "意大利": "Yìdàlì", "珠海": "Zhūhǎi", "大埔": "Dàbù", "死亡谷": "Sǐwánggǔ", "洛杉矶": "Luòshānjī", "阿迪达斯": "Ādídásī", "匡威": "Kuāngwēi", "多伦多": "Duōlúnduō", "九龙塘": "Jiǔlóngtáng", "威灵顿": "Wēilíngdùn", "蒙古包": "ménggǔbāo", "香港人": "Xiānggǎngrén", "冰冰": "Bīngbīng", "买一包乖乖": "mǎi yì bāo Guāiguāi", "人行横道": "rénxíng héngdào", "一楼": "yī lóu", "一号": "yī hào", "一一": "yīyī", "一次性": "yícìxìng", "一般来说": "yìbān lái shuō", "一百度": "yìbǎi dù", "半个": "bàn gè", "好多次": "hǎoduō cì", "好多倍": "hǎoduō bèi", "坐地铁": "zuò dìtiě", "一段路": "yí duàn lù", "反过来": "fǎn guòlai", "隔水蒸": "géshuǐ zhēng", "五香粉": "wǔxiāngfěn", "鸡尾酒": "jīwěijiǔ", "橄榄油": "gǎnlǎnyóu", "结婚证书": "jiéhūn zhèngshū", "脸书": "Liǎnshū", "准备好": "zhǔnbèi hǎo", "生粉水": "shēngfěn shuǐ", "微波炉": "wēibōlú", "甜菜根": "tiáncàigēn", "充电器": "chōngdiànqì", "保鲜膜": "bǎoxiānmó", "后备箱": "hòubèixiāng", "生产力": "shēngchǎnlì", "专注力": "zhuānzhùlì", "注意力": "zhùyìlì", "演唱会": "yǎnchànghuì", "无线网": "wúxiànwǎng", "无限量": "wúxiànliàng", "幼儿园": "yòu'éryuán", "情人节": "Qíngrénjié", "服务员": "fúwùyuán", "中餐厅": "zhōngcāntīng", "实用性": "shíyòngxìng", "大律师": "dàlǜshī", "大部分": "dàbùfen", "三脚架": "sānjiǎojià", "送货车": "sònghuòchē", "受害者": "shòuhàizhě", "皮包骨": "píbāogǔ", "卤肉饭": "lǔròufàn", "番茄酱": "fānqiéjiàng", "八爪鱼": "bāzhǎoyú", "找换店": "zhǎohuàndiàn", "左手边": "zuǒshǒubiān", "修道院": "xiūdàoyuàn", "指示牌": "zhǐshìpái", "围板": "wéibǎn", "老字号": "lǎozìhào", "快餐店": "kuàicāndiàn", "淋浴间": "línyùjiān", "手动挡": "shǒudòngdǎng", "大打出手": "dàdǎ-chūshǒu", "神清气爽": "shénqīng-qìshuǎng", "三番四次": "sānfān-sìcì", "头头是道": "tóutóu-shìdào", "坑坑洼洼": "kēngkeng-wāwā", "不知不觉": "bùzhī-bùjué", "逢年过节": "féngnián-guòjié", "打道回府": "dǎdào huífǔ", "零食": "língshí", "厕纸": "cèzhǐ", "弹牙": "tányá", "一弹": "yì tán", "闹翻天": "nàofāntiān", "哈喽": "hālóu", "没用到": "méi yòngdào", "说好期待": "shuō hǎo qīdài", "喝口水": "hē kǒu shuǐ", "拿出来说": "ná chūlai shuō", "背下来": "bèi xiàlai", "没人理": "méi rén lǐ", "试点": "shì diǎn", "电锯锯木头": "diànjù jù mùtou", "买条鱼": "mǎi tiáo yú", "车底下": "chē dǐxia", "短时间": "duǎn shíjiān", "先查": "xiān chá", "都还": "dōu hái", "都行": "dōu xíng", "好有意思": "hǎo yǒu yìsi", "会付": "huì fù", "吹吹水": "chuīchui shuǐ", "不够": "bú gòu", "找不回来": "zhǎo bu huílái", "练不成": "liàn bu chéng", "搞不定": "gǎo bu dìng", "也得": "yě děi", "就当": "jiù dàng", "倒下去": "dào xiàqu", "混蛋": "húndàn", "放个假": "fàng gè jià", "一节一节": "yì jié yì jié", "一段一段": "yí duàn yí duàn", "T恤": "T-xù", "这帮": "zhè bāng", "这部": "zhè bù", "这件": "zhè jiàn", "这辆": "zhè liàng", "每间": "měi jiān", "再挤": "zài jǐ", "再剪": "zài jiǎn", "买得到": "mǎi de dào", "找得到": "zhǎo de dào", "找不到": "zhǎo bu dào", "吃得到": "chī de dào", "猜得到": "cāi de dào", "跨年": "kuànián", "铺头": "pùtóu", "入行": "rùháng", "冷藏格": "lěngcánggé", "最真的": "zuì zhēn de", "好大片": "hǎo dà piàn", "蛋黄": "dànhuáng", "前菜": "qiáncài",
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
        elif c == "了" and word == c and before == "不":
            out[i] = "liǎo"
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
        elif HAN.match(w) or w in READ:
            out += syllables(w, text[at + len(w) : at + len(w) + 1], text[max(0, at - 1) : at]) + " "
        else:
            out += w.strip() + (" " if w.strip() else "")
        at += len(w)
    return out.strip()


to_traditional = opencc.OpenCC("s2tw")


def traditional(text):
    text = to_traditional.convert(text)
    for wrong, right in {"臺": "台", "面包": "麵包", "款面": "款麵", "分鍾": "分鐘", "海乾什": "海幹什", "卷頭髮": "捲頭髮"}.items():
        text = text.replace(wrong, right)
    return text
