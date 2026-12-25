package dev.canto

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.canto.ui.Dark
import dev.canto.ui.Light
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private val palettes = listOf(Light, Dark)

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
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
}
