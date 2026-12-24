# Canto

Cantonese flashcards for Mandarin speakers. Android 16 or later.

Spaced repetition with a tick and a cross, 1,185 sentences, words and slang ranked by how much Hong Kong uses them,
and the phone's own voices. Tap a panel to hear it.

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

## Credits

HKCanCor, CantoMap, [words.hk](https://words.hk), [Tatoeba](https://tatoeba.org) (CC BY) and the
[cantonese_sentences](https://huggingface.co/datasets/raptorkwok/cantonese_sentences) forum corpus for sentences and frequency,
[LXGW WenKai TC](https://github.com/lxgw/LxgwWenkaiTC) (OFL) for the Kai font.
