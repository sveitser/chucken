# Design

The source of the approved mockup: open any `.dc.html` next to `canvas.json` in a Claude Design canvas.
`app/src/main/kotlin/dev/canto/ui/Theme.kt` is the implementation; change both together.

## Colour

Material 3 roles with a soft neon palette. Colour carries meaning, one meaning each:

| Meaning | M3 role | Light | Dark |
|---|---|---|---|
| Cantonese panel | tertiaryContainer | `#FFC4EA` on `#3B002C` | `#451239` on `#FFC4EA` |
| Cantonese button | tertiary | `#A3097B` | `#FF9FDF` |
| Mandarin and English panel | primaryContainer | `#A8F4FF` on `#00323A` | `#06373F` on `#B5F6FF` |
| Mandarin button, controls | primary | `#006775` | `#72EBFB` |
| Tick, done for today | secondaryContainer | `#D3FF6B` on `#1D2B00` | `#2B3A0B` on `#DCFF8A` |
| Cross | errorContainer | `#FFD0C4` on `#5A1200` | `#5C2114` on `#FFD0C4` |
| Ground | surface | `#FDFAFF` | `#131118` |

Characters are coloured by tone, in the hues Pleco gives Cantonese. Mandarin's tones share the colour of the Cantonese tone with the same melody. The low tones 4, 5 and 6 are darker than 1, 2 and 3.

| Tone | Mandarin | Light | Dark |
|---|---|---|---|
| neutral | neutral | `#6E686C` | `#B0ABB3` |
| 1 high | 1 | `#008091` cyan | `#4FE0F0` |
| 2 rising | 2 | `#5A8000` light green | `#BDEE62` |
| 3 mid | | `#4968EF` blue | `#84AEFF` |
| 4 low falling | 4 | `#C2185B` crimson | `#FF6884` |
| 5 low rising | | `#00580A` dark green | `#36B055` |
| 6 low | 3 | `#512DA8` purple | `#B87CFF` |

They hold at least 3:1 on both panels and in the word list, enough for characters that are always large and bold, which leaves the light theme its colour. Other text holds at least 6:1 on its ground in both themes. Tick and cross differ by icon and place as well as hue.
No large area is bright in the dark theme.

This is the Neon theme. The others are in `Palettes.kt`: each puts its own accents into the same roles and keeps the hues of the tones. Their text holds 4.5:1, as Solarized and Rosé Pine are soft by design.

## Layout

- The card is one panel. Revealing shrinks the front to a strip and the answer rises beneath it, so both languages stay in view.
- Home has two panels that are buttons: what is left today, pink, or green once done, and what was done today, in cyan.
- Between them, a button to choose the topic, which says the chosen one, and one each for tones and the road, which follow it.
- A tone question greys the ground of one character, which has no colour until a tone is chosen. The tones, six or four, are always in the same places. Those that nobody says with that syllable are faint and cannot be chosen. Of four, two are both lines of tones that sound alike, and the result names the exact one. The result shows in place, so that nothing moves.
- The tones page has three ways to practise, chosen at its top: sounds, words and sentences. For a sound only the large speaker shows and the tones have no reading, which would tell the word. Before a new voice asks anything, it says something else, with all tones showing.
- For a word the syllable without its tone is above the speaker, and only the tones that it has are buttons, each with a character. The answer is the sentence as for the others, with all of the word marked, and the result names the word and what it means. If its whole word is played, squares stand for the other syllables. If it is a word of its own, the one before is played too. After a sound or a word comes the whole phrase, and only then the next one.
- Its top has two buttons that are always there: one goes back to earlier answers, the other flags the one whose result shows. Looking back is the same page as the result, with a button to go on and, for a sound, one to hear only the syllable, as the panel plays the whole phrase.
- The stats for tones have a page for all of them and one for each. Sounds are the Cantonese button's pink. Words have the colour of text. Sentences are the Mandarin button's cyan, mixed with the panel: 30 % in light, 50 % in dark, as the plain cyan is as light as the pink and looks the same to some. What was right is in the primary colour, and mistakes are grey.
- A card shows less each time you know it. What is hidden leaves an empty place in the panel's ink at 15 %, so nothing moves; readings leave a short bar of one length, which gives nothing away. A bar and a few words at the bottom say how much is left. With only the sound left, a large speaker takes the place of the text. The answer marks what was hidden, on the ground of a tone question.
- Outer corners are 36 dp, the seam between the two panels 12 dp.
- Tapping a panel plays its language. A small speaker mark hints at this and lights up during playback.
- Primary actions take the bottom third, so a thumb reaches them without stretching down.
- Each character carries its own reading underneath. Characters scale to the largest size that fits.

## Type

System font for the interface. Characters use one of three faces: sans (Noto Sans CJK), serif (Noto Serif CJK), or
Kai (LXGW WenKai TC, bundled, OFL). Text is tagged by language so shared characters take their Hong Kong or mainland shapes.
