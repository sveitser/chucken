package dev.canto.ui

import android.R
import android.content.Context
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import dev.canto.ColorTheme

internal fun ColorTheme.palette(context: Context, dark: Boolean) = when (this) {
    ColorTheme.Neon -> if (dark) Dark else Light
    ColorTheme.Phone -> phone(context, dark)
    ColorTheme.Catppuccin -> if (dark) Mocha else Latte
    ColorTheme.RosePine -> if (dark) RosePine else Dawn
    ColorTheme.Gruvbox -> if (dark) GruvboxDark else GruvboxLight
    ColorTheme.Solarized -> if (dark) SolarizedDark else SolarizedLight
}

/** The panels take shades of fixed lightness, on which our tones can be read whatever the wallpaper. The system's own containers may be bright in the dark. */
private fun phone(context: Context, dark: Boolean): Palette {
    fun shade(id: Int) = Color(context.getColor(id))
    return if (dark) Palette(dynamicDarkColorScheme(context).copy(
        primaryContainer = shade(R.color.system_accent1_700),
        onPrimaryContainer = shade(R.color.system_accent1_100),
        secondaryContainer = shade(R.color.system_accent2_700),
        onSecondaryContainer = shade(R.color.system_accent2_100),
        tertiaryContainer = shade(R.color.system_accent3_700),
        onTertiaryContainer = shade(R.color.system_accent3_100),
    ), Dark.tones) else Palette(dynamicLightColorScheme(context).copy(
        primaryContainer = shade(R.color.system_accent1_100),
        onPrimaryContainer = shade(R.color.system_accent1_900),
        secondaryContainer = shade(R.color.system_accent2_100),
        onSecondaryContainer = shade(R.color.system_accent2_900),
        tertiaryContainer = shade(R.color.system_accent3_100),
        onTertiaryContainer = shade(R.color.system_accent3_900),
    ), Light.tones)
}

// The palettes below are published for code on a screen. Their tones are the published accents where those
// can be read and told apart, else a lighter, darker or missing hue in their manner.

// Catppuccin 1.8, MIT, https://github.com/catppuccin/palette
private val Latte = palette(
    page = 0xFFEFF1F5, raised = 0xFFDCE0E8, highest = 0xFFCCD0DA, outline = 0xFF8C8FA1, outlineVariant = 0xFFACB0BE,
    ink = 0xFF4C4F69, softInk = 0xFF5C5F77,
    cantonese = 0xFFEA76CB, mandarin = 0xFF209FB5, tick = 0xFF40A02B, cross = 0xFFFE640B,
    ToneColors(0xFF62636A, 0xFF088188, 0xFF238700, 0xFF1E66F5, 0xFFCF0637, 0xFF0E5D1F, 0xFF8231E8),
)
private val Mocha = palette(
    page = 0xFF1E1E2E, raised = 0xFF313244, highest = 0xFF45475A, outline = 0xFF7F849C, outlineVariant = 0xFF585B70,
    ink = 0xFFCDD6F4, softInk = 0xFFBAC2DE,
    cantonese = 0xFFF5C2E7, mandarin = 0xFF74C7EC, tick = 0xFFA6E3A1, cross = 0xFFFAB387,
    ToneColors(0xFFA1A4B2, 0xFF89DCEB, 0xFFA6E3A1, 0xFF89B4FA, 0xFFF38BA8, 0xFF52AB69, 0xFFB384E9),
)

// Rosé Pine, MIT, https://github.com/rose-pine/palette
private val Dawn = palette(
    page = 0xFFFAF4ED, raised = 0xFFF2E9E1, highest = 0xFFDFDAD9, outline = 0xFF9893A5, outlineVariant = 0xFFCECACD,
    ink = 0xFF464261, softInk = 0xFF797593,
    cantonese = 0xFF907AA9, mandarin = 0xFF56949F, tick = 0xFFEA9D34, cross = 0xFFB4637A,
    ToneColors(0xFF676165, 0xFF1F7E88, 0xFF5E7D30, 0xFF426EC2, 0xFF9B4D64, 0xFF225A31, 0xFF663C94),
)
private val RosePine = palette(
    page = 0xFF191724, raised = 0xFF26233A, highest = 0xFF403D52, outline = 0xFF6E6A86, outlineVariant = 0xFF524F67,
    ink = 0xFFE0DEF4, softInk = 0xFF908CAA,
    cantonese = 0xFFC4A7E7, mandarin = 0xFF9CCFD8, tick = 0xFFF6C177, cross = 0xFFEB6F92,
    ToneColors(0xFF9E9DAA, 0xFF9CCFD8, 0xFFBDDF87, 0xFF8CB5FF, 0xFFEB6F92, 0xFF60A474, 0xFFB88DEB),
)

