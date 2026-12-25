"""pool.py <clips> <asr> [count]: list usable clips from easy to hard in pool.tsv, for picking new cards from.

Takes complete, clear, short sentences whose transcript a second recogniser agrees with, <count> clips from the easier half of
what is left. Difficulty, clip, seconds, the transcript, and what the second one heard. Clips already in cards.txt or pool.tsv are skipped, so it can run again for more. What it hears is kept in <clips>/heard.tsv, so a run
that was stopped goes on where it was. Needs what find.py and cut.py need."""
import concurrent.futures, difflib, math, os, random, re, sys, threading

import opencc
import pyarrow.parquet as pq
import sherpa_onnx

import cut
import find

HERE = os.path.dirname(os.path.abspath(__file__))
POOL = f"{HERE}/pool.tsv"
FREQUENCY = f"{HERE}/../../app/src/main/assets/frequency.tsv"
SAME = str.maketrans({"噉": "咁", "啊": "呀", "吖": "呀", "架": "㗎", "喀": "㗎", "畀": "俾"})  # as Stats.kt folds them
hk = opencc.OpenCC("s2hk")
HAN = re.compile(r"[\u3400-\u9fff]")
CANTONESE = re.compile("[嘅咗喺嚟佢哋嘢唔冇啲咩㗎喎囉咁啫乜嗰]")
TALK = re.compile("[你我]|咩|乜|點解|點樣|邊度|邊個|唔該|幾多|[呀啊㗎喇囉喎啦]")
# Written Chinese, Mandarin, the mainland, and the talk of video hosts about their videos.
NOT = re.compile("[的是在們這那沒麼他她]|不|什|訂閱|條片|頻道|大家好|觀眾|影片|直播|字幕|廣州|深圳|佛山|東莞|微信|抖音|人民幣|公安")
REPEAT = re.compile(r"(.{1,4})\1{2,}")
MISSPELT = str.maketrans("系繫渠吾慨哂曬", "係係佢唔嘅晒晒")
AGREE = 0.94

rows = [l.rstrip("\n").split("\t") for l in open(FREQUENCY)]
total, counts = int(rows[0][1]), {w: int(n) for w, n in rows[1:]}
longest = max(map(len, counts))


def words(text):
    """The words in text, taking the longest that fits each time, as the app does."""
    for run in re.findall(r"[\u3400-\u9fff]+|[A-Za-z']+", text.translate(SAME)):
        if run[0].isascii():
            yield run
            continue
        i = 0
        while i < len(run):
            n = next((n for n in range(min(longest, len(run) - i), 1, -1) if run[i : i + n] in counts), 1)
            yield run[i : i + n]
            i += n


def difficulty(text, seconds):
    """Rare words, length and speed. The rarest three words count, as one unknown word is enough to lose a sentence."""
    known = [w for w in words(text)]
    rare = sorted((8 if w[0].isascii() else math.log2(total / counts.get(w, 0.5)) for w in set(known)), reverse=True)[:3]
    syllables = len(HAN.findall(text))
    return round(sum(rare) / len(rare) + 0.35 * syllables + 0.8 * max(0, syllables / seconds - 4), 1)


def eligible(clips, done):
    seen = set()
    for path in find.tables(clips):
        for batch in pq.ParquetFile(path).iter_batches(columns=["audio_filename", "text", "start", "end", "dnsmos"]):
            for name, text, start, end, quality in zip(*(c.to_pylist() for c in batch.columns)):
                clip, seconds = name.rsplit("/", 1)[1][:-4].lstrip("0"), end - start
                if quality < 3 or not 1.8 <= seconds <= 6.5 or clip in done:
                    continue
                text = hk.convert(text.strip()).translate(MISSPELT)
                plain = "".join(HAN.findall(text))
                if not 6 <= len(plain) <= 24 or plain in seen or text[-1] not in "。？！?!.":
                    continue
                # Broken off again and again, or half in English.
                if len(re.findall("[，,、]", text)) > len(plain) / 5 or len(re.findall("[A-Za-z]+", text)) > 2:
                    continue
                if NOT.search(text) or REPEAT.search(plain) or not CANTONESE.search(text) or not TALK.search(text):
                    continue
                seen.add(plain)
                yield difficulty(text, seconds), name, clip, text, round(seconds, 1)


def recall(clips):
    path = f"{clips}/heard.tsv"
    return dict(l.rstrip("\n").split("\t") for l in open(path)) if os.path.exists(path) else {}


def heard(clips, asr, chosen):
    """Writes down what the second recogniser hears in each clip."""
    lock, workers = threading.Lock(), 2
    with open(f"{clips}/heard.tsv", "a", buffering=1) as out:
        def some(k):
            rec = sherpa_onnx.OfflineRecognizer.from_sense_voice(model=f"{asr}/model.int8.onnx", tokens=f"{asr}/tokens.txt", language="yue", num_threads=1)
            for _, name, clip, _, _ in chosen[k::workers]:
                text = "".join(cut.hear(rec, cut.load(f"{clips}/{name.rsplit('/', 1)[1]}"))[0])
                with lock:
                    out.write(f"{clip}\t{text}\n")

        with concurrent.futures.ThreadPoolExecutor(workers) as e:
            list(e.map(some, range(workers)))


def main():
    clips, asr = sys.argv[1:3]
    count = int(sys.argv[3]) if len(sys.argv) > 3 else 6000
    old = [l.rstrip("\n").split("\t") for l in open(POOL)] if os.path.exists(POOL) else []
    done = {r[1] for r in old} | {l.split("|")[0] for l in open(f"{HERE}/cards.txt")}
    all = sorted(eligible(clips, done))
    print(len(all), "eligible")
    if count == 0:
        for i in range(0, len(all), max(1, len(all) // 60)):
            print(*all[i][::3], all[i][4])
        return
    # The harder half can wait until the easier one is used up.
    known = recall(clips)
    left = [c for c in all if c[2] not in known]
    print(len(left), "not heard yet")
    easier = left[: max(count, len(left) // 2)]
    random.shuffle(easier)
    # Those that a stopped run has downloaded come first.
    easier.sort(key=lambda c: not os.path.exists(f"{clips}/{c[1].rsplit('/', 1)[1]}"))
    chosen = {c[1]: c for c in easier[:count]}
    chosen = [chosen[n] for n in find.download(clips, chosen)]
    print(len(chosen), "downloaded", flush=True)
    heard(clips, asr, chosen)
    new, known = [], recall(clips)
    for hard, _, clip, text, seconds in all:
        other = known.get(clip, "")
        agree = difflib.SequenceMatcher(None, cut.units(text), cut.units(other), autojunk=False).ratio()
        if agree >= AGREE:
            new.append([str(hard), clip, str(seconds), text.replace("\t", " "), other])
    print(len(new), "agree")
    with open(POOL, "w") as f:
        f.writelines("\t".join(r) + "\n" for r in sorted(old + new, key=lambda r: float(r[0])))


if __name__ == "__main__":
    main()
