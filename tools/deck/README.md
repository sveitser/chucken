# How the deck was made

A record, not a build step: `app/src/main/assets/deck.tsv` is the source now and has been corrected by hand since.
Running `build.py` again would renumber the `p…` ids, and progress is stored under them.

Words, from this folder: `freq.py` counts words in HKCanCor, `deck.py` and `val.py` check the readings in `deck.txt`, `deck2.txt`,
`slang.txt` and `all.txt` against ToJyutping, and `mk2.py` ranks them and writes the first deck, kept as `sent/old.tsv`.
`dict/` needs `wordcount.json` and `wordslist.json` from words.hk.

Sentences, from `sent/`: `pull.py <dataset> <columns> <out> <files>` downloads a Hugging Face dataset, `cnt.py` counts clauses in the forum
corpus (`forum.jl`, from `raptorkwok/cantonese_sentences`), `utt.py` counts utterances in HKCanCor and CantoMap, and `cand.py` ranks the
candidates, with Tatoeba's `yue` sentences and `whk.jl` from words.hk. The chosen ones, translated, are in `s.txt` and `slang2.txt`.
`python sent/build.py`, from this folder, adds readings and merges everything into `sent/deck.tsv`.

Needs `pycantonese`, `ToJyutping`, `pypinyin`, `jieba`, `opencc`, `pyarrow` and `requests`.

The Mandarin side uses the word it shares with the Cantonese wherever that is also normal Mandarin with the same meaning
(分别 for 分別, not 区别), since shared characters are easier to remember.
