# Canto

Cantonese flashcards for Mandarin speakers. Android 16 or later.

Spaced repetition with a tick and a cross, and a hundred sentences overheard in Hong Kong videos, swearing included,
each with its recording. You can add your own cards. Tap a panel to hear it, hold it to copy.
On the road plays card after card with the phone locked: Cantonese, Mandarin or both, in the order you choose.
The flag reports a bad card, and then you can tap what is wrong on it, down to one character. The crossed circle removes a card, until you put it back under Cards; Settings exports the reports and keeps a backup file.

## Build

```sh
nix develop
gradle installDebug
gradle testDebugUnitTest
gradle recordRoborazziDebug   # screenshots in app/build/screens
```

`gradle assembleRelease` signs with `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)
if present, otherwise with the debug key.

## Deck

`app/src/main/assets/deck.tsv`, in teaching order. Progress is stored under the `id` column, so never change or reuse one.
[tools/street](tools/street/README.md) finds the sentences and makes the cards and their audio. `tools/frequency.py`
counts the words of HKCanCor for the vocabulary estimate.

## Credits

[YouTube-Cantonese-Emilia](https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia) for the sentences and their audio,
HKCanCor for word frequency, and [LXGW WenKai TC](https://github.com/lxgw/LxgwWenkaiTC) (OFL) for the Kai font.
