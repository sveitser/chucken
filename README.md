# Chucken

Cantonese flashcards for Mandarin speakers. Android 16 or iOS 26, or later.

Chicken + duck, after 雞同鴨講 `gai1 tung4 aap3 gong2`, "a chicken talking to a duck": two people talking and neither understanding the other.

<p>
  <img src="design/screens/home.png" width="24%" alt="Home page: 18 cards left today">
  <img src="design/screens/back.png" width="24%" alt="A card with its meaning in English and Mandarin">
  <img src="design/screens/road.png" width="24%" alt="On the road, playing cards one after another">
  <img src="design/screens/stats-dark.png" width="24%" alt="Statistics in the dark, with the estimated vocabulary">
</p>

Get the APK from the [releases](https://github.com/sveitser/chucken/releases).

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
gradle testDebugUnitTest :shared:jvmTest
gradle recordRoborazziDebug   # screenshots in app/build/screens
```

`gradle assembleRelease` signs with `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)
if present, otherwise with the debug key.

To release, raise `versionName` and `versionCode`, describe the version in `CHANGELOG.md`, and run the Release workflow on GitHub.
It needs the key as two secrets:

```sh
base64 < canto-release.jks | gh secret set KEYSTORE_BASE64 -R sveitser/chucken
gh secret set KEYSTORE_PROPERTIES -R sveitser/chucken < keystore.properties
```

`app` is the Android app, `ios` the iOS app, and `shared` the Kotlin code without screens that both use.

## iOS

On a Mac with Xcode 26 or later, [XcodeGen](https://github.com/yonaskolb/XcodeGen) (`brew install xcodegen`),
and Gradle with JDK 21 and the Android SDK, or Nix, which brings those:

```sh
xcodegen --spec ios/project.yml
open ios/Canto.xcodeproj
```

Xcode builds the shared code by itself. To run it on your iPhone, choose your team under Signing & Capabilities of the Canto target (the app's first name, still used inside the code),
and trust yourself on the phone under Settings, General, VPN & Device Management. With a free Apple account that lasts a week.
Run XcodeGen again when files are added; it forgets the team, so choose that again too.

The iOS workflow on GitHub builds it for the simulator, tests it and takes screenshots. It only starts by hand, as macOS minutes cost money.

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
