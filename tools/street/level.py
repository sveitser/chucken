"""level.py <clips> <sources.tsv>: makes all clips about as loud, -17 LUFS, and writes how to the last two columns of sources.tsv.

Most quiet clips have a few loud peaks, which leave no room to make all of it louder. So these get turned down for a moment: `boost` is
how much louder the clip gets, and `dips` are the frames with the peaks and how much less louder they get, in steps of 1.5 dB.
In between it changes by one step a frame at most, which cannot be heard as a change. <clips> has the clips as they are cut, id.mp3,
which are fetched from the dataset if they are not there. Needs numpy and ffmpeg."""
import concurrent.futures, os, re, subprocess, sys, urllib.request, zlib

import numpy as np

import mp3

TARGET = -17
CEILING = -1
# Not louder than this by, or with a peak lower by, so that a clip of noise stays one and speech keeps its shape.
MOST, DEEPEST = 6, 7
STEP = 1.505
FILES = "https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia/resolve/085f1b282aa046b904851bf02c7c95d0e7a8d6d2/"


def fetch(row, path):
    start, size = int(row[2]), int(row[3])
    request = urllib.request.Request(FILES + row[1], headers={"Range": f"bytes={start}-{start + size - 1}"})
    packed = urllib.request.urlopen(request, timeout=60).read()
    with open(path, "wb") as f:
        f.write(mp3.cut(zlib.decompress(packed, -15), *map(int, row[4:7])))


def decode(data):
    command = ["ffmpeg", "-v", "error", "-f", "mp3", "-i", "-", "-f", "f32le", "-ac", "1", "-"]
    return np.frombuffer(subprocess.run(command, input=data, capture_output=True, check=True).stdout, np.float32)


def loudness(sound):
    command = ["ffmpeg", "-hide_banner", "-f", "f32le", "-ar", str(mp3.HERTZ), "-ac", "1", "-i", "pipe:0", "-af", "ebur128", "-f", "null", "-"]
    said = subprocess.run(command, input=sound.tobytes(), capture_output=True, check=True).stderr.decode()
    return float(re.findall(r"I:\s+(-?[\d.]+) LUFS", said)[-1])


def peaks(sound):
    """The highest sample in each frame, in dB."""
    whole = np.abs(np.append(sound, np.zeros(-len(sound) % mp3.SAMPLES, np.float32))).reshape(-1, mp3.SAMPLES).max(1)
    return 20 * np.log10(whole + 1e-9)


def shape(count, boost, dips):
    """The steps for each frame. Clip.kt does the same."""
    return [boost - max([0, *(depth - abs(i - at) for at, depth in dips.items())]) for i in range(count)]


def dips_of(frames, boost):
    """Where to turn it down so that no peak is over the ceiling, or None if that takes too much."""
    dips = {}
    for _ in range(40):
        over = peaks(decode(b"".join(map(mp3.louder, frames, shape(len(frames), boost, dips))))) - CEILING
        if over.max() <= 0:
            # Only those that the ramps of others do not cover.
            return {at: d for at, d in dips.items() if all(o == at or e - abs(o - at) < d for o, e in dips.items())}
        now = shape(len(frames), boost, dips)
        for t in np.nonzero(over > 0)[0]:
            # A frame is heard one to two frames later. The one in the middle does the most.
            for at in (t - 1, t - 2) if over[t] > STEP else (t - 1,):
                at = min(max(int(at), 0), len(frames) - 1)
                dips[at] = max(dips.get(at, 0), boost - now[at] + 1)
        if max(dips.values()) > DEEPEST:
            return None
    return None


def level(path):
    with open(path, "rb") as f:
        frames = mp3.frames(f.read())
    sound = decode(b"".join(frames))
    was = loudness(sound)
    if was > TARGET + STEP / 2:
        less = round((TARGET - was) / STEP)
        return was, less, {}, was + less * STEP
    best = (abs(was - TARGET), 0, {}, was)
    for boost in range(1, MOST + 1):
        if best[3] >= TARGET - STEP / 2:
            break
        dips = dips_of(frames, boost)
        if dips is None:
            break
        got = loudness(decode(b"".join(map(mp3.louder, frames, shape(len(frames), boost, dips)))))
        if abs(got - TARGET) < best[0]:
            best = (abs(got - TARGET), boost, dips, got)
    return was, *best[1:]


def main():
    clips, table = sys.argv[1:]
    with open(table) as f:
        rows = [l.rstrip("\n").split("\t")[:7] for l in f]
    os.makedirs(clips, exist_ok=True)

    def one(row):
        path = f"{clips}/{row[0]}.mp3"
        if not os.path.exists(path):
            fetch(row, path)
        return level(path)

    with concurrent.futures.ThreadPoolExecutor(os.cpu_count()) as e:
        found = list(e.map(one, rows))
    with open(table, "w") as f:
        for row, (_, boost, dips, _) in zip(rows, found):
            f.write("\t".join([*row, str(boost), ",".join(f"{at}:{d}" for at, d in sorted(dips.items()))]) + "\n")
    for name, i in ("before", 0), ("after", 3):
        print(name, "LUFS, lowest, 5%, half, 95%, highest:", *np.percentile([x[i] for x in found], [0, 5, 50, 95, 100]).round(1))


if __name__ == "__main__":
    main()
