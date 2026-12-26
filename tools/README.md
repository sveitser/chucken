# Tools

They make the files in `app/src/main/assets`, which both apps use.

- `deck.tsv`: the cards in teaching order. Progress is stored under `id`, so never change or reuse one.
  `topics` has any number of the names in `Topic.kt`, with spaces between them.
- `sources.tsv`: where each recording is and how to cut it. [street](street/README.md) makes it and the deck.
- `dictionary.tsv`: from `dictionary.py`, with our corrections in `words.tsv`.
- `frequency.tsv`: from `frequency.py`, for the vocabulary estimate.

`font.py` cuts the Kai font down to the characters in use. Run it again after adding cards.
`screens.py` puts screenshots side by side. `gradle recordRoborazziDebug` makes them in `app/build/screens`.
`signing-key.sh` makes the key for the releases, keeps it in `pass` and gives it to GitHub.
