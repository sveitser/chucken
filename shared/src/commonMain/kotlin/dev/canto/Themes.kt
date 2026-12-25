package dev.canto

import kotlin.math.cbrt
import kotlin.math.pow

/** The published theme of that name, or null for those that each app has its own colours for. */
fun ColorTheme.accents(dark: Boolean): Accents? = when (this) {
    ColorTheme.Neon, ColorTheme.Phone -> null
    ColorTheme.Catppuccin -> if (dark) Mocha else Latte
    ColorTheme.RosePine -> if (dark) RosePine else Dawn
    ColorTheme.Gruvbox -> if (dark) GruvboxDark else GruvboxLight
    ColorTheme.Solarized -> if (dark) SolarizedDark else SolarizedLight
}

/**
 * The few published colours that make a theme, as 0xAARRGGBB: the grounds, the inks and an accent for each job.
 * A panel is its accent mixed into the page, and what is too faint to read is made darker, or lighter in the dark.
 */
class Accents internal constructor(
    val page: Long, val raised: Long, val highest: Long, val outline: Long, val outlineVariant: Long,
    val ink: Long, softInk: Long,
    cantonese: Long, mandarin: Long, tick: Long, cross: Long,
    /** Mandarin's neutral tone, then the six tones of Cantonese. */
    val tones: List<Long>,
) {
    val dark = luminance(page) < 0.5
    val softInk = readable(softInk, highest)
    val cantonese = readable(cantonese, raised)
    val cantonesePanel = panel(cantonese)
    val mandarin = readable(mandarin, raised)
    val mandarinPanel = panel(mandarin)
    val tick = readable(tick, raised)
    val tickPanel = panel(tick)
    val cross = readable(cross, raised)
    val crossPanel = panel(cross)

    private fun panel(accent: Long) = mix(page, accent, if (dark) 0.25 else 0.3)

    private fun readable(color: Long, on: Long) =
        (0..20).map { mix(color, if (dark) 0xFFFFFFFF else 0xFF000000, it / 20.0) }.first { contrast(it, on) >= 4.5 }
}

// The palettes below are published for code on a screen. Their tones are the published accents where those
// can be read and told apart, else a lighter, darker or missing hue in their manner.

// Catppuccin 1.8, MIT, https://github.com/catppuccin/palette
private val Latte = Accents(
    page = 0xFFEFF1F5, raised = 0xFFDCE0E8, highest = 0xFFCCD0DA, outline = 0xFF8C8FA1, outlineVariant = 0xFFACB0BE,
    ink = 0xFF4C4F69, softInk = 0xFF5C5F77,
    cantonese = 0xFFEA76CB, mandarin = 0xFF209FB5, tick = 0xFF40A02B, cross = 0xFFFE640B,
    listOf(0xFF62636A, 0xFF088188, 0xFF238700, 0xFF1E66F5, 0xFFCF0637, 0xFF0E5D1F, 0xFF8231E8),
)
private val Mocha = Accents(
    page = 0xFF1E1E2E, raised = 0xFF313244, highest = 0xFF45475A, outline = 0xFF7F849C, outlineVariant = 0xFF585B70,
    ink = 0xFFCDD6F4, softInk = 0xFFBAC2DE,
    cantonese = 0xFFF5C2E7, mandarin = 0xFF74C7EC, tick = 0xFFA6E3A1, cross = 0xFFFAB387,
    listOf(0xFFA1A4B2, 0xFF89DCEB, 0xFFA6E3A1, 0xFF89B4FA, 0xFFF38BA8, 0xFF52AB69, 0xFFB384E9),
)

// Rosé Pine, MIT, https://github.com/rose-pine/palette
private val Dawn = Accents(
    page = 0xFFFAF4ED, raised = 0xFFF2E9E1, highest = 0xFFDFDAD9, outline = 0xFF9893A5, outlineVariant = 0xFFCECACD,
    ink = 0xFF464261, softInk = 0xFF797593,
    cantonese = 0xFF907AA9, mandarin = 0xFF56949F, tick = 0xFFEA9D34, cross = 0xFFB4637A,
    listOf(0xFF676165, 0xFF1F7E88, 0xFF5E7D30, 0xFF426EC2, 0xFF9B4D64, 0xFF225A31, 0xFF663C94),
)
private val RosePine = Accents(
    page = 0xFF191724, raised = 0xFF26233A, highest = 0xFF403D52, outline = 0xFF6E6A86, outlineVariant = 0xFF524F67,
    ink = 0xFFE0DEF4, softInk = 0xFF908CAA,
    cantonese = 0xFFC4A7E7, mandarin = 0xFF9CCFD8, tick = 0xFFF6C177, cross = 0xFFEB6F92,
    listOf(0xFF9E9DAA, 0xFF9CCFD8, 0xFFBDDF87, 0xFF8CB5FF, 0xFFEB6F92, 0xFF60A474, 0xFFB88DEB),
)

