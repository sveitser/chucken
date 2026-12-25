package dev.canto.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import dev.canto.CardFont
import dev.canto.ColorTheme
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.R
import dev.canto.Romanization
import dev.canto.Strings

/** The characters' colours: Mandarin's neutral tone, then the six tones of Cantonese in the hues of Pleco, where the low 4, 5 and 6 are darker than 1, 2 and 3. */
class ToneColors(vararg colors: Long) {
    val all = colors.map(::Color)

    /** Mandarin's tones look like the Cantonese ones of the same melody, its low third like the sixth. */
    fun of(lang: Lang, tone: Int?) = (if (lang == Lang.Mandarin && tone == 3) 6 else tone)?.let(all::getOrNull)
}

internal class Palette(val scheme: ColorScheme, val tones: ToneColors)

// Cantonese is tertiary, Mandarin primary, tick and being done secondaryContainer, cross errorContainer.
// See design/README.md.
internal val Light = Palette(lightColorScheme(
    primary = Color(0xFF006775),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA8F4FF),
    onPrimaryContainer = Color(0xFF00323A),
    secondary = Color(0xFF4A6700),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3FF6B),
    onSecondaryContainer = Color(0xFF1D2B00),
    tertiary = Color(0xFFA3097B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFC4EA),
    onTertiaryContainer = Color(0xFF3B002C),
    error = Color(0xFFA83210),
    onError = Color.White,
    errorContainer = Color(0xFFFFD0C4),
    onErrorContainer = Color(0xFF5A1200),
    background = Color(0xFFFDFAFF),
    onBackground = Color(0xFF1C1A21),
    surface = Color(0xFFFDFAFF),
    onSurface = Color(0xFF1C1A21),
    surfaceVariant = Color(0xFFE3DCEA),
    onSurfaceVariant = Color(0xFF544F5E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F3FB),
    surfaceContainer = Color(0xFFF2EDF7),
    surfaceContainerHigh = Color(0xFFEAE4F0),
    surfaceContainerHighest = Color(0xFFE3DCEA),
    outline = Color(0xFF7A7485),
    outlineVariant = Color(0xFFCBC4D4),
), ToneColors(0xFF6E686C, 0xFF008091, 0xFF5A8000, 0xFF4968EF, 0xFFC2185B, 0xFF00580A, 0xFF512DA8))

internal val Dark = Palette(darkColorScheme(
    primary = Color(0xFF72EBFB),
    onPrimary = Color(0xFF00323A),
    primaryContainer = Color(0xFF06373F),
    onPrimaryContainer = Color(0xFFB5F6FF),
    secondary = Color(0xFFC5F558),
    onSecondary = Color(0xFF1D2B00),
    secondaryContainer = Color(0xFF2B3A0B),
    onSecondaryContainer = Color(0xFFDCFF8A),
    tertiary = Color(0xFFFF9FDF),
    onTertiary = Color(0xFF3B002C),
    tertiaryContainer = Color(0xFF451239),
    onTertiaryContainer = Color(0xFFFFC4EA),
    error = Color(0xFFFFB5A2),
    onError = Color(0xFF5A1200),
    errorContainer = Color(0xFF5C2114),
    onErrorContainer = Color(0xFFFFD0C4),
    background = Color(0xFF131118),
    onBackground = Color(0xFFEBE5F1),
    surface = Color(0xFF131118),
    onSurface = Color(0xFFEBE5F1),
    surfaceVariant = Color(0xFF35313E),
    onSurfaceVariant = Color(0xFFC5BECF),
    surfaceContainerLowest = Color(0xFF0E0C12),
    surfaceContainerLow = Color(0xFF1A1820),
    surfaceContainer = Color(0xFF201D27),
    surfaceContainerHigh = Color(0xFF2A2732),
    surfaceContainerHighest = Color(0xFF35313E),
    outline = Color(0xFF948D9F),
    outlineVariant = Color(0xFF4A4554),
), ToneColors(0xFFB0ABB3, 0xFF4FE0F0, 0xFFBDEE62, 0xFF84AEFF, 0xFFFF6884, 0xFF36B055, 0xFFB87CFF))

private val LocalTones = staticCompositionLocalOf { Light.tones }

val toneColors: ToneColors
    @Composable @ReadOnlyComposable get() = LocalTones.current

internal val LocalDark = staticCompositionLocalOf { false }

private val LocalStrings = staticCompositionLocalOf { Interface.English.strings }

/** What the app says, in the language chosen for it. */
val strings: Strings
    @Composable @ReadOnlyComposable get() = LocalStrings.current

@Composable
fun CantoTheme(dark: Boolean, language: Interface = Interface.English, colors: ColorTheme = ColorTheme.Neon, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val palette = remember(context, colors, dark) { colors.palette(context, dark) }
    CompositionLocalProvider(LocalStrings provides language.strings, LocalTones provides palette.tones, LocalDark provides dark) {
        MaterialExpressiveTheme(colorScheme = palette.scheme, content = content)
    }
}

/** The three colours a language owns: its panel, the text on it, and its button. */
data class LangColors(val panel: Color, val ink: Color, val button: Color, val onButton: Color)

fun ColorScheme.of(lang: Lang) = when (lang) {
    Lang.Cantonese -> LangColors(tertiaryContainer, onTertiaryContainer, tertiary, onTertiary)
    Lang.Mandarin, Lang.English -> LangColors(primaryContainer, onPrimaryContainer, primary, onPrimary)
}

private val Kai = FontFamily(Font(R.font.lxgw_wenkai_tc_bold, FontWeight.Bold))

val CardFont.family: FontFamily
    get() = when (this) {
        CardFont.Sans -> FontFamily.SansSerif
        CardFont.Serif -> FontFamily.Serif
        CardFont.Kai -> Kai
    }

/** [text] with its characters in the colours of their [tones], if there are any. */
@Composable
internal fun toned(text: String, lang: Lang, tones: List<Int?>?): AnnotatedString {
    val colors = toneColors
    return buildAnnotatedString {
        append(text)
        Romanization.TOKEN.findAll(text).zip(tones.orEmpty().asSequence()).forEach { (token, tone) ->
            colors.of(lang, tone)?.let { addStyle(SpanStyle(it), token.range.first, token.range.last + 1) }
        }
    }
}

/** Tagging the language makes Android draw the Hong Kong, Taiwan or mainland form of a character. */
fun hanStyle(font: CardFont, tag: String) =
    TextStyle(fontFamily = font.family, fontWeight = FontWeight.Bold, localeList = LocaleList(tag))

const val HONG_KONG = "zh-Hant-HK"
const val TAIWAN = "zh-Hant-TW"
const val MAINLAND = "zh-Hans-CN"

@Composable
fun langColors(lang: Lang) = MaterialTheme.colorScheme.of(lang)
