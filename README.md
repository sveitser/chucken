# Chucken

Cantonese flashcards for Mandarin speakers: 1,000 sentences overheard in Hong Kong, swearing included.

Chicken + duck, after 雞同鴨講, "a chicken talking to a duck".

<p>
  <img src="design/screens/home.png" width="24%" alt="Home page: 18 cards left today">
  <img src="design/screens/back.png" width="24%" alt="A card with its meaning in English and Mandarin">
  <img src="design/screens/road-dark.png" width="24%" alt="On the road in the dark, playing cards one after another">
  <img src="design/screens/stats-dark.png" width="24%" alt="Statistics in the dark, with the estimated vocabulary">
</p>

**[Try it in the browser](https://sveitser.github.io/chucken/)**, also on an iPhone.

- Spaced repetition, from easy to hard, and your own cards
- Tones to practise, which grades itself
- Topics to pick from, like swearing, food or phone calls
- Real recordings, downloaded in the app
- Characters coloured by tone, and a dictionary one tap away
- Cards to share as a picture, to ask a friend about them
- Hands-free listening on the road
- The same progress on all your devices: connect them once with a code, no account needed ([how](proofs/README.md))
- In English, 简体 and 繁體

## Install

Android 16 or later: get the APK from the [releases](https://github.com/sveitser/chucken/releases).

iOS 26 or later: build it on a Mac with Xcode and [Nix](https://nixos.org/download).

```sh
ios/simulator.sh   # builds it and starts it in the simulator
ios/device.sh      # builds it and puts it on the iPhone or iPad plugged in
```

For the device, put `DEVELOPMENT_TEAM=<your team id>` in `ios/.env`; the script lists your teams if it is missing.
`dev.canto` is taken, so put a `PRODUCT_BUNDLE_IDENTIFIER=` of your own there too. Turn on Developer Mode on the
device, and trust the developer under Settings > General > VPN & Device Management. A free Apple account will do, but
then the app has to be installed again every week.

## Develop

```sh
nix develop
gradle installDebug
gradle :web:jsBrowserDevelopmentRun   # the web app
gradle testDebugUnitTest :shared:jvmTest :shared:jsNodeTest
```

`app` is Android, `ios` is iOS, `web` is the web app, `shared` is what they all use, and [tools](tools/README.md) makes the deck.

## Licence and credits

The code is under the [MIT licence](LICENSE). These are not ours and keep their own terms:

- [YouTube-Cantonese-Emilia](https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia): sentences and recordings
- [CC-Canto](https://cccanto.org) (Pleco, CC BY-SA 3.0) and [CC-CEDICT](https://cc-cedict.org) (MDBG, CC BY-SA 4.0): dictionary, combined in `dictionary.tsv` under CC BY-SA 4.0
- [Hong Kong Cantonese Corpus](https://github.com/fcbond/hkcancor) (Luke Kang Kwong, CC BY): word frequency
- [LXGW WenKai TC](https://github.com/lxgw/LxgwWenkaiTC) (OFL): Kai font
- [Catppuccin](https://github.com/catppuccin/palette), [Rosé Pine](https://github.com/rose-pine/palette), [Gruvbox](https://github.com/morhetz/gruvbox), [Solarized](https://github.com/altercation/solarized) (MIT): colours
