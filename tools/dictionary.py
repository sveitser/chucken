"""dictionary.py <folder>: make app/src/main/assets/dictionary.tsv from CC-Canto, its Cantonese readings for CC-CEDICT, and CC-CEDICT.

The folder holds the unzipped cccanto-webdist.txt and cccedict-canto-readings-150923.txt from https://cccanto.org, and cedict_ts.u8
from https://www.mdbg.net/chinese/dictionary?page=cc-cedict. Needs opencc.

Lines are word, reading, meanings, sorted by the bytes of the word so that the app can search without reading it all. CC-Canto wins
where it has a word, as CC-CEDICT describes Mandarin. words.tsv wins over both: corrections for how Hong Kong uses a word, and words
without a reading, which are left out because in speech they are nearly always two words that happen to meet."""
import collections, os, re, sys

import opencc

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = f"{HERE}/../app/src/main/assets/dictionary.tsv"
LINE = re.compile(r"(\S+) \S+ \[([^\]]*)\](?: \{([^}]*)\})?(?: ?/(.*)/)?")
HAN = re.compile(r"[\u3400-\u9fff\U00020000-\U0003ffff]")
SYLLABLES = re.compile(r"[a-z]+[1-6]( [a-z]+[1-6])*")
hong_kong = opencc.OpenCC("t2hk")


def read(name):
    for line in open(f"{sys.argv[1]}/{name}", encoding="utf-8"):
        found = LINE.match(line.strip())
        if found and line[0] != "#":
            word, pinyin, jyutping, meanings = found.groups()
            yield word, pinyin.lower(), (jyutping or "").split("/")[0].strip(), meanings or ""


def tidy(meanings):
    out = []
    for m in meanings.split("/"):
        # 裡|里[li3] and 了le [了] say the same word again in other ways.
        m = re.sub(r"([\u3400-\u9fff]+)\|[\u3400-\u9fff]+", r"\1", m)
        m = re.sub(r"([\u3400-\u9fff]+)[^\W\d_\u3400-\u9fff]+ \[\1\]", r"\1", m)
        m = re.sub(r"\[[^\]\u3400-\u9fff]*\]", "", m)
        m = re.sub(r"^\((noun|verb|adjective|adjectival|adverb|adverbial|pronoun|phrase|n|v|adj|adv)\b[^)]*\) *", "", m.strip())
        # Measure words, listed after the meaning.
        m = re.sub(r" M: ?[\u3400-\u9fff]+$", "", m)
        m = re.sub(r"\s+", " ", m.replace("\t", " ")).strip()
        if m and not m.startswith(("CL:", "Taiwan pr.", "also pr.", "see also", "Mandarin equivalent")) and m not in out:
            out.append(m)
    return out


entries = collections.OrderedDict()


def add(word, reading, meanings):
    if len(word) > 8 or not HAN.search(word) or not meanings:
        return
    reading = reading if SYLLABLES.fullmatch(reading) else ""
    # The deck is in the characters Hong Kong uses.
    for w in {word, hong_kong.convert(word)}:
        had = entries.setdefault((w, reading), [])
        had += [m for m in meanings if m not in had]


for word, _, jyutping, meanings in read("cccanto-webdist.txt"):
    add(word, jyutping, tidy(meanings))
cantonese = {word for word, _ in entries}
readings = {(word, pinyin): jyutping for word, pinyin, jyutping, _ in read("cccedict-canto-readings-150923.txt")}
for word, pinyin, _, meanings in read("cedict_ts.u8"):
    if word not in cantonese:
        add(word, readings.get((word, pinyin), ""), tidy(meanings))

# An entry that only names another one gets the meanings of that.
by_word = collections.defaultdict(list)
for (word, _), meanings in entries.items():
    by_word[word] += meanings
for key, meanings in entries.items():
    others = [re.match(r"\(?(?:old |erhua )?(?:see|variant of) ([\u3400-\u9fff]+)\)?", m) for m in meanings]
    if all(others):
        meanings += [m for m in by_word.get(others[0][1], []) if m not in meanings]

for line in open(f"{HERE}/words.tsv", encoding="utf-8"):
    word, *rest = line.rstrip("\n").split("\t")
    if rest:
        entries[word, rest[0]] = rest[1].split("/")
    else:
        for key in [k for k in entries if k[0] == word]:
            del entries[key]

rows = sorted(((w, r, "/".join(m)) for (w, r), m in entries.items()), key=lambda r: r[0].encode())
with open(OUT, "w", encoding="utf-8") as f:
    f.writelines("\t".join(r) + "\n" for r in rows)
print(len(rows), os.path.getsize(OUT))
