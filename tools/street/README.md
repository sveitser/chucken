# Overheard sentences

The `y…` cards are short cuts of Hong Kong videos, from `Scicom-intl/YouTube-Cantonese-Emilia` on Hugging Face. They are the whole deck.

`pool.py clips asr 7000` lists clips that two recognisers agree on in `pool.tsv`, easiest first: common words, short, slowly spoken. It stays out of git, being thousands of transcripts that are not ours.
Pick new cards from there, or look for a topic:

1. `find.py clips '仆街|埋單' 100` downloads clips by transcript. The transcripts are poor: before using one, compare it with what
   the recogniser in `cut.py` hears, and skip the clip where a word that matters differs.
2. Add the good ones to `cards.txt`: clip, Cantonese, English, simplified Mandarin, note. The Cantonese is what is said, in the deck's spelling.
   It can be part of the clip. If `cut.py` reports a loud edge, the cut is inside running speech, so take in the words before or after.
3. `cut.py clips asr cut` cuts each clip to its card, listens again and lists the worst matches first (`asr/` holds
   `model.int8.onnx` and `tokens.txt` of `csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17`). Much of what differs is only spelling. It never writes 喎. A word that
   comes back different and also makes sense needs somebody to listen: 抵 went in as 大 that way. `doubt.py asr cut` listens five ways
   and lists those words. Correct the card where the new word is clearly right, and drop the card where it is not clear.
4. `build.py clips cut` adds the cards that are not in the deck yet, with readings, sorts the deck from easy to hard, and writes to `sources.tsv`
   where the app finds each clip and how to cut it. Proofread the new cards and give them their topics
   in `deck.tsv`, where later corrections go too.
5. `level.py leveled ../../app/src/main/assets/sources.tsv` makes them all as loud, which cutting alone cannot do for a quiet clip with a loud
   peak. The apps do this when they play a clip, so nobody has to fetch it again. Always run it after `build.py`, which leaves it out.

`voices.py clips models` makes `voices.tsv`, the single syllables for practising tones. They are from the same videos, but each voice from
a few long stretches of one person talking. They are cut where the sound changes from one word to the next, and about one in five then sounds like
that syllable and nothing else. 
It takes two kinds. For "Sounds", those whose pitch alone clearly tells the tone, which only tones 1, 2 and 4 do often enough. For "Words", any tone, however it was
said, of the syllables in `words.tsv`, which has a word for each tone that a syllable can have. Of those it also finds the whole word, and for one of a single syllable the word before too. How the app cuts them is in `Snippet.kt`. Progress goes by their ids, so a new run keeps what it can. Listen to some of each voice.
The first time a word is there, its meaning is the first of the dictionary, which is often a strange one, so proofread the last column.

`heard.py clips` counts in the transcripts which tones each syllable has at all. "Sentences" only offers those.

`tonemap.py clips models out` makes a page that draws the pitch of them all, and of some that the app does not have, and plays them.
`tonepairs.py clips models out` adds all syllables that are next to each other.

## What the pitch tells

Measured on 28 to 128 minutes of each of four voices, where the tone comes from the word and not from the pitch:

- One syllable, even of a voice that you know, often does not tell its tone. By pitch alone a program finds 40% of the six tones, 17% being chance.
- Its neighbours help a little to name it: 47% with both of them, 53% if it is also known what they are.
- They help a lot to hear which of two is higher. With 50% being chance, this often the first is above the second side by side, and in brackets
  at different moments:

  | | | |
  |---|---|---|
  | 1 above 5: 99% (79%) | 3 above 4: 91% (81%) | 2 above 6: 79% (64%) |
  | 1 above 6: 99% (84%) | 2 above 4: 88% (79%) | 5 above 4: 77% (75%) |
  | 1 above 4: 96% (93%) | 3 above 5: 86% (59%) | 5 above 6: 66% (57%) |
  | 1 above 2: 95% (73%) | 3 above 6: 85% (65%) | 2 above 5: 60% (57%) |
  | 1 above 3: 92% (73%) | 6 above 4: 84% (69%) | 2 above 3: 53% (49%) |

- Tone 4 is the lowest. It does not always fall.
- Tone 5 starts as low as 6 and rises only a little, in one voice hardly at all. Few are clear alone.

No audio goes into this repository. The app fetches the original clips and cuts them itself, between MP3 frames and without decoding,
the way `mp3.py` does here. The dataset's version is pinned in `find.py` and `Recordings.kt`; change both together.

The Mandarin uses the word it shares with the Cantonese wherever that is also normal Mandarin with the same meaning, since shared
characters are easier to remember.

`find.py clips` without a pattern downloads the clips of `cards.txt` again.
