"""tonemap.py <clips> <models> <out> [backup]: a page that shows the pitch of each tone of each voice, to look at and listen to.

Shows all that is in voices.tsv, and some more of each voice: clear ones, less typical ones and those that sound like another tone.
With a backup of the app it also shows how often you got each right. Open <out>/index.html through a web server.
It prints how well pitch tells the tones apart: see "What the pitch tells" in README.md. Run voices.py before this."""
import collections, concurrent.futures, json, os, random, shutil, sys

import numpy as np

import find
import voices as V

MORE = {V.CLEAR: 4, V.LESS: 8, V.OTHER: 6}  # of each tone of a voice, besides what the app has
TRIES = 60
# In each, the first tone should be higher than the second.
HIGHER = [(1, 3), (1, 6), (1, 4), (3, 6), (3, 4), (6, 4)]


def notes(pitch, middle):
    """In semitones from the middle, every 10 ms."""
    pitch = np.array(pitch)
    voiced = np.flatnonzero(pitch > 0)
    run = max(np.split(voiced, np.flatnonzero(np.diff(voiced) > 2) + 1), key=len)
    out = 12 * np.log2(pitch[run] / middle)
    out = out[: max(6, int(len(out) * 0.92))]
    at = run[: len(out)] - run[0]
    return np.interp(np.arange(at[-1] + 1), at, out)


def higher(recordings):
    """How often the higher tone really is higher, for words next to each other and for words of different clips."""
    near, far, pick = collections.defaultdict(list), collections.defaultdict(list), random.Random(1)
    for mine, middle in recordings:
        its = collections.defaultdict(list)
        for c in mine:
            said = [(f["i"], int(f["reading"][-1]), np.mean(s[1:4])) for f in c["found"] if (s := V.contour(f["pitch"], middle))]
            for i, tone, height in said:
                its[tone].append((c["clip"], height))
                for j, other, low in said:
                    if abs(i - j) == 1 and (tone, other) in HIGHER:
                        near[tone, other].append(height > low)
        for tone, other in HIGHER:
            for _ in range(700 if its[tone] and its[other] else 0):
                a, b = pick.choice(its[tone]), pick.choice(its[other])
                if a[0] != b[0]:
                    far[tone, other].append(a[1] > b[1])
    return [round(100 * float(np.mean([np.mean(x[p]) for p in HIGHER if x[p]]))) for x in (near, far)]


def voice(clips, folder, out, answers, v):
    recordings, ear = V.told(clips, folder, v), V.Ear(folder)
    agreed = {c["clip"]: c["agreed"] for mine, _ in recordings for c in mine}
    rows = V.judged(recordings)
    by_key = {V.key(r): r for r in rows}
    marks, audio = [], bytearray()

    def add(s, phrase, readings, at, cut, frames, app):
        one, whole = V.sounds(clips, s["clip"], *cut, *frames)
        q = notes(s["pitch"], s["middle"])
        n, k = len(q), max(2, len(q) // 5)
        right = answers.get(V.key(s), [])
        marks.append([v, int(s["reading"][-1]), round(float(np.median(q[-k:]) - np.median(q[:k])), 2), round(float(np.mean(q[n // 5 : n - n // 5])), 2), phrase, readings, at,
                      sum(right), len(right), len(audio), len(one), len(audio) + len(one), len(whole), [round(float(p), 1) for p in q], s["kind"], s["like"], int(app)])
        audio.extend(one + whole)

    app = {r[0]: r for r in V.present() if int(r[1]) == v}
    for k, r in app.items():
        if k in by_key:
            add(by_key[k], r[2], r[3], int(r[4]), map(int, r[5:8]), map(int, r[11:14]), True)
    shown = len(marks)
    rest = [r for k, r in by_key.items() if k not in app and k not in V.BAD]
    random.Random(1).shuffle(rest)
    for tone in range(1, 7):
        for kind, most in MORE.items():
            taken = 0
            for s in [r for r in rest if int(r["reading"][-1]) == tone and r["kind"] == kind][:TRIES]:
                if taken < most and (c := V.well_cut(clips, ear, agreed, s)):
                    taken += 1
                    add(s, c["phrase"], c["readings"], c["at"], c["cut"], c["frames"], False)
    with open(f"{out}/voice{v}.json", "w") as f:
        f.write("[\n" + ",\n".join(json.dumps(m, ensure_ascii=False, separators=(",", ":")) for m in marks) + "\n]")
    with open(f"{out}/voice{v}.mp3", "wb") as f:
        f.write(audio)
    tone = np.array([V.SHAPE[int(r["reading"][-1])] for r in rows])
    found = np.mean([np.mean([r["like"] == t for r, mine in zip(rows, tone) if mine == t]) for t in range(5)])
    near, far = higher(recordings)
    return (f"voice {v}: {shown} of {len(app)} in the app and {len(marks) - shown} more. Pitch alone finds {100 * found:.0f}% of the tones, 20% being chance. "
            f"The higher of two tones is higher in {near}% next to each other and {far}% in different clips, 50% being chance.")


def main():
    clips, folder, out = sys.argv[1:4]
    answers = collections.defaultdict(list)
    if sys.argv[4:]:
        with open(sys.argv[4]) as f:
            for a in json.load(f)["answers"]:
                if a["card"].startswith("tone-heard-") and not a["undone"]:
                    answers[a["card"][len("tone-heard-") :]].append(a["knew"])
    os.makedirs(out, exist_ok=True)
    shutil.copy(f"{find.HERE}/tonemap.html", f"{out}/index.html")
    with concurrent.futures.ProcessPoolExecutor(os.cpu_count()) as e:
        for line in e.map(voice, *zip(*((clips, folder, out, dict(answers), v) for v in V.VOICES))):
            print(line)


if __name__ == "__main__":
    main()
