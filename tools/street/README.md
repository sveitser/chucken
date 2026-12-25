# Overheard sentences

The `y…` cards are short cuts of Hong Kong videos, from `Scicom-intl/YouTube-Cantonese-Emilia` on Hugging Face. They have a real person and no
voice model, and the app teaches them before other new cards.

1. `find.py clips '仆街|埋單' 100` downloads clips by transcript. The transcripts are poor: before using one, compare it with what
   the recogniser in `cut.py` hears, and skip the clip where a word that matters differs.
2. Add the good ones to `cards.txt`: clip, Cantonese, English, simplified Mandarin, note. The Cantonese is what is said, in the deck's spelling.
   It can be part of the clip. If `cut.py` reports a loud edge, the cut is inside running speech, so take in the words before or after.
3. `cut.py clips asr cut` cuts each clip to its card, listens again and lists the worst matches first (`asr/` as in
   [tools/voice](../voice/README.md)). Much of what differs is only spelling.
4. `build.py cut` adds the cards that are not in the deck yet, with readings and audio. Proofread those; later corrections go in `deck.tsv`.

`find.py clips` without a pattern downloads the clips of `cards.txt` again.
