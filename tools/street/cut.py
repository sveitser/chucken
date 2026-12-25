"""cut.py <clips> <asr> <out>: cut each clip to the words on its card, save it as <out>/<clip>.wav, then listen again and compare.

Needs sherpa-onnx, ToJyutping, opencc, numpy, soundfile and ffmpeg."""
import concurrent.futures, difflib, json, os, re, subprocess, sys

import numpy as np
import opencc
import sherpa_onnx
import soundfile as sf
import ToJyutping

HERE = os.path.dirname(os.path.abspath(__file__))
RATE = 48000
PAD = 0.25  # silence before the audio the recogniser gets; it misses a first word otherwise
hk = opencc.OpenCC("s2hk")
UNIT = re.compile(r"[\u3400-\u9fff]|[a-z]+")


def units(text):
    """Characters as readings without tone, merging what Hong Kong speech merges, and Latin words as they are."""
    readings = {}
    for i, (_, r) in enumerate(ToJyutping.get_jyutping_list(text)):
        s = re.sub(r"\d", "", (r or "").split(" ")[0])
        s = re.sub("^ng", "", s)
        readings[i] = re.sub("^n", "l", s) or "m"
    return [m.group() if m.group()[0].isascii() else readings[m.start()] for m in UNIT.finditer(text.lower())]


def load(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ar", str(RATE), "-ac", "1", "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32)


def hear(rec, audio):
    quiet = np.zeros(int(16000 * PAD), np.float32)
    s = rec.create_stream()
    s.accept_waveform(16000, np.concatenate([quiet, audio[::3], quiet]))
    rec.decode_stream(s)
    words, times = [], []
    for token, at in zip(s.result.tokens, s.result.timestamps):
        token = hk.convert(token)
        if re.fullmatch("[a-z']+", token) and words and words[-1][0].isascii() and not token.startswith("▁"):
            words[-1] += token
        elif UNIT.search(token.lower()):
            words.append(token.strip("▁ ").lower())
            times.append(at - PAD)
    return words, times


def quietest(level, a, b):
    a, b = int(max(a, 0) * 100), int(max(b, 0) * 100)
    a = min(a, len(level) - 1)
    return (a + int(np.argmin(level[a : max(b, a + 1)]))) / 100


def cut(rec, clip, text):
    audio = load(f"{CLIPS}/{clip}.mp3")
    words, times = hear(rec, audio)
    heard, want = [units(w)[0] for w in words], units(text)
    blocks = [b for b in difflib.SequenceMatcher(None, heard, want, autojunk=False).get_matching_blocks() if b.size]
    # Common syllables match anywhere, so an end only counts next to another match.
    solid = [b for b in blocks if b.size > 1] or blocks
    first, last = solid[0].a - solid[0].b, solid[-1].a + solid[-1].size - 1 + len(want) - solid[-1].b - solid[-1].size
    first, last = max(first, 0), min(last, len(heard) - 1)
    w = RATE // 100
    n = len(audio) // w
    level = np.convolve(np.sqrt((audio[: n * w].reshape(n, w) ** 2).mean(1)), np.ones(3) / 3, "same")
    start = 0 if first == 0 else quietest(level, times[first - 1] + 0.05, times[first] + 0.02)
    end = len(audio) / RATE if last == len(heard) - 1 else quietest(level, times[last] + 0.06, times[last + 1] + 0.02)
    # How loud the sound is where it was cut, against the speech: high means mid-word.
    loud = np.percentile(level, 90)
    at = [round(float(level[min(int(t * 100), len(level) - 1)] / loud), 2) for t in (start, end)]
    edges = [at[0] if start else 0, at[1] if end < len(audio) / RATE else 0]
    # Leave some silence, or soft first consonants go with it.
    sound = np.flatnonzero(level[int(start * 100) : int(end * 100)] > 10 ** (-55 / 20)) / 100
    start, end = max(start, start + sound[0] - 0.15), min(end, start + sound[-1] + 0.2)
    out = audio[int(start * RATE) : int(end * RATE)].copy()
    fade = RATE // 80
    out[:fade] *= np.linspace(0, 1, fade)
    out[-fade:] *= np.linspace(1, 0, fade)
    sf.write(f"{OUT}/{clip}.wav", out, RATE)
    again, _ = hear(rec, out)
    got = [units(x)[0] for x in again]
    ratio = difflib.SequenceMatcher(None, got, want, autojunk=False).ratio()
    return dict(clip=clip, ratio=round(ratio, 2), ends=got[:1] == want[:1] and got[-1:] == want[-1:],
                edges=edges, seconds=round(len(out) / RATE, 1), of=round(len(audio) / RATE, 1), card=text, heard="".join(again))


def main():
    os.makedirs(OUT, exist_ok=True)
    cards = [l.rstrip("\n").split("|") for l in open(f"{HERE}/cards.txt")]

    def some(k):
        rec = sherpa_onnx.OfflineRecognizer.from_sense_voice(model=f"{ASR}/model.int8.onnx", tokens=f"{ASR}/tokens.txt", language="yue", num_threads=1)
        return [cut(rec, c[0].zfill(12), c[1]) for c in cards[k::4]]

    with concurrent.futures.ThreadPoolExecutor(4) as e:
        found = [r for rows in e.map(some, range(4)) for r in rows]
    found.sort(key=lambda r: r["ratio"])
    json.dump(found, open(f"{OUT}/report.json", "w"), ensure_ascii=False, indent=0)
    for r in found:
        print(r["clip"].lstrip("0"), r["ratio"], "" if r["ends"] else "ENDS", r["edges"], f'{r["seconds"]}/{r["of"]}s\n   {r["card"]}\n   {r["heard"]}')


if __name__ == "__main__":
    CLIPS, ASR, OUT = sys.argv[1:4]
    main()
