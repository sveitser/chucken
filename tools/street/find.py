"""find.py <clips> [regex] [count]: download recordings whose transcript matches, or without a regex the ones in cards.txt.

Clips sit in zips of many gigabytes, so this reads their directories and then single clips by range request.
The transcripts come from a speech recogniser and are often wrong. They are in simplified characters;
the regex may be in either. Needs requests, pyarrow and opencc."""
import concurrent.futures, io, json, os, random, re, struct, sys, time, zipfile, zlib

import opencc
import pyarrow.parquet as pq
import requests

HERE = os.path.dirname(os.path.abspath(__file__))
SET = "Scicom-intl/YouTube-Cantonese-Emilia"
FILES = f"https://huggingface.co/datasets/{SET}/resolve/main/"
SECONDS = (3, 8)


def ranged(session, path, first, last):
    for attempt in range(5):
        r = session.get(FILES + path, headers={"Range": f"bytes={first}-{last}"}, timeout=120)
        if r.status_code == 206:
            return r.content
        time.sleep(3 * (attempt + 1))
    raise IOError(f"{path}: {r.status_code}")


class Remote(io.RawIOBase):
    def __init__(self, path, size):
        self.path, self.size, self.at, self.session = path, size, 0, requests.Session()

    def seekable(self):
        return True

    def readable(self):
        return True

    def tell(self):
        return self.at

    def seek(self, to, whence=0):
        self.at = to + (0, self.at, self.size)[whence]
        return self.at

    def readinto(self, b):
        if self.at >= self.size or not len(b):
            return 0
        got = ranged(self.session, self.path, self.at, min(self.size, self.at + len(b)) - 1)
        b[: len(got)] = got
        self.at += len(got)
        return len(got)


def tree():
    return [f for f in requests.get(f"https://huggingface.co/api/datasets/{SET}/tree/main?recursive=true&limit=1000", timeout=60).json() if f["type"] == "file"]


def tables(clips):
    """Paths of the tables that list every clip, downloaded once into <clips>."""
    os.makedirs(clips, exist_ok=True)
    for f in tree():
        if re.fullmatch(r"data/.*\.parquet", f["path"]):
            local = os.path.join(clips, os.path.basename(f["path"]))
            if not os.path.exists(local):
                with open(local, "wb") as out:
                    out.write(requests.get(FILES + f["path"], timeout=600).content)
            yield local


def download(clips, want):
    """Saves the clips named in want, and yields the ones that worked."""
    def locate(f):
        try:
            z = zipfile.ZipFile(io.BufferedReader(Remote(f["path"], f["size"]), 1 << 20))
        except Exception as e:
            print(f["path"], e, file=sys.stderr)
            return []
        return [(f["path"], i.filename, i.header_offset, i.compress_size, i.compress_type) for i in z.infolist() if i.filename in want]

    def fetch(where):
        path, name, offset, size, method = where
        target = f"{clips}/{name.rsplit('/', 1)[1]}"
        if os.path.exists(target):
            return name
        # The local header repeats the name and may have an extra field, both of unknown length until read.
        try:
            raw = ranged(requests.Session(), path, offset, offset + size + 1100)
        except IOError as e:
            print(name, e, file=sys.stderr)
            return None
        name_length, extra = struct.unpack("<HH", raw[26:30])
        data = raw[30 + name_length + extra :][:size]
        with open(target, "wb") as out:
            out.write(zlib.decompress(data, -15) if method == 8 else data)
        return name

    zips = [f for f in tree() if f["path"].endswith(".zip") and f["path"].startswith("output-audio-") and "trim" not in f["path"]]
    with concurrent.futures.ThreadPoolExecutor(6) as e:
        found = [w for ws in e.map(locate, zips) for w in ws]
        yield from filter(None, e.map(fetch, found))


def main():
    clips = sys.argv[1]
    chosen = {l.split("|")[0].zfill(12) for l in open(f"{HERE}/cards.txt")}
    pattern = re.compile(opencc.OpenCC("t2s").convert(sys.argv[2])) if len(sys.argv) > 2 else None
    want = {}
    for local in tables(clips):
        for batch in pq.ParquetFile(local).iter_batches(columns=["audio_filename", "text", "start", "end"]):
            for name, text, start, end in zip(*(c.to_pylist() for c in batch.columns)):
                clip = name.rsplit("/", 1)[1][:-4]
                if clip in chosen if pattern is None else clip not in chosen and SECONDS[0] <= end - start <= SECONDS[1] and pattern.search(text):
                    want[name] = (clip, text)
    if len(sys.argv) > 3:
        want = {n: want[n] for n in random.sample(sorted(want), min(len(want), int(sys.argv[3])))}

    found = 0
    for name in download(clips, want):
        found += 1
        print("|".join(want[name]))
    print(f"{found} of {len(want)} clips", file=sys.stderr)


if __name__ == "__main__":
    main()
