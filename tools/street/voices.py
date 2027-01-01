"""voices.py <clips> <models>: finds single syllables of a few voices, to learn the tones by ear, and writes them to voices.tsv.

They are for two exercises. For "Sounds" they have a tone that is easy to hear alone, and a pitch that clearly shows it. For "Words" they
are in words.tsv, which has what a syllable can mean with each of its tones, and the word they are in can be heard too. Some are for both.

A stretch of consecutive clips is from one video. Of its syllables this takes those that
1. two recognisers agree on: the dataset's transcript and the one in cut.py,
2. can be cut out cleanly: where the sound changes from one word to the next, so that a recogniser then hears that syllable and nothing else,
3. have a pitch that their tone may have, compared with the others of the same voice. For Words some are less typical, as in real life.
What is found in each stretch, which takes minutes, is kept in <clips>/syllables/.

What is in voices.tsv already comes first, and is only cut again if it does not pass 2.

<models> holds model.int8.onnx and tokens.txt as for cut.py, and speaker.onnx, which is 3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced
of sherpa-onnx. Needs numpy, sherpa-onnx, ToJyutping, opencc, pyarrow, praat-parselmouth, scikit-learn, torch, torchaudio, requests and ffmpeg."""
import collections, concurrent.futures, difflib, json, math, os, random, re, subprocess, sys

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
    3: [(1144983, 1145045), (955053, 955113), (661317, 661381)],
    4: [(580304, 580375), (561702, 561766), (693300, 693379)],
}
# High, rising and falling. The others are rarely clear without something to compare them with.
EASY = (1, 2, 4)
SURE = 0.7  # of its tone, by the pitch alone
MOST = 16  # syllables of a voice for each of those tones
SAME = 2  # times that a voice says the same syllable, for either exercise
LONGEST = 4  # syllables to hear at once
TRIES = 60  # for one syllable of Words, as most cannot be cut out cleanly
# Where in a row it says if it is for Sounds, and what comes after if it is not for Words.
CLEARLY, NOWHERE = -6, [""] * 5
# Sound bad to somebody who listened.
BAD = {"419790_0-19", "374879_0-21", "14051_2-21"}
ASSETS = os.path.join(find.HERE, "../../app/src/main/assets")
OUT = os.path.join(ASSETS, "voices.tsv")
WORDS = os.path.join(ASSETS, "words.tsv")
# What the pitch is compared with. 5 is not 2: it rises only a little, from as low as 6.
SHAPE = {1: 0, 2: 1, 3: 2, 6: 2, 4: 3, 5: 4}
CLEAR, LESS, OTHER = range(3)
HARD = re.compile("gw|kw|[ptkbdgczsfh]")
HAN = re.compile("[\u3400-\u9fff]")
SPELLING = str.maketrans("系繫渠吾慨哂曬喀架", "係係佢唔嘅晒晒㗎㗎")
# The dictionary has these, but where they were found other words meet, or something else is said.
WRONG = {"月錢", "年前", "道指", "權證", "好清", "反艇"}
# Nobody wants to hear these again and again.
NOT = re.compile("習|近平|政府|共產|中共|黨|特首|林鄭|黃之鋒|示威|暴動|親自部署|導彈|子彈|警|國安|總統|特朗普|拜登|烏克蘭|俄|北京|台灣|大陸|死|殺|強姦|性侵|屌|閪|柒|仆街")
HERTZ = 16000
# Decoders are late by this many samples, at 24 kHz.
DELAY = 1105
to_hk = opencc.OpenCC("s2hk")


def spelled(text):
    return to_hk.convert(text).translate(SPELLING)


def fold(reading):
    """Without the tone. n and l are the same to most, as are ng and nothing."""
    return re.sub("^n(?=[aeiou])", "l", re.sub("^ng", "", reading.rstrip("123456"))) or "ng"


def key(s):
    """The id of a syllable, as in voices.tsv."""
    return f"{s['clip'].rsplit('/', 1)[1][:-4].lstrip('0')}-{s['i']}"


