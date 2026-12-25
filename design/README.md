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
| Tick | secondaryFixed | `#D3FF6B` on `#1D2B00` | `#C5F558` on `#1D2B00` |
| Done for today | secondaryContainer | `#D3FF6B` on `#1D2B00` | `#2B3A0B` on `#DCFF8A` |
| Cross | errorContainer | `#FFD0C4` on `#5A1200` | `#5C2114` on `#FFD0C4` |
| Ground | surface | `#FDFAFF` | `#131118` |

Text holds at least 6:1 on its ground in both themes. Tick and cross differ in lightness as well as hue.

## Layout

- The card is one panel. Revealing shrinks the front to a strip and the answer rises beneath it, so both languages stay in view.
- Home has two panels that are buttons: what is left today, pink, or green once done, and what was done today, in cyan.
- Outer corners are 36 dp, the seam between the two panels 12 dp.
- Tapping a panel plays its language. A small speaker mark hints at this and lights up during playback.
- Primary actions take the bottom third, so a thumb reaches them without stretching down.
- Each character carries its own reading underneath. Characters scale to the largest size that fits.

## Type

System font for the interface. Characters use one of three faces: sans (Noto Sans CJK), serif (Noto Serif CJK), or
Kai (LXGW WenKai TC, bundled, OFL). Text is tagged by language so shared characters take their Hong Kong or mainland shapes.
