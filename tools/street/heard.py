"""heard.py <clips>: counts which tones each syllable has in what people say, and writes those to shared/.../Heard.kt.

Goes by the transcripts of the dataset, and by our own cards and words.tsv. What is said less than once in RARE syllables is left out.
Needs what voices.py does."""
import collections, concurrent.futures, os, re, sys, textwrap

import pyarrow.parquet as pq

import find, voices

RARE = 500_000
# Only ever 唔 for a hum.
NOT = {"m1"}
ROWS = 60_000  # of each table
OUT = os.path.join(find.HERE, "../../shared/src/commonMain/kotlin/dev/canto/Heard.kt")
SYLLABLE = re.compile("[a-z]+[1-6]")


def count(table):
    texts = pq.read_table(table, columns=["text"]).slice(0, ROWS)["text"].to_pylist()
    runs = collections.Counter(run for t in texts for run in re.findall(voices.HAN.pattern + "+", voices.spelled(t)))
    said = collections.Counter()
    for run, n in runs.items():
        for character, reading in zip(run, voices.readings(run)):
            if SYLLABLE.fullmatch(reading):
                said[reading, character] += n
    return said


def main():
    tables = list(find.tables(sys.argv[1]))
    said = collections.Counter()
    with concurrent.futures.ProcessPoolExecutor(2) as e:
        for some in e.map(count, tables):
            said += some
    total = sum(said.values())
    often = collections.Counter()
    for (reading, _), n in said.items():
        often[reading] += n
    tones = collections.defaultdict(set)
    for reading, n in often.items():
        if n * RARE >= total and reading not in NOT:
            tones[reading[:-1]].add(reading[-1])
    for name, column in (("deck.tsv", 6), ("words.tsv", 0)):
        with open(os.path.join(voices.ASSETS, name)) as f:
            for line in f:
                for reading in SYLLABLE.findall(line.split("\t")[column]):
                    tones[reading[:-1]].add(reading[-1])
    print(f"{total} syllables, {len(tones)} without their tone, by how many tones:", sorted(collections.Counter(map(len, tones.values())).items()))
    lines = textwrap.wrap(" ".join(base + "".join(sorted(tones[base])) for base in sorted(tones)), 150)
    with open(OUT, "w") as f:
        f.write(f'''package dev.canto

/** Which tones a syllable has in what people say, so that nobody has to choose from others. tools/street/heard.py counts them. */
internal object Heard {{
    private const val ALL = """
{chr(10).join(lines)}
"""

    private val tones = ALL.split(' ', '\\n').filter {{ it.isNotEmpty() }}.associate {{ it.trimEnd(Char::isDigit) to it.filter(Char::isDigit).map(Char::digitToInt).toSet() }}

    /** Of a syllable without its tone. */
    fun tones(base: String): Set<Int> = tones[base].orEmpty()
}}
''')


if __name__ == "__main__":
    main()