// Gruvbox, MIT, https://github.com/morhetz/gruvbox
private val GruvboxLight = palette(
    page = 0xFFFBF1C7, raised = 0xFFEBDBB2, highest = 0xFFD5C4A1, outline = 0xFF928374, outlineVariant = 0xFFBDAE93,
    ink = 0xFF3C3836, softInk = 0xFF504945,
    cantonese = 0xFF8F3F71, mandarin = 0xFF076678, tick = 0xFF79740E, cross = 0xFFAF3A03,
    ToneColors(0xFF6C6158, 0xFF017272, 0xFF6F6B04, 0xFF2E5E9A, 0xFF9D0006, 0xFF1A4B28, 0xFF853668),
)
private val GruvboxDark = palette(
    page = 0xFF282828, raised = 0xFF3C3836, highest = 0xFF504945, outline = 0xFF928374, outlineVariant = 0xFF665C54,
    ink = 0xFFEBDBB2, softInk = 0xFFD5C4A1,
    cantonese = 0xFFD3869B, mandarin = 0xFF83A598, tick = 0xFFB8BB26, cross = 0xFFFE8019,
    ToneColors(0xFFAFA390, 0xFF87DDD2, 0xFFB8BB26, 0xFF83AFE7, 0xFFFF5540, 0xFF689D6A, 0xFFD27EB7),
)

// Solarized, MIT, https://github.com/altercation/solarized. It has only two grounds; the highest and the fainter outline are ours.
private val SolarizedLight = palette(
    page = 0xFFFDF6E3, raised = 0xFFEEE8D5, highest = 0xFFDDD6C1, outline = 0xFF93A1A1, outlineVariant = 0xFFC8C6B5,
    ink = 0xFF073642, softInk = 0xFF586E75,
    cantonese = 0xFFD33682, mandarin = 0xFF268BD2, tick = 0xFF859900, cross = 0xFFCB4B16,
    ToneColors(0xFF615953, 0xFF087E77, 0xFF687805, 0xFF0375B8, 0xFFC6131A, 0xFF245427, 0xFF654DB6),
)
private val SolarizedDark = palette(
    page = 0xFF002B36, raised = 0xFF073642, highest = 0xFF124653, outline = 0xFF586E75, outlineVariant = 0xFF2B515C,
    ink = 0xFFEEE8D5, softInk = 0xFF93A1A1,
    cantonese = 0xFFD33682, mandarin = 0xFF268BD2, tick = 0xFF859900, cross = 0xFFCB4B16,
    ToneColors(0xFFB7AFAA, 0xFF3BBBB0, 0xFFABB925, 0xFF5AACED, 0xFFF54C44, 0xFF4E9859, 0xFF9179E0),
)

/** The app's roles filled from a few published colours: panels are an accent mixed into the page, and what is too faint to read is made darker, or lighter in the dark. */
private fun palette(
    page: Long, raised: Long, highest: Long, outline: Long, outlineVariant: Long,
    ink: Long, softInk: Long,
    cantonese: Long, mandarin: Long, tick: Long, cross: Long,
    tones: ToneColors,
): Palette {
    val ground = Color(page)
    val text = Color(ink)
    val dark = ground.luminance() < 0.5f
    fun panel(accent: Long) = lerp(ground, Color(accent), if (dark) 0.25f else 0.3f)
    fun readable(color: Long, on: Long) =
        (0..20).map { lerp(Color(color), if (dark) Color.White else Color.Black, it / 20f) }.first { contrast(it, Color(on)) >= 4.5f }
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = readable(mandarin, raised),
        onPrimary = ground,
        primaryContainer = panel(mandarin),
        onPrimaryContainer = text,
        secondary = readable(tick, raised),
        onSecondary = ground,
        secondaryContainer = panel(tick),
        onSecondaryContainer = text,
        tertiary = readable(cantonese, raised),
        onTertiary = ground,
        tertiaryContainer = panel(cantonese),
        onTertiaryContainer = text,
        error = readable(cross, raised),
        onError = ground,
        errorContainer = panel(cross),
        onErrorContainer = text,
        background = ground,
        onBackground = text,
        surface = ground,
        onSurface = text,
        surfaceVariant = Color(highest),
        onSurfaceVariant = readable(softInk, highest),
        surfaceContainerLowest = ground,
        surfaceContainerLow = ground,
        surfaceContainer = Color(raised),
        surfaceContainerHigh = Color(raised),
        surfaceContainerHighest = Color(highest),
        outline = Color(outline),
        outlineVariant = Color(outlineVariant),
    )
    return Palette(scheme, tones)
}

internal fun contrast(a: Color, b: Color): Float {
    val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
    return (high + 0.05f) / (low + 0.05f)
}
