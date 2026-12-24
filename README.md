# Canto

Cantonese flashcards for Mandarin speakers. Android 16 or later.

Spaced repetition with a tick and a cross, 866 cards ranked by how common they are in Hong Kong speech
with current slang mixed in, and the phone's own voices. Tap a panel to hear it.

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

HKCanCor (CC BY) and [words.hk](https://words.hk) for word frequency,
[LXGW WenKai TC](https://github.com/lxgw/LxgwWenkaiTC) (OFL) for the Kai font.