// Gruvbox, MIT, https://github.com/morhetz/gruvbox
private val GruvboxLight = Accents(
    page = 0xFFFBF1C7, raised = 0xFFEBDBB2, highest = 0xFFD5C4A1, outline = 0xFF928374, outlineVariant = 0xFFBDAE93,
    ink = 0xFF3C3836, softInk = 0xFF504945,
    cantonese = 0xFF8F3F71, mandarin = 0xFF076678, tick = 0xFF79740E, cross = 0xFFAF3A03,
    listOf(0xFF6C6158, 0xFF017272, 0xFF6F6B04, 0xFF2E5E9A, 0xFF9D0006, 0xFF1A4B28, 0xFF853668),
)
private val GruvboxDark = Accents(
    page = 0xFF282828, raised = 0xFF3C3836, highest = 0xFF504945, outline = 0xFF928374, outlineVariant = 0xFF665C54,
    ink = 0xFFEBDBB2, softInk = 0xFFD5C4A1,
    cantonese = 0xFFD3869B, mandarin = 0xFF83A598, tick = 0xFFB8BB26, cross = 0xFFFE8019,
    listOf(0xFFAFA390, 0xFF87DDD2, 0xFFB8BB26, 0xFF83AFE7, 0xFFFF5540, 0xFF689D6A, 0xFFD27EB7),
)

// Solarized, MIT, https://github.com/altercation/solarized. It has only two grounds; the highest and the fainter outline are ours.
private val SolarizedLight = Accents(
    page = 0xFFFDF6E3, raised = 0xFFEEE8D5, highest = 0xFFDDD6C1, outline = 0xFF93A1A1, outlineVariant = 0xFFC8C6B5,
    ink = 0xFF073642, softInk = 0xFF586E75,
    cantonese = 0xFFD33682, mandarin = 0xFF268BD2, tick = 0xFF859900, cross = 0xFFCB4B16,
    listOf(0xFF615953, 0xFF087E77, 0xFF687805, 0xFF0375B8, 0xFFC6131A, 0xFF245427, 0xFF654DB6),
)
private val SolarizedDark = Accents(
    page = 0xFF002B36, raised = 0xFF073642, highest = 0xFF124653, outline = 0xFF586E75, outlineVariant = 0xFF2B515C,
    ink = 0xFFEEE8D5, softInk = 0xFF93A1A1,
    cantonese = 0xFFD33682, mandarin = 0xFF268BD2, tick = 0xFF859900, cross = 0xFFCB4B16,
    listOf(0xFFB7AFAA, 0xFF3BBBB0, 0xFFABB925, 0xFF5AACED, 0xFFF54C44, 0xFF4E9859, 0xFF9179E0),
)

private fun channels(color: Long) = listOf(16, 8, 0).map { (color shr it and 0xFF) / 255.0 }.map { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }

private fun luminance(color: Long) = channels(color).let { (r, g, b) -> 0.2126 * r + 0.7152 * g + 0.0722 * b }

private fun contrast(a: Long, b: Long): Double {
    val (low, high) = listOf(luminance(a), luminance(b)).sorted()
    return (high + 0.05) / (low + 0.05)
}

/** [amount] of [b] in [a], mixed in Oklab, where the steps look even. */
private fun mix(a: Long, b: Long, amount: Double): Long {
    val (x, y) = listOf(a, b).map { color ->
        val (r, g, b) = channels(color)
        listOf(
            cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b),
            cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b),
            cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b),
        )
    }
    // Oklab is linear in these roots, so mixing them is mixing in Oklab.
    val (l, m, s) = x.zip(y) { from, to -> (from + (to - from) * amount).pow(3) }
    val mixed = listOf(
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s,
    )
    return mixed.fold(0xFFL) { color, it ->
        val part = it.coerceIn(0.0, 1.0)
        color shl 8 or ((if (part <= 0.0031308) part * 12.92 else 1.055 * part.pow(1 / 2.4) - 0.055) * 255 + 0.5).toLong()
    }
}
