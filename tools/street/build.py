"""build.py <clips> <cut>: add the cards of cards.txt that are new to the deck, sort it from easy to hard, and note in sources.tsv
where the app finds each clip: zip, start, size, first and last frame, steps of volume. Needs pypinyin, jieba and what pool.py needs.

Cards already in the deck, by their Cantonese, keep their text, so it can run again for new ones."""
import concurrent.futures, json, os, sys

import pyarrow.parquet as pq

import find
import pool
from readings import jyutping, pinyin, traditional

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "../../app/src/main/assets")


def names(clips, chosen):
    """The dataset's full names of clips."""
    for path in find.tables(clips):
        for name in pq.ParquetFile(path).read(columns=["audio_filename"])["audio_filename"].to_pylist():
            clip = name.rsplit("/", 1)[1][:-4].lstrip("0")
            if clip in chosen:
                yield name, clip


def main():
    clips, out = sys.argv[1:3]
    deck, sources = f"{ASSETS}/deck.tsv", f"{ASSETS}/sources.tsv"
    head, *rows = [l.rstrip("\n").split("\t") for l in open(deck)]
    ids = {r[5]: r[0] for r in rows}
    n = max(int(r[0][1:]) for r in rows)
    cards = [l.rstrip("\n").split("|") for l in open(f"{HERE}/cards.txt")]
    for clip, cantonese, english, simplified, note in cards:
        if cantonese not in ids:
            n += 1
            ids[cantonese] = f"y{n}"
            rows.append([f"y{n}", english, simplified, traditional(simplified), pinyin(simplified), cantonese, jyutping(cantonese), note, ""])
            print(*rows[-1][:1], cantonese, "|", rows[-1][6], "\n    ", rows[-1][3], "|", rows[-1][4])

    cuts = {r["clip"].lstrip("0"): r for r in json.load(open(f"{out}/report.json"))}
    level = {c[1]: pool.difficulty(c[1], cuts[c[0]]["seconds"]) for c in cards if c[0] in cuts}
    # Easiest first. A card not cut this time keeps its place at the front.
    rows.sort(key=lambda r: level.get(r[5], 0))
    with open(deck, "w") as f:
        f.writelines("\t".join(r) + "\n" for r in [head, *rows])

    known = dict(l.split("\t", 1) for l in open(sources)) if os.path.exists(sources) else {}
    card_of = {c[0]: ids[c[1]] for c in cards if c[0] in cuts}
    # Where a clip is never changes, only how it is cut.
    for clip, card in list(card_of.items()):
        if card in known:
            where = known[card].split("\t")[:3]
            known[card] = "\t".join(map(str, (*where, cuts[clip]["first"], cuts[clip]["last"], cuts[clip]["steps"]))) + "\n"
            del card_of[clip]
    full = dict(names(clips, card_of))

    def source(where):
        name, path, offset, size, method = where
        assert method == 8, name
        cut = cuts[full[name]]
        return card_of[full[name]], "\t".join(map(str, (path, find.data_start(path, offset), size, cut["first"], cut["last"], cut["steps"]))) + "\n"

    with concurrent.futures.ThreadPoolExecutor(4) as e:
        known.update(e.map(source, find.locate(clips, full)))
    with open(sources, "w") as f:
        f.writelines(f"{r[0]}\t{known[r[0]]}" for r in rows)


if __name__ == "__main__":
    main()
