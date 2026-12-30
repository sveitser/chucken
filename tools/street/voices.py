"""voices.py <clips> <models>: finds single syllables of a few voices, to learn the tones by ear, and writes them to voices.tsv.

A stretch of consecutive clips is from one video. Of its syllables this takes those that
1. two recognisers agree on: the dataset's transcript and the one in cut.py,
2. can be cut out cleanly, with a moment of silence before and after: a consonant like k or s closes the mouth, an m or l goes on humming,
3. have the pitch that their tone should have, compared with the others of the same voice.
Together they are few, a handful in a minute of speech. What is found in each stretch, which takes minutes, is kept in <clips>/voices/.

<models> holds model.int8.onnx and tokens.txt as for cut.py, and speaker.onnx, which is 3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced
of sherpa-onnx. Needs numpy, sherpa-onnx, ToJyutping, opencc, pyarrow, praat-parselmouth, scikit-learn, torch, torchaudio, requests and ffmpeg."""
import collections, concurrent.futures, difflib, json, os, re, subprocess, sys

import numpy as np
import opencc
import parselmouth
import pyarrow.parquet as pq
import ToJyutping

import find, level, mp3

# First and last clip of the stretches of each voice, in the order to learn them.
VOICES = {
    1: [(948122, 948181), (569156, 569215), (1282886, 1282945), (1119734, 1119793), (703112, 703171), (1310772, 1310831), (1150203, 1150264)],
    2: [(216180, 216255), (14035, 14097), (61434, 61499), (419751, 419821), (374863, 374923)],
    3: [(1144983, 1145045), (955053, 955113), (573738, 573798), (846088, 846150), (817386, 817449)],
    4: [(1079880, 1079995)],
}
MOST = 24  # syllables of a voice for each of the four tones
LEAST = 10  # or the voice is left out, as one of the four would hardly ever be right
SAME = 3  # times that a voice says the same syllable
OUT = os.path.join(find.HERE, "../../app/src/main/assets/voices.tsv")
# Of the tones that sound alike: high, rising, level, falling. As in Tones.kt.
GROUP = {1: 0, 2: 1, 5: 1, 3: 2, 6: 2, 4: 3}
HARD = re.compile("gw|kw|[ptkbdgczsfh]")
ONSET = re.compile("(gw|kw|ng|[bpmfdtnlgkhzcsjw])?")
HAN = re.compile("[\u3400-\u9fff]")
SPELLING = str.maketrans("系繫渠吾慨哂曬喀架", "係係佢唔嘅晒晒㗎㗎")
# Nobody wants to hear these again and again.
NOT = re.compile("習|近平|政府|共產|中共|黨|特首|林鄭|黃之鋒|示威|暴動|親自部署|導彈|子彈|警|國安|總統|特朗普|拜登|烏克蘭|俄|北京|台灣|大陸|死|殺|強姦|性侵|屌|閪|柒|仆街")
HERTZ = 16000
# Decoders are late by this many samples, at 24 kHz.
DELAY = 1105
to_hk = opencc.OpenCC("s2hk")


def spelled(text):
    return to_hk.convert(text).translate(SPELLING)


def readings(text):
    return [(r or "").split(" ")[0] for _, r in ToJyutping.get_jyutping_list(text)]


def sound_of(path):
    command = ["ffmpeg", "-nostdin", "-v", "error", "-i", path, "-ar", str(HERTZ), "-ac", "1", "-f", "f32le", "-"]
    return np.frombuffer(subprocess.run(command, capture_output=True, check=True).stdout, np.float32)


