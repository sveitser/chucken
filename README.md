# Canto

Cantonese flashcards for Mandarin speakers. Android 16 or later.

Spaced repetition with a tick and a cross, and sentences overheard in Hong Kong videos, swearing included,
from easy to hard. You can add your own cards. Tap a panel to hear it, hold it to copy.
Once the answer shows, tapping a Cantonese character lists the words of the sentence with their meanings, and opens one in Pleco if that is installed.
The recordings are not part of the app. A button fetches them from the dataset below; until then the phone's Cantonese voice speaks.
Characters are coloured by tone, much as Pleco colours Cantonese, unless you turn that off.
The app's colours are neon, the phone's own, or those of Catppuccin, Rosé Pine, Gruvbox or Solarized, each light and dark.
The interface is in English, simplified or traditional Chinese, and the meaning in English, Mandarin or both.
On the road plays card after card with the phone locked: Cantonese, Mandarin and English, those you tick, in the order you drag them into.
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
`sources.tsv` next to it says where the app finds each recording and how to cut it.
[tools/street](tools/street/README.md) finds the sentences and makes both files. `tools/frequency.py`
counts the words of HKCanCor for the vocabulary estimate. `tools/dictionary.py` makes the dictionary; `tools/words.tsv` holds our corrections to it. `tools/font.py` cuts the Kai font down to common characters and those of the deck, so run it again after adding cards.

## Credits

[YouTube-Cantonese-Emilia](https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia) for the sentences and their audio,
the [Hong Kong Cantonese Corpus](https://github.com/fcbond/hkcancor) (CC BY, Luke Kang Kwong) for word frequency,
[CC-Canto](https://cccanto.org) (CC BY-SA 3.0, Pleco) and [CC-CEDICT](https://cc-cedict.org) (CC BY-SA 4.0, MDBG) for the dictionary,
whose combined file `dictionary.tsv` is under CC BY-SA 4.0 too, [LXGW WenKai TC](https://github.com/lxgw/LxgwWenkaiTC) (OFL) for the Kai font,
and [Catppuccin](https://github.com/catppuccin/palette), [Rosé Pine](https://github.com/rose-pine/palette), [Gruvbox](https://github.com/morhetz/gruvbox) and [Solarized](https://github.com/altercation/solarized) (all MIT) for their palettes.
