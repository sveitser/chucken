# Canto

Cantonese flashcards for Mandarin speakers. Android 16 or later.

Spaced repetition with a tick and a cross, 1,285 sentences, words and slang ranked by how much Hong Kong uses them,
and Cantonese recordings: real people where there is one, a Hong Kong voice model for the rest. Tap a panel to hear it, hold it to copy.
A hundred sentences are overheard, swearing included, and come up first.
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
Its audio is in `app/src/main/assets/voice`; [tools/voice](tools/voice/README.md) makes it,
and [tools/street](tools/street/README.md) the overheard `y…` cards.

## Credits

HKCanCor, CantoMap, [words.hk](https://words.hk), [Tatoeba](https://tatoeba.org) (CC BY) and the
[cantonese_sentences](https://huggingface.co/datasets/raptorkwok/cantonese_sentences) forum corpus for sentences and frequency,
[LXGW WenKai TC](https://github.com/lxgw/LxgwWenkaiTC) (OFL) for the Kai font,
[hk-cantonese-cc0](https://huggingface.co/jmtl/hk-cantonese-cc0-qwen3-tts) (Apache 2.0) for the model's voice,
[YouTube-Cantonese-Emilia](https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia),
[youtube_caption_yue](https://huggingface.co/datasets/ming030890/youtube_caption_yue) and
[Common Voice](https://commonvoice.mozilla.org) (CC0) for the people's.