class Models:
    def __init__(self, folder):
        import sherpa_onnx, torch, torchaudio

        self.torch, self.torchaudio = torch, torchaudio
        self.listener = sherpa_onnx.OfflineRecognizer.from_sense_voice(
            model=f"{folder}/model.int8.onnx", tokens=f"{folder}/tokens.txt", language="yue", num_threads=os.cpu_count())
        self.speaker = sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=f"{folder}/speaker.onnx", num_threads=os.cpu_count()))
        self.aligner = torchaudio.pipelines.MMS_FA.get_model(with_star=False).eval()
        self.letters = torchaudio.pipelines.MMS_FA.get_dict(star=None)

    def hear(self, sound):
        """What is said and about when: (text, reading or None, seconds, letters)."""
        quiet = np.zeros(HERTZ // 4, np.float32)
        s = self.listener.create_stream()
        s.accept_waveform(HERTZ, np.concatenate([quiet, sound, quiet]))
        self.listener.decode_stream(s)
        tokens = [(spelled(t), at - 0.25) for t, at in zip(s.result.tokens, s.result.timestamps)]
        reading = iter(readings("".join(t for t, _ in tokens if HAN.search(t))))
        out = []
        for text, at in tokens:
            if HAN.search(text):
                r = next(reading)
                if re.fullmatch("[a-z]+[1-6]", r):
                    out.append((text, r, at, r[:-1]))
            elif letters := re.sub("[^a-z]", "", text.lower()):
                out.append((text, None, at, letters))
        return out

    def voice(self, sound):
        s = self.speaker.create_stream()
        s.accept_waveform(HERTZ, sound)
        s.input_finished()
        v = np.array(self.speaker.compute(s))
        return v / np.linalg.norm(v)

    def align(self, sound, words):
        """Where each word is exactly: start, vowel, end in seconds, and how sure. None if they do not fit in."""
        # With half the digits it is twice as fast on some processors, and hears the same.
        with self.torch.inference_mode(), self.torch.autocast("cpu", self.torch.bfloat16):
            scores = self.aligner(self.torch.from_numpy(sound.copy())[None])[0].float()
        target = self.torch.tensor([[self.letters[c] for w in words for c in w[3]]])
        try:
            path, sure = self.torchaudio.functional.forced_align(scores, target, blank=0)
        except RuntimeError:
            return None
        spans = self.torchaudio.functional.merge_tokens(path[0], sure[0].exp())
        step, at, out = len(sound) / HERTZ / scores.shape[1], 0, []
        for w in words:
            mine = spans[at : at + len(w[3])]
            at += len(w[3])
            onset = len(ONSET.match(w[3]).group()) if w[1] else 0
            out.append((mine[0].start * step, mine[min(onset, len(mine) - 1)].start * step, mine[-1].end * step, float(np.mean([m.score for m in mine]))))
        return out


def loudness(sound, hertz):
    """In dB, every 10 ms."""
    n = hertz // 100
    m = len(sound) // n
    db = 20 * np.log10(np.sqrt((sound[: m * n].reshape(m, n) ** 2).mean(1)) + 1e-5)
    return np.convolve(np.pad(db, 1, "edge"), np.ones(3) / 3, "valid")


def candidates(models, clip, path, said):
    """The syllables of a clip that may be cut out, and all that both recognisers agree on."""
    sound = sound_of(path)
    words = models.hear(sound)
    han = [i for i, w in enumerate(words) if w[1]]
    # n and l are the same to most, as are ng and nothing.
    fold = lambda r: re.sub("^n(?=[aeiou])", "l", re.sub("^ng", "", r.rstrip("123456"))) or "ng"
    other = readings("".join(HAN.findall(spelled(said))))
    agreed = {}
    for m in difflib.SequenceMatcher(None, [fold(words[i][1]) for i in han], [fold(r) for r in other], autojunk=False).get_matching_blocks():
        for j in range(m.size):
            i = han[m.a + j]
            if m.size > 1 and words[i][1] == other[m.b + j]:
                agreed[i] = dict(i=i, text=words[i][0], reading=words[i][1], at=words[i][2], gap=words[i][2] - (words[i - 1][2] if i else -1))

    def clean(i):
        # A syllable that stops short has no room for its tone.
        after = words[i + 1] if i + 1 < len(words) else None
        return HARD.match(words[i][1]) and words[i][1][-2] not in "ptk" and (after is None or HARD.match(after[3]) or after[2] - words[i][2] > 0.5)

    # Needs what is around a syllable too, to be sure.
    spans = models.align(sound, words) if agreed else None
    if spans is None:
        return None
    db = loudness(sound, HERTZ)
    # The quietest moment before the vowel of each word.
    cuts = []
    for k, (_, vowel, _, _) in enumerate(spans):
        low = max(spans[k - 1][2] - 0.02 if k else 0, vowel - 0.25, 0)
        a = min(int(low * 100), len(db) - 1)
        b = max(a + 1, min(int(max(vowel, low + 0.03) * 100), len(db) - 1))
        cuts.append((a + int(np.argmin(db[a:b]))) / 100)
    cuts.append(len(db) / 100)
    pitch = parselmouth.Sound(sound.astype(float), HERTZ).to_pitch_ac(time_step=0.01, pitch_floor=60, pitch_ceiling=450)

    found = []
    for i in filter(clean, agreed):
        first, last = cuts[i], cuts[i + 1]
        loudest = db[int(first * 100) : max(int(last * 100), int(first * 100) + 1)].max()
        # Until it falls silent, if that is before the next one.
        silent = np.flatnonzero(db[int(spans[i][2] * 100) : int(last * 100)] < loudest - 28)
        pause = len(silent) > 6
        if pause:
            last = int(spans[i][2] * 100 + silent[0]) / 100
        dips = [db[int(first * 100)] - loudest, db[min(int(last * 100), len(db) - 1)] - loudest]
        after = "" if pause or i + 1 == len(words) else words[i + 1][3]
        if not 0.16 <= last - first <= 0.55 or max(dips) > -14 or spans[i][3] < 0.5 or after and not HARD.match(after):
            continue
        inside = (pitch.xs() >= first) & (pitch.xs() < last)
        found.append(dict(agreed[i], clip=clip, first=float(first), last=float(last), pitch=pitch.selected_array["frequency"][inside].tolist()))
    return dict(clip=clip, voice=models.voice(sound).tolist(), found=found, agreed=list(agreed.values()))


def stretch(clips, folder, first, last, models=[]):
    kept = f"{clips}/voices/{first}.json"
    if not os.path.exists(kept):
        if not models:
            models.append(Models(folder))
        said = {}
        for table in find.tables(clips):
            rows = pq.read_table(table, columns=["audio_filename", "text"], filters=[("id", ">=", f"{first:010d}"), ("id", "<=", f"{last:010d}")])
            said.update(zip(rows["audio_filename"].to_pylist(), rows["text"].to_pylist()))
        names = sorted(find.download(clips, said))
        found = [c for n in names if (c := candidates(models[0], n, f"{clips}/{n.rsplit('/', 1)[1]}", said[n]))]
        os.makedirs(os.path.dirname(kept), exist_ok=True)
        with open(kept, "w") as f:
            json.dump(found, f, ensure_ascii=False)
    with open(kept) as f:
        return json.load(f)


def contour(pitch, middle):
    """Five semitones along the syllable, compared with the middle of the voice, or None if there is no clear pitch."""
    pitch = np.array(pitch)
    voiced = np.flatnonzero(pitch > 0)
    if len(voiced) < 7:
        return None
    run = max(np.split(voiced, np.flatnonzero(np.diff(voiced) > 2) + 1), key=len)
    if len(run) < 7:
        return None
    notes = 12 * np.log2(pitch[run] / middle)
    notes = notes[: max(6, int(len(notes) * 0.92))]
    if np.abs(np.diff(notes)).max() > 3:
        return None
    at = [int(a * (len(notes) - 1)) for a in (0.15, 0.35, 0.55, 0.75, 0.95)]
    return [float(np.median(notes[max(0, i - 1) : i + 2])) for i in at]


def in_tune(stretches):
    """The syllables of one voice that have the pitch of their tone, the clearest first."""
    from sklearn.ensemble import RandomForestClassifier
    from sklearn.model_selection import GroupKFold, cross_val_predict

    voices = np.array([c["voice"] for s in stretches for c in s])
    center = np.median(voices, 0)
    for _ in range(4):
        center /= np.linalg.norm(center)
        center = voices[voices @ center > 0.6].mean(0)
    center /= np.linalg.norm(center)
    rows, shapes = [], []
    for s in stretches:
        mine = [c for c in s if np.array(c["voice"]) @ center > 0.6]
        # Recordings differ a little, so each has its own middle.
        middle = np.median([p for c in mine for f in c["found"] for p in f["pitch"] if p > 0] or [1])
        for f in (f for c in mine for f in c["found"]):
            if shape := contour(f["pitch"], middle):
                rows.append(f)
                shapes.append([*shape, shape[4] - shape[0], sum(p > 0 for p in f["pitch"]) / 20])
    x, tone = np.array(shapes), np.array([GROUP[int(r["reading"][-1])] for r in rows])
    # What the others say about each, never having seen its clip.
    forest = RandomForestClassifier(400, min_samples_leaf=3, class_weight="balanced_subsample", n_jobs=os.cpu_count(), random_state=1)
    sure = cross_val_predict(forest, x, tone, groups=[r["clip"] for r in rows], cv=GroupKFold(8), method="predict_proba")
    height, rise = x[:, 1:4].mean(1), x[:, 4] - x[:, :4].min(1)
    high, low = (np.median(height[tone == t]) for t in (0, 3))
    looks = np.select(
        [tone == 0, tone == 1, tone == 2],
        [height > high - 1.8, rise > 1.5, (np.abs(x[:, 3] - x[:, 1]) < 2) & (height < high - 1.2) & (height > low + 0.8)],
        height < low + 1.5)
    own = sure[np.arange(len(tone)), tone]
    good = np.flatnonzero((sure.argmax(1) == tone) & (own > 0.45) & (looks > 0))
    print(f"  {len(rows)} clean, {len(good)} in tune", np.bincount(tone[good], minlength=4))
    return [dict(rows[i], tone=int(tone[i])) for i in good[np.argsort(-own[good], kind="stable")]]


def phrase(agreed, k):
    """First and last of the words around the syllable to show, from pause to pause if possible."""
    joined = lambda i: agreed[i]["i"] == agreed[i - 1]["i"] + 1
    low = high = k
    while low > 0 and joined(low):
        low -= 1
    while high + 1 < len(agreed) and joined(high + 1):
        high += 1
    best = None
    for a in range(max(low, k - 8), k + 1):
        for b in range(max(k, a + 3), min(high, a + 9) + 1):
            after = agreed[b + 1]["gap"] if b + 1 < len(agreed) else 1
            score = min(agreed[a]["gap"], 0.9) + min(after, 0.9) - 0.03 * abs(b - a - 6) - (0.3 if a == k else 0)
            if best is None or score > best[0]:
                best = (score, a, b)
    return best and best[1:]


def alone(frames, first, last, steps):
    """Snippet.cut does the same."""
    silent = [mp3.louder(f, -255) for f in frames]
    ends = [silent[first - 3]] * 8
    return b"".join([*ends, *silent[first - 3 : first], *(mp3.louder(f, steps) for f in frames[first:last]), silent[last], *ends])


def cut(clips, agreed, s):
    """The phrase, and which frames are the syllable. None if there is no good phrase around it."""
    k = next(k for k, a in enumerate(agreed) if a["i"] == s["i"])
    around = phrase(agreed, k)
    if not around:
        return None
    a, b = around
    words = agreed[a : b + 1]
    text = "".join(w["text"] for w in words)
    if NOT.search(text) or len({w["text"] for w in words}) < 3:
        return None
    with open(f"{clips}/{s['clip'].rsplit('/', 1)[1]}", "rb") as f:
        data = f.read()
    frames, sound = mp3.frames(data), level.decode(data)
    db = loudness(sound, mp3.HERTZ)

    def quietest(start, end):
        i = max(int(start * 100), 0)
        return (i + int(np.argmin(db[i : max(int(end * 100), i + 1)]))) / 100

    start = s["first"] if a == k else quietest(max(words[0]["at"] - 0.18, words[0]["at"] - words[0]["gap"] + 0.08), words[0]["at"] + 0.02)
    after = words[-1]["at"] + (agreed[b + 1]["gap"] if b + 1 < len(agreed) else 9)
    end = s["last"] if b == k else quietest(min(words[-1]["at"] + 0.12, len(db) / 100 - 0.02), min(after + 0.02, words[-1]["at"] + 0.5, len(db) / 100))
    frame = lambda t: int((t * mp3.HERTZ + DELAY) / mp3.SAMPLES)
    first = max(0, min(frame(start) - 1, frame(s["first"]) - 5))
    last = min(len(frames), frame(max(end, s["last"])) + 3)

    # A frame is heard over the next two, so which ones come closest to the syllable is tried out.
    whole = np.concatenate([np.zeros(DELAY, np.float32), sound])
    wanted = np.zeros_like(whole)
    inside = slice(int(s["first"] * mp3.HERTZ) + DELAY, int(s["last"] * mp3.HERTZ) + DELAY)
    wanted[inside] = whole[inside]
    best = (9, 0, 0)
    for f in range(max(frame(s["first"]) - 1, first + 3), frame(s["first"]) + 3):
        for t in range(max(frame(s["last"]) - 1, f + 5), min(frame(s["last"]) + 2, last)):
            heard = level.decode(alone(frames[first:last], f - first, t - first, 0))
            at = (f - 11) * mp3.SAMPLES
            got = np.zeros(len(whole) + len(heard), np.float32)
            got[max(at, 0) : max(at, 0) + len(heard) - max(-at, 0)] = heard[max(-at, 0) :]
            best = min(best, (float(((got[: len(whole)] - wanted) ** 2).sum() / (wanted**2).sum()), f, t))
    if best[0] > 0.12:
        return None
    _, f, t = best

    # Both about as loud as the deck. Alone, a syllable is so short that this goes by its power.
    whole = level.decode(b"".join(frames[first:last]))
    room = lambda x: (level.CEILING - 20 * np.log10(np.abs(x).max())) / level.STEP
    steps = int(max(-9, min(level.MOST, room(whole) // 1, round((level.TARGET - level.loudness(whole)) / level.STEP))))
    syllable = level.decode(alone(frames[first:last], f - first, t - first, steps))
    power = loudness(syllable, mp3.HERTZ)
    power = 10 * np.log10(np.mean(10 ** (power[power > power.max() - 20] / 10)))
    more = int(max(-6, min(8, room(syllable) // 1, (level.TARGET + 2 - power) // level.STEP)))
    return dict(s, phrase=text, readings=" ".join(w["reading"] for w in words), at=k - a, cut=(f - first, t - first, more), frames=(first, last, steps))


def main():
    clips, folder = sys.argv[1:]
    chosen = []
    for voice, parts in VOICES.items():
        # Some videos are in the dataset twice.
        stretches, seen = [], set()
        for p in parts:
            new = [c for c in stretch(clips, folder, *p) if (text := "".join(a["text"] for a in c["agreed"])) not in seen or len(text) < 5]
            seen.update("".join(a["text"] for a in c["agreed"]) for c in new)
            stretches.append(new)
        agreed = {c["clip"]: c["agreed"] for s in stretches for c in s}
        print("voice", voice)
        good, its, counts = in_tune(stretches), [], []
        for tone in range(4):
            mine, taken, said = [s for s in good if s["tone"] == tone], 0, collections.Counter()
            with concurrent.futures.ThreadPoolExecutor(os.cpu_count()) as e:
                # A few at a time, as cutting takes a while and most are not needed.
                while mine and taken < MOST:
                    some, mine = mine[:8], mine[8:]
                    for s in e.map(lambda s: cut(clips, agreed[s["clip"]], s), some):
                        if s and taken < MOST and said[s["reading"]] < SAME:
                            taken += 1
                            said[s["reading"]] += 1
                            its.append((voice, s))
            counts.append(taken)
        print("  chosen", counts, "" if min(counts) >= LEAST else "too few, left out")
        if min(counts) >= LEAST:
            chosen += its

    def row(chosen):
        voice, s = chosen
        name, path, offset, size, method = find.locate(clips, [s["clip"]])[0]
        assert method == 8
        id = f"{name.rsplit('/', 1)[1][:-4].lstrip('0')}-{s['i']}"
        return [id, voice, s["phrase"], s["readings"], s["at"], *s["cut"], path, find.data_start(path, offset), size, *s["frames"]]

    with concurrent.futures.ThreadPoolExecutor(8) as e, open(OUT, "w") as f:
        for r in e.map(row, chosen):
            f.write("\t".join(map(str, r)) + "\n")


if __name__ == "__main__":
    main()
