package dev.canto

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import dev.canto.ui.contrast
import dev.canto.ui.palette
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ThemeTest {
    private val palettes = ColorTheme.entries.flatMap { theme ->
        listOf(false, true).map { theme.palette(ApplicationProvider.getApplicationContext(), it) }
    }

    /** On the two panels and in the word list, where characters are large and bold, for which 3:1 is enough. */
    @Test
    fun tonesCanBeRead() = palettes.forEachIndexed { i, palette ->
        val scheme = palette.scheme
        for (ground in listOf(scheme.tertiaryContainer, scheme.primaryContainer, scheme.surfaceContainerHigh)) {
            palette.tones.all.forEachIndexed { tone, color ->
                assertTrue("palette $i, tone $tone: ${contrast(color, ground)}", contrast(color, ground) >= 3f)
            }
        }
    }

    @Test
    fun lowTonesAreDarker() = palettes.forEachIndexed { i, palette ->
        val light = palette.tones.all.map { it.luminance() }
        for (tone in 1..3) assertTrue("palette $i, tone $tone: ${light[tone]}, ${light[tone + 3]}", light[tone] > light[tone + 3] * 1.2f)
    }

    @Test
    fun everyToneHasItsColor() = palettes.forEach { palette ->
        val tones = palette.tones
        assertEquals(7, tones.all.distinct().size)
        assertEquals(tones.all.drop(1), (1..6).map { tones.of(Lang.Cantonese, it) })
        for ((mandarin, cantonese) in listOf(1 to 1, 2 to 2, 3 to 6, 4 to 4)) {
            assertEquals(tones.of(Lang.Cantonese, cantonese), tones.of(Lang.Mandarin, mandarin))
        }
        assertEquals(tones.all[0], tones.of(Lang.Mandarin, 0))
        for (odd in listOf(null, 7)) assertNull(tones.of(Lang.Cantonese, odd))
    }

    @Test
    fun tonesDiffer() = palettes.forEachIndexed { i, palette ->
        val lab = palette.tones.all.map { it.convert(ColorSpaces.Oklab) }
        for (a in 0..6) for (b in 0..<a) {
            val (l, g, y) = listOf(lab[a].red - lab[b].red, lab[a].green - lab[b].green, lab[a].blue - lab[b].blue)
            val distance = sqrt(l * l + g * g + y * y)
            assertTrue("palette $i, tones $b and $a: $distance", distance >= 0.09f)
        }
    }

    @Test
    fun textCanBeRead() = palettes.forEachIndexed { i, palette ->
        val pairs = palette.scheme.run {
            listOf(
                onPrimary to primary, onPrimaryContainer to primaryContainer, onSecondaryContainer to secondaryContainer,
                onTertiary to tertiary, onTertiaryContainer to tertiaryContainer, onError to error, onErrorContainer to errorContainer,
                onSurface to surface, onSurface to surfaceContainerHighest, onSurfaceVariant to surface, onSurfaceVariant to surfaceContainerHighest,
                primary to surface, primary to surfaceContainer, tertiary to surface, error to surface, error to surfaceContainer,
            )
        }
        pairs.forEachIndexed { pair, (ink, ground) ->
            assertTrue("palette $i, pair $pair: ${contrast(ink, ground)}", contrast(ink, ground) >= 4.5f)
        }
    }

    /** The phone's palettes are shades of whatever hue the wallpaper has: 100 has the lightness 90, 700 has 30. */
    @Test
    fun tonesCanBeReadOnAnyWallpaper() {
        val (light, dark) = palettes.drop(2 * ColorTheme.Phone.ordinal)
        for (hue in 0..<360 step 15) for (chroma in listOf(0f, 16f, 48f, 120f)) for ((palette, lightness) in listOf(light to 90f, dark to 30f)) {
            val ground = Color(ColorUtils.M3HCTToColor(hue.toFloat(), chroma, lightness))
            for (color in palette.tones.all) assertTrue("$hue, $chroma, $lightness", contrast(color, ground) >= 3f)
        }
    }
}
