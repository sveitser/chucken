"""tonepairs.py <clips> <models> <out>: what the word next to it says about a tone, for the page of tonemap.py, which has to run first.

Writes pairs.json: the pitch of every two words that are said together, how much higher one is than the other, the same for words of different
moments, and how well a tone can be named. And pairs.mp3 with some of them to listen to, picked at random from those that can be cut out cleanly,
whatever their pitch."""
import collections, concurrent.futures, itertools, json, os, random, sys

import numpy as np
import parselmouth

import mp3
import voices as V
from tonemap import notes

EACH = 2  # pairs of a voice to listen to, for each two tones
TRIES = 50
APART = 0.08  # seconds between two words that are said together


def syllables(recordings, voice):
    """All with a clear pitch, and which are next to each other."""
    out = []
    for n, (mine, middle) in enumerate(recordings):
        for c in mine:
            its = {f["i"]: dict(f, voice=voice, recording=n, middle=middle, tone=int(f["reading"][-1]), shape=s, height=float(np.mean(s[1:4])))
                   for f in c["found"] if (s := V.contour(f["pitch"], middle))}
            for i, s in its.items():
                after = its.get(i + 1)
                if after and after["first"] - s["last"] < APART:
                    s["after"], after["before"] = after, s
            out += its.values()
    return out


def steps(said):
    """For each two tones, how many semitones the one is above the other: of all that are side by side, with their voices, and of as many
    from different clips of one recording. In percent, how often it is above, side by side with its 95% interval. The one that usually is higher goes first."""
    rng, out = np.random.default_rng(1), []
    for a, b in itertools.combinations(range(1, 7), 2):
        near = []
        for s in said:
            n = s.get("after")
            for x, y in ((s, n), (n, s)) if n else ():
                if (x["tone"], y["tone"]) == (a, b):
                    near.append((s["clip"], s["voice"], x["height"] - y["height"]))
        far = []
        for place in sorted({(s["voice"], s["recording"]) for s in said}):
            its = [[s for s in said if (s["voice"], s["recording"]) == place and s["tone"] == t] for t in (a, b)]
            if all(its):
                # As many of each recording as there are side by side in all.
                for _ in range(400):
                    x, y = (i[rng.integers(len(i))] for i in its)
                    if x["clip"] != y["clip"]:
                        far.append(x["height"] - y["height"])
        if np.median([x for *_, x in near]) < 0:
            a, b, near, far = b, a, [(c, v, -x) for c, v, x in near], [-x for x in far]
        by_clip = collections.defaultdict(list)
        for clip, _, x in near:
            by_clip[clip].append(x > 0)
        sums = np.array([(sum(x), len(x)) for x in by_clip.values()])
        low, high = np.quantile([(t := sums[rng.integers(0, len(sums), len(sums))].sum(0))[0] / t[1] for _ in range(1000)], (0.025, 0.975))
        percent = lambda x: round(100 * float(x))
        out.append(dict(tones=[a, b], near=[[v, round(x, 1)] for _, v, x in near], far=[round(x, 1) for x in rng.permutation(far)[: len(near)].tolist()],
                        above=percent(np.mean([x > 0 for *_, x in near])), low=percent(low), high=percent(high), apart=percent(np.mean(np.array(far) > 0))))
    return sorted(out, key=lambda r: -r["above"])


def named(said):
    """How often a program finds which of the six tones a syllable has, in percent, never having seen its clip."""
    from sklearn.ensemble import HistGradientBoostingClassifier
    from sklearn.model_selection import GroupKFold, cross_val_predict

    said = [s for s in said if "before" in s and "after" in s]
    tone = np.array([s["tone"] - 1 for s in said])
    own = lambda s: [*s["shape"], s["shape"][4] - s["shape"][0]]
    near = lambda s: [x for n in (s["before"], s["after"]) for x in [*n["shape"], *(a - s["height"] for a in n["shape"])]]
    words = lambda s: [float(s[n]["tone"] == t) for n in ("before", "after") for t in range(1, 7)]
    out = []
    for x in (own, lambda s: own(s) + near(s), lambda s: own(s) + near(s) + words(s), words):
        model = HistGradientBoostingClassifier(max_iter=150, learning_rate=0.06, max_leaf_nodes=12, min_samples_leaf=15, random_state=1)
        weight = (len(tone) / 6 / np.bincount(tone))[tone]
        found = cross_val_predict(model, np.array([x(s) for s in said]), tone, groups=[s["clip"] for s in said], cv=GroupKFold(8), params={"sample_weight": weight})
        out.append(round(100 * float(np.mean([(found[tone == t] == t).mean() for t in range(6)]))))
    return out


