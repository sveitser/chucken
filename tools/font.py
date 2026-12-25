"""font.py <lxgw_wenkai_tc_bold.ttf>: make the app's Kai font, with only the characters people are likely to write.

The whole font from https://github.com/lxgw/LxgwWenkaiTC has far more, and was most of the size of the app. A character that is
left out shows in the system's font. Needs fonttools and opencc."""
import os, sys

import opencc
from fontTools import subset

HERE = os.path.dirname(os.path.abspath(__file__))
APP = f"{HERE}/../app/src/main"


def level(encoding, rows):
    """The characters of a national standard's list of common ones."""
    for a, b in rows:
        try:
            yield bytes([a, b]).decode(encoding)
        except UnicodeDecodeError:
            pass


simplified = "".join(level("gb2312", ((a, b) for a in range(0xB0, 0xD8) for b in range(0xA1, 0xFF))))
used = "".join(open(f, encoding="utf-8").read() for f in (f"{APP}/assets/deck.tsv", f"{APP}/assets/frequency.tsv", f"{HERE}/street/pool.tsv", f"{HERE}/words.tsv"))
text = simplified + opencc.OpenCC("s2t").convert(simplified) + opencc.OpenCC("s2hk").convert(simplified) + used
marks = "".join(map(chr, [*range(0x20, 0x250), *range(0x2010, 0x2040), *range(0x3000, 0x3020), *range(0xFF00, 0xFF60)]))

options = subset.Options(layout_features=["*"], name_IDs=["*"], notdef_outline=True, hinting=False)
font = subset.load_font(sys.argv[1], options)
maker = subset.Subsetter(options)
maker.populate(text=text + marks)
maker.subset(font)
subset.save_font(font, f"{APP}/res/font/lxgw_wenkai_tc_bold.ttf", options)
missing = {c for c in used if c >= "\u3400"} - set(map(chr, font.getBestCmap()))
print(len(font.getBestCmap()), "characters,", "not in the font:", "".join(sorted(missing)))