def readings(text):
    return [(r or "").split(" ")[0] for _, r in ToJyutping.get_jyutping_list(text)]


def sound_of(path):
    command = ["ffmpeg", "-nostdin", "-v", "error", "-i", path, "-ar", str(HERTZ), "-ac", "1", "-f", "f32le", "-"]
    return np.frombuffer(subprocess.run(command, capture_output=True, check=True).stdout, np.float32)


class Ear:
    def __init__(self, folder, threads=1):
        import sherpa_onnx

        self.listener = sherpa_onnx.OfflineRecognizer.from_sense_voice(
            model=f"{folder}/model.int8.onnx", tokens=f"{folder}/tokens.txt", language="yue", num_threads=threads)

    def tokens(self, sound, quiet):
        """What is said and when."""
        silence = np.zeros(int(HERTZ * quiet), np.float32)
        s = self.listener.create_stream()
        s.accept_waveform(HERTZ, np.concatenate([silence, sound, silence]))
        self.listener.decode_stream(s)
        return [(spelled(t), at - quiet) for t, at in zip(s.result.tokens, s.result.timestamps)]

    def only(self, sound, reading):
        """Whether it is this syllable, or these with spaces between them, and nothing else."""
        text = "".join(t for t, _ in self.tokens(sound, 1 / 3))
        return [fold(r) for r in readings("".join(HAN.findall(text)))] == [fold(r) for r in reading.split(" ")]

    def clean(self, data, reading):
        """The same for an MP3, which may not end in the hiss of the next word either."""
        x = level.decode(data)
        n = mp3.HERTZ // 100
        power = np.abs(np.fft.rfft(x[: len(x) // n * n].reshape(-1, n) * np.hanning(n), axis=1)) ** 2
        total = power.sum(1) + 1e-12
        db = 10 * np.log10(total)
        on = np.flatnonzero(db > db.max() - 25)
        hiss = np.where(db > db.max() - 20, power[:, 30:].sum(1) / total, 0)[on[0] : on[-1] + 1][-5:].max()
        return hiss < 0.08 and self.only(np.interp(np.arange(0, len(x), mp3.HERTZ / HERTZ), np.arange(len(x)), x).astype(np.float32), reading)


class Models(Ear):
    def __init__(self, folder):
        import sherpa_onnx, torch, torchaudio

        super().__init__(folder, os.cpu_count())
        self.torch, self.torchaudio = torch, torchaudio
        self.speaker = sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=f"{folder}/speaker.onnx", num_threads=os.cpu_count()))
        self.aligner = torchaudio.pipelines.MMS_FA.get_model(with_star=False).eval()
        self.letters = torchaudio.pipelines.MMS_FA.get_dict(star=None)

    def hear(self, sound):
        """What is said and about when: (text, reading or None, seconds, letters)."""
        tokens = self.tokens(sound, 0.25)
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
        """Where each word is: start, end in seconds, and how sure. None if they do not fit in."""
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
            out.append((mine[0].start * step, mine[-1].end * step, float(np.mean([m.score for m in mine]))))
        return out


def loudness(sound, hertz):
    """In dB, every 10 ms."""
    n = hertz // 100
    m = len(sound) // n
    db = 20 * np.log10(np.sqrt((sound[: m * n].reshape(m, n) ** 2).mean(1)) + 1e-5)
    return np.convolve(np.pad(db, 1, "edge"), np.ones(3) / 3, "valid")


def changes(sound):
    """How much the sound differs between the 30 ms before and after each moment, every 5 ms, in 40 bands that are spaced as we hear them."""
    n, hop = 400, 80
    windows = np.lib.stride_tricks.sliding_window_view(np.pad(sound, n // 2), n)[::hop] * np.hanning(n)
    mel = lambda f: 2595 * np.log10(1 + f / 700)
    at, edge = mel(np.fft.rfftfreq(512, 1 / HERTZ)), np.linspace(mel(80), mel(7000), 42)
    low, middle, high = edge[:-2, None], edge[1:-1, None], edge[2:, None]
    bank = np.maximum(0, np.minimum((at - low) / (middle - low), (high - at) / (high - middle)))
    db = 10 * np.log10(np.abs(np.fft.rfft(windows, 512)) ** 2 @ bank.T + 1e-7)
    total = np.cumsum(np.vstack([np.zeros(40), db]), 0)
    out = np.zeros(len(db))
    for t in range(6, len(db) - 6):
        out[t] = np.sqrt((((2 * total[t] - total[t - 6] - total[t + 6]) / 6) ** 2).mean())
    return out


def border(changes, at):
    """The moment of the greatest change near at, in seconds, and how great it is compared with the usual."""
    a, b = max(0, int((at - 0.06) * 200)), min(len(changes), int((at + 0.06) * 200) + 1)
    if b - a < 5:
        return at, 0
    i = a + int(np.argmax(changes[a:b]))
    return i / 200, float(changes[i] / (np.median(changes[changes > 0]) + 1e-9))


def candidates(models, clip, path, said):
    """The syllables of a clip, each cut from one change of the sound to the next, and all that both recognisers agree on."""
    sound = sound_of(path)
    words = models.hear(sound)
    han = [i for i, w in enumerate(words) if w[1]]
    other = readings("".join(HAN.findall(spelled(said))))
    agreed = {}
    for m in difflib.SequenceMatcher(None, [fold(words[i][1]) for i in han], [fold(r) for r in other], autojunk=False).get_matching_blocks():
        for j in range(m.size):
            i = han[m.a + j]
            if m.size > 1 and words[i][1] == other[m.b + j]:
                agreed[i] = dict(i=i, text=words[i][0], reading=words[i][1], at=words[i][2], gap=words[i][2] - (words[i - 1][2] if i else -1))
    # Needs what is around a syllable too, to be sure.
    spans = models.align(sound, words) if agreed else None
    if spans is None:
        return None
    change = changes(sound)
    pitch = parselmouth.Sound(sound.astype(float), HERTZ).to_pitch_ac(time_step=0.01, pitch_floor=60, pitch_ceiling=450)
    found = []
    for i, a in agreed.items():
        start, end, sure = spans[i]
        # A syllable that stops short has no room for its tone.
        if a["reading"][-2] in "ptk" or sure < 0.5:
            continue
        first, one = border(change, start)
        last, two = border(change, min(spans[i + 1][0], end + 0.15) if i + 1 < len(words) else end)
        if not 0.12 <= last - first <= 0.55:
            continue
        inside = (pitch.xs() >= first) & (pitch.xs() < last)
        found.append(dict(a, clip=clip, first=float(first), last=float(last), change=[one, two], sure=sure, pitch=pitch.selected_array["frequency"][inside].tolist()))
    return dict(clip=clip, voice=models.voice(sound).tolist(), found=found, agreed=list(agreed.values()))


def stretch(clips, folder, first, last, models=[]):
    kept = f"{clips}/syllables/{first}.json"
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


def told(clips, folder, voice):
    """All that the voice says in its stretches, without other people, and the middle of its pitch, which differs a little between recordings."""
    from sklearn.cluster import AgglomerativeClustering

    # Some videos are in the dataset twice.
    stretches, seen = [], set()
    for p in VOICES[voice]:
        text = lambda c: "".join(a["text"] for a in c["agreed"])
        new = [c for c in stretch(clips, folder, *p) if text(c) not in seen or len(text(c)) < 5]
        seen.update(map(text, new))
        stretches.append(new)
    every = np.array([c["voice"] for s in stretches for c in s])
    # Whoever talks most.
    group = AgglomerativeClustering(None, metric="cosine", linkage="average", distance_threshold=0.45).fit_predict(every)
    center = every[group == np.bincount(group).argmax()].mean(0)
    for _ in range(4):
        center /= np.linalg.norm(center)
        center = every[every @ center > 0.6].mean(0)
    center /= np.linalg.norm(center)
    out = []
    for s in stretches:
        mine = [c for c in s if np.array(c["voice"]) @ center > 0.6]
        out.append((mine, float(np.median([p for c in mine for f in c["found"] for p in f["pitch"] if p > 0] or [1]))))
    return out


def judged(recordings):
    """The syllables of one voice, and by their pitch alone which tone each is like, and whether it is clear, less typical or like another tone."""
    from sklearn.ensemble import RandomForestClassifier
    from sklearn.model_selection import GroupKFold, cross_val_predict

    rows, shapes = [], []
    for mine, middle in recordings:
        for f in (f for c in mine for f in c["found"]):
            # A soft start, like m or l, may be unclear.
            if (f["change"][0] >= 1.8 or HARD.match(f["reading"])) and (shape := contour(f["pitch"], middle)):
                rows.append(dict(f, middle=middle))
                shapes.append([*shape, shape[4] - shape[0], sum(p > 0 for p in f["pitch"]) / 20])
    tone = np.array([SHAPE[int(r["reading"][-1])] for r in rows])
    # What the others say about each, never having seen its clip.
    forest = RandomForestClassifier(400, min_samples_leaf=3, class_weight="balanced_subsample", n_jobs=os.cpu_count(), random_state=1)
    sure = cross_val_predict(forest, np.array(shapes), tone, groups=[r["clip"] for r in rows], cv=GroupKFold(8), method="predict_proba")
    own, like = sure[np.arange(len(tone)), tone], sure.argmax(1)
    return [dict(r, like=int(l), sure=float(o), kind=CLEAR if l == t else LESS if o > 0.15 else OTHER) for r, t, o, l in zip(rows, tone, own, like)]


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


def sounds(clips, clip, start, end, more, first, last, steps):
    """What the app plays: only the syllable, and the phrase."""
    with open(f"{clips}/{clip.rsplit('/', 1)[1]}", "rb") as f:
        frames = mp3.frames(f.read())[first:last]
    return alone(frames, start, end, steps + more), b"".join(mp3.louder(f, steps) for f in frames)


def well_cut(clips, ear, agreed, s):
    """As cut, if only the syllable is heard then. None if not, as for most."""
    sound = sound_of(f"{clips}/{s['clip'].rsplit('/', 1)[1]}")
    # Cutting takes longer, so this goes first.
    if not ear.only(sound[int(s["first"] * HERTZ) : int(s["last"] * HERTZ)], s["reading"]):
        return None
    c = cut(clips, agreed[s["clip"]], s)
    return c and ear.clean(sounds(clips, s["clip"], *c["cut"], *c["frames"])[0], s["reading"]) and c or None


def present():
    """The rows of voices.tsv."""
    with open(OUT) as f:
        return [line.rstrip("\n").split("\t") for line in f]


def split(text, kept={}):
    """Where each word of a text ends. Dictionary.split does the same."""
    if not kept:
        with open(os.path.join(ASSETS, "dictionary.tsv")) as f:
            kept["words"] = {line.split("\t")[0] for line in f}
        with open(os.path.join(ASSETS, "frequency.tsv")) as f:
            total, *counts = (line.rstrip("\n").split("\t") for line in f)
            kept["share"] = {w: int(n) / int(total[1]) for w, n in counts}
    best, start = [0.0] + [math.inf] * len(text), [0] * (len(text) + 1)
    for a in range(len(text)):
        for b in range(a + 1, min(len(text), a + 8) + 1):
            word = text[a:b]
            if len(word) > 1 and (word not in kept["words"] or word[-1] in "呀㗎喇啦嘅咗" and word != "哎呀"):
                continue
            cost = best[a] - math.log(max(kept["share"].get(word, 0), 2e-4 if len(word) > 1 else 1e-6))
            if cost < best[b]:
                best[b], start[b] = cost, a
    ends = [len(text)]
    while start[ends[-1]] > 0:
        ends.append(start[ends[-1]])
    return ends[::-1]


def word(text, at):
    """First and last syllable, not included, of the word there. If that has only one, the word before is in it too. None if there is none."""
    ends = [0, *split(text)]
    n = next(n for n, e in enumerate(ends) if e > at)
    a, b = ends[n - 1], ends[n]
    if b - a == 1:
        if n == 1:
            return None
        a = ends[n - 2]
    return (a, b) if b - a <= LONGEST else None


def with_word(clips, ear, agreed, s, text, at, start, end, more, first, last, steps):
    """Where its word starts and ends, and how many syllables are before and after it. None if that is not as clean."""
    k = next(k for k, a in enumerate(agreed) if a["i"] == s["i"])
    joined = lambda i: 0 < i < len(agreed) and agreed[i]["i"] == agreed[i - 1]["i"] + 1
    low = high = k
    while joined(low):
        low -= 1
    while joined(high + 1):
        high += 1
    here = word(text, at)
    # The phrase may end within a word.
    if not here or text[slice(*here)] in WRONG or word("".join(a["text"] for a in agreed[low : high + 1]), k - low) != tuple(x + k - at - low for x in here):
        return None
    a, b = (x + k - at for x in here)
    if any(agreed[i]["gap"] > 0.5 for i in range(a + 1, b)):
        return None
    sound = sound_of(f"{clips}/{s['clip'].rsplit('/', 1)[1]}")
    change = changes(sound)
    frame = lambda t: int((t * mp3.HERTZ + DELAY) / mp3.SAMPLES) - first
    near = lambda f: [f, f + 1, f - 1, f + 2, f - 2]
    starts = [start] if a == k else [f for f in near(frame(border(change, agreed[a]["at"])[0])) if 3 <= f < start - 4]
    if b == k + 1:
        ends = [end]
    else:
        after = agreed[b]["at"] if joined(b) else len(sound) / HERTZ
        until = border(change, after)[0] if after - agreed[b - 1]["at"] < 0.5 else agreed[b - 1]["at"] + 0.45
        ends = [f for f in near(frame(until)) if end + 4 < f < last - first]
    reading = " ".join(x["reading"] for x in agreed[a:b])
    for f, t in sorted(((f, t) for f in starts for t in ends), key=lambda p: starts.index(p[0]) + ends.index(p[1])):
        all_of_it = sounds(clips, s["clip"], f, t, more, first, last, steps)[0]
        if np.abs(level.decode(all_of_it)).max() < 1 and ear.clean(all_of_it, reading):
            return f, t, k - a, b - k - 1
    return None


def choose(clips, folder, voice):
    """Rows of voices.tsv but for where the recording is, in place of which there is its clip."""
    recordings, ear = told(clips, folder, voice), Ear(folder)
    agreed = {c["clip"]: c["agreed"] for mine, _ in recordings for c in mine}
    old = {r[0]: r for r in present() if int(r[1]) == voice}
    with open(WORDS) as f:
        words = {tuple(line.split("\t")[:2]) for line in f}
    rows = [r for r in judged(recordings) if r["kind"] != OTHER and key(r) not in BAD]
    random.Random(1).shuffle(rows)
    rows.sort(key=lambda r: key(r) not in old)
    made, out, n, tries = {}, {}, collections.Counter(), collections.Counter()

    def make(s):
        k = key(s)
        if k not in made:
            r = old.get(k)
            if r and ear.clean(sounds(clips, s["clip"], *map(int, r[5:8] + r[11:14]))[0], s["reading"]):
                made[k] = [k, voice, *r[2:8], s["clip"], *r[11:14]]
            else:
                c = well_cut(clips, ear, agreed, s)
                made[k] = c and [k, voice, c["phrase"], c["readings"], c["at"], *c["cut"], s["clip"], *c["frames"]]
        return made[k]

    def add(s, row, exercise):
        k = key(s)
        out.setdefault(k, [*row, 0, *NOWHERE])
        n[exercise, s["reading"]] += 1
        return out[k]

    for s in rows:
        tone = int(s["reading"][-1])
        if tone in EASY and s["kind"] == CLEAR and s["sure"] > SURE and n[tone] < MOST and n["sound", s["reading"]] < SAME and (row := make(s)):
            add(s, row, "sound")[CLEARLY] = 1
            n[tone] += 1
    for s in rows:
        if (s["reading"], s["text"]) in words and n["word", s["reading"]] < SAME and tries[s["reading"]] < TRIES:
            tries[s["reading"]] += 1
            if (row := make(s)) and (found := with_word(clips, ear, agreed[s["clip"]], s, row[2], *map(int, row[4:8] + row[9:12]))):
                add(s, row, "word")[-5:-1] = found
    told_apart = sum(r[-5:] != NOWHERE for r in out.values())
    return list(out.values()), f"voice {voice}: {len(out.keys() & old.keys())} of {len(old)} stay, sounds {[n[t] for t in EASY]}, words {told_apart}"


def meanings(rows):
    """Adds what each word means, for those of more than one syllable: as before, or else the first meaning of the dictionary, to be proofread."""
    inside = lambda r: r[2][int(r[4]) - int(r[-3]) : int(r[4]) + int(r[-2]) + 1]
    known = {inside(r): r[-1] for r in present() if len(r) == 20 and r[-1]}
    found = {}
    with open(os.path.join(ASSETS, "dictionary.tsv")) as f:
        for line in f:
            text, reading, all_of_them = line.rstrip("\n").split("\t")
            first = re.sub(r"\s*\([^)]*\)\s*", " ", all_of_them).split("/")[0].split(";")[0].strip()
            found.setdefault(text, {}).setdefault(reading, first or all_of_them)
    for r in rows:
        if r[-5:] != NOWHERE:
            text, at = inside(r), int(r[4])
            ends = [0, *split(r[2])]
            if not any(a == at and a + 1 in ends for a in ends):
                its = found[text]
                reading = " ".join(r[3].split(" ")[at - int(r[-3]) : at + int(r[-2]) + 1])
                r[-1] = known.get(text) or its.get(reading) or next(iter(its.values()))
    return rows


def main():
    clips, folder = sys.argv[1:]
    for p in sum(VOICES.values(), []):
        stretch(clips, folder, *p)
    with concurrent.futures.ProcessPoolExecutor(os.cpu_count()) as e:
        chosen = []
        for its, about in e.map(choose, *zip(*((clips, folder, v) for v in VOICES))):
            print(about, flush=True)
            chosen += its
    # To tell the tones of a syllable apart, there has to be something for two of them.
    tones = collections.defaultdict(set)
    reading = lambda r: r[3].split(" ")[int(r[4])]
    for r in chosen:
        if r[-5:] != NOWHERE:
            tones[reading(r)[:-1]].add(reading(r))
    chosen = [r if len(tones[reading(r)[:-1]]) > 1 else [*r[:-5], *NOWHERE] for r in chosen]
    chosen = [r for r in chosen if r[CLEARLY] or r[-5:] != NOWHERE]
    print(f"{len(chosen)} in all, words {sum(r[-5:] != NOWHERE for r in chosen)} of {sum(len(t) > 1 for t in tones.values())} syllables")

    def row(r):
        name, path, offset, size, method = find.locate(clips, [r[8]])[0]
        assert method == 8
        return [*r[:8], path, find.data_start(path, offset), size, *r[9:]]

    with concurrent.futures.ThreadPoolExecutor(8) as e:
        rows = meanings(list(e.map(row, chosen)))
    with open(OUT, "w") as f:
        for r in rows:
            f.write("\t".join(map(str, r)) + "\n")


if __name__ == "__main__":
    main()