def track(clips, c, s, first, last):
    """The pitch of the phrase every 10 ms, None where there is none, and when each of its words starts, in units of 10 ms."""
    sound = V.sound_of(f"{clips}/{s['clip'].rsplit('/', 1)[1]}")
    pitch = parselmouth.Sound(sound.astype(float), V.HERTZ).to_pitch_ac(time_step=0.01, pitch_floor=60, pitch_ceiling=450)
    start, end = ((f * mp3.SAMPLES - V.DELAY) / mp3.HERTZ for f in (first, last))
    inside = (pitch.xs() >= start) & (pitch.xs() < end)
    at, hertz = pitch.xs()[inside], pitch.selected_array["frequency"][inside]
    line = [round(float(12 * np.log2(h / s["middle"])), 1) if h > 0 else None for h in hertz]
    exact = {f["i"]: f["first"] for f in c["found"]}
    return line, lambda a: round(100 * (exact.get(a["i"], a["at"]) - at[0]))


def voice(clips, folder, v):
    recordings, ear = V.told(clips, folder, v), V.Ear(folder)
    of = {c["clip"]: c for mine, _ in recordings for c in mine}
    said = syllables(recordings, v)
    pairs = [s for s in said if "after" in s]
    random.Random(1).shuffle(pairs)
    out, cells, tries, used = [], collections.Counter(), collections.Counter(), set()
    for s in pairs:
        n = s["after"]
        cell = s["tone"], n["tone"]
        if cells[cell] >= EACH or tries[cell] >= TRIES or s["text"] + n["text"] in used:
            continue
        tries[cell] += 1
        both = dict(clip=s["clip"], i=s["i"], first=s["first"], last=n["last"], reading=f"{s['reading']} {n['reading']}")
        c = V.well_cut(clips, ear, {s["clip"]: of[s["clip"]]["agreed"]}, both)
        if not c or c["at"] + 1 >= len(c["phrase"]):
            continue
        cells[cell] += 1
        used.add(s["text"] + n["text"])
        pair, phrase = V.sounds(clips, s["clip"], *c["cut"], *c["frames"])
        line, start = track(clips, of[s["clip"]], s, *c["frames"][:2])
        agreed = of[s["clip"]]["agreed"]
        k = next(k for k, a in enumerate(agreed) if a["i"] == s["i"]) - c["at"]
        shapes = [[round(float(x), 1) for x in notes(w["pitch"], w["middle"])] for w in (s, n)]
        out.append(([v, s["tone"], n["tone"], c["phrase"], c["readings"], c["at"], *shapes, line, [start(a) for a in agreed[k : k + len(c["phrase"])]]], pair, phrase))
    keep = ("clip", "voice", "recording", "tone", "shape", "height", "first", "last")
    flat = [{k: s[k] for k in keep} | {side: {k: s[side][k] for k in keep} for side in ("before", "after") if side in s} for s in said]
    return out, flat


def main():
    clips, folder, out = sys.argv[1:]
    with concurrent.futures.ProcessPoolExecutor(os.cpu_count()) as e:
        voices = list(e.map(voice, *zip(*((clips, folder, v) for v in V.VOICES))))
    said = [s for _, flat in voices for s in flat]
    marks, audio = [], bytearray()
    for mark, pair, phrase in (p for its, _ in voices for p in its):
        marks.append([*mark, len(audio), len(pair), len(audio) + len(pair), len(phrase)])
        audio.extend(pair + phrase)
    about = dict(steps=steps(said), named=named(said), seconds=[round(float(np.median(x)), 2) for x in ([s["last"] - s["first"] for s in said], [s["after"]["last"] - s["first"] for s in said if "after" in s])])
    for x in about["steps"]:
        print(f"{x['tones'][0]} above {x['tones'][1]}: {x['above']}% ({x['low']}-{x['high']}) of {len(x['near'])} side by side, {x['apart']}% at different moments")
    print("named", about["named"], "seconds", about["seconds"], len(marks), "to listen to")
    # Voice, both tones, and the pitch of each at five moments.
    every = [[s["voice"], s["tone"], s["after"]["tone"], *(round(x, 1) for x in s["shape"] + s["after"]["shape"])] for s in said if "after" in s]
    with open(f"{out}/pairs.json", "w") as f:
        json.dump(dict(about, every=every, pairs=marks), f, ensure_ascii=False, separators=(",", ":"))
    with open(f"{out}/pairs.mp3", "wb") as f:
        f.write(audio)


if __name__ == "__main__":
    main()
