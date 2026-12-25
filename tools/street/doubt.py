"""doubt.py <asr> <cut> [cards]: listen to each cut five ways, louder and slower among them, and print the words that come back different
most of the time. cards is a file like cards.txt, which is the default."""
import collections, concurrent.futures, difflib, os, subprocess, sys

import numpy as np
import sherpa_onnx

import cut

HERE = os.path.dirname(os.path.abspath(__file__))
WAYS = ["anull", "volume=2", "highpass=f=120", "atempo=0.85", "atempo=0.75"]


def load(path, way):
    raw = subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-i", path, "-af", way, "-ar", str(cut.RATE), "-ac", "1", "-f", "f32le", "-"], capture_output=True, check=True, timeout=300).stdout
    return np.frombuffer(raw, np.float32)


def main():
    asr, out = sys.argv[1:3]
    cards = [l.rstrip("\n").split("|") for l in open(sys.argv[3] if len(sys.argv) > 3 else f"{HERE}/cards.txt")]

    def some(k):
        rec = sherpa_onnx.OfflineRecognizer.from_sense_voice(model=f"{asr}/model.int8.onnx", tokens=f"{asr}/tokens.txt", language="yue", num_threads=1)
        found = []
        for clip, text, *_ in cards[k::4]:
            said, want = cut.UNIT.findall(text.lower()), cut.units(text)
            other = collections.defaultdict(list)
            for way in WAYS:
                heard, _ = cut.hear(rec, load(f"{out}/{clip.zfill(12)}.mp3", way))
                got = [cut.units(w)[0] for w in heard]
                for kind, a, b, i, j in difflib.SequenceMatcher(None, want, got, autojunk=False).get_opcodes():
                    now = "".join(heard[i:j])
                    if kind != "equal" and now != "".join(said[a:b]):
                        other[a, b].append(now or "-")
            found += [(clip, "".join(said[a:b]) or "+", " ".join(h), text) for (a, b), h in other.items() if len(h) > 2]
        return found

    with concurrent.futures.ThreadPoolExecutor(4) as e:
        for clip, said, heard, text in sorted(x for part in e.map(some, range(4)) for x in part):
            print(clip, said, "->", heard, "|", text)


if __name__ == "__main__":
    main()
