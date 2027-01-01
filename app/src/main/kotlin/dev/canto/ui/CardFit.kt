package dev.canto.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import dev.canto.Card
import dev.canto.Lang
import dev.canto.Romanization
import dev.canto.Settings
import dev.canto.ToneQuestion
import kotlin.math.ceil

/** Between the two panels. */
internal val SEAM = 6.dp

/** Kept free next to text that can reach down to the speaker mark. */
internal val MARK_ROOM = 32.dp

/** Where a language is shown: on a panel of its own, or as the front kept in view above the answer. */
internal enum class Place(val sides: Dp) { Face(48.dp), Strip(80.dp) }

/** The sizes on one panel. [text] scales everything but the characters. */
internal data class Sizes(val glyph: Dp, val text: Float, val pad: Dp, val gap: Dp, val mandarin: String, val note: Boolean)

/** How tall the panels and the strip are and what goes on them, so that the whole card shows at once. */
internal data class Fit(val panels: Dp, val strip: Dp, val front: Sizes, val lead: Sizes, val answer: Sizes)

/** Fits a card into [width] by [usual], or up to [most] for a long one. One that [fades] says so at the bottom of its front. A tone [asked] for takes the same room before and after the answer. */
@Composable
internal fun rememberCardText(card: Card, settings: Settings, front: Lang, width: Dp, usual: Dp, most: Dp, asked: ToneQuestion? = null, fades: Boolean = false, under: String? = null): Pair<CardText, Fit> {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val type = MaterialTheme.typography
    return remember(card, settings.font, settings.yale, settings.toneColors, settings.traditionalMandarin, settings.english, settings.mandarin, front, width, usual, most, density, type, asked, fades, under) {
        val text = CardText(card, settings, width, measurer, density, type, asked, fades, under)
        text to text.fit(front, usual, most)
    }
}

/** A card's texts, styled the same way for measuring and for drawing. */
internal class CardText(
    private val card: Card,
    private val settings: Settings,
    private val width: Dp,
    private val measurer: TextMeasurer,
    private val density: Density,
    private val type: Typography,
    val asked: ToneQuestion? = null,
    private val fades: Boolean = false,
    /** What to show under the front, in place of the card's note under the answer. */
    under: String? = null,
) {
    val note = under ?: card.note(settings)
    private val noteStyle = if (under != null) type.titleLarge else type.bodyLarge
    private val noteOnFront = under != null

    /** The phone's font scale. Enlarged text has further to shrink before it is hard to read. */
    private val large = density.fontScale.coerceAtLeast(1f)
    private val steps = listOf(1f, 0.9f, 0.8f, 0.7f, 0.6f, 0.5f, 0.42f, 0.34f).filter { it >= 0.5f || it * large >= 0.5f }

    val syllables = Romanization.align(card.cantonese, card.jyutping, settings.yale)
    val yale = settings.yale
    val jyutping = Romanization.show(card.jyutping, settings.yale)
    private val characters = card.mandarin(settings)
    val tones = if (settings.toneColors) Romanization.tones(card.cantonese, card.jyutping) else null
    val mandarinTones = if (settings.toneColors) Romanization.mandarinTones(characters, card.pinyin) else null
    val english = card.english(settings)
    private val hongKong = hanStyle(settings.font, HONG_KONG)
    private val mandarin = hanStyle(settings.font, if (characters === card.simplified) MAINLAND else TAIWAN).copy(lineBreak = LineBreak.Heading)

    /** Widths per dp of character size, or of reading size. */
    private val cells = syllables?.mapIndexed { i, s ->
        val latin = s.reading.isEmpty()
        val style = if (latin) character(100.dp) else TextStyle(fontSize = fixed(100.dp), fontWeight = FontWeight.Medium)
        val texts = listOfNotNull(if (latin) s.text else s.reading, asked?.takeIf { it.at == i }?.open(settings.yale))
        latin to with(density) { texts.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp() } / 100.dp
    }

    /** Characters are sized to the panel, so they ignore the phone's font scale. */
    private fun fixed(size: Dp) = with(density) { size.toSp() }

    /** Without the trim setting, a single line of a Chinese font is half as tall again as its size, whatever is asked for. */
    private fun TextStyle.sized(size: Dp, line: Float) = copy(
        fontSize = fixed(size), lineHeight = fixed(size * line),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    fun character(size: Dp) = hongKong.sized(size, 1.2f)
    /** Between two syllables, and between two rows of them. */
    fun cellGap(text: Float) = (10.dp * text).coerceAtLeast(6.dp)
    fun rowGap(text: Float) = 8.dp * text
    fun reading(size: Dp) = TextStyle(fontWeight = FontWeight.Medium).sized(readingSize(size), 1.25f)
    fun mandarin(size: Dp) = mandarin.sized(size, 1.16f)
    private fun readingSize(size: Dp) = (size * 0.3f).coerceIn(min(15.dp, size * 0.62f), 24.dp)

    private fun TextStyle.scaled(by: Float) = copy(fontSize = fontSize * by, lineHeight = lineHeight * by)
    fun english(place: Place, text: Float) = (if (place == Place.Face) type.headlineMedium else type.titleMedium).scaled(text)
    fun pinyin(place: Place, text: Float) =
        (if (place == Place.Face) type.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp) else type.titleMedium).scaled(text)
    fun jyutping(text: Float) = type.titleLarge.scaled(text)
    fun note(text: Float) = noteStyle.scaled(text.coerceAtLeast(0.8f / large))

    private fun tall(text: String, style: TextStyle, width: Dp): Dp = with(density) {
        measurer.measure(text, style, constraints = if (width == Dp.Infinity) Constraints() else Constraints(maxWidth = width.roundToPx())).size.height.toDp()
    }

    private val rowHeights = HashMap<Dp, Dp>()

    private fun rowHeight(size: Dp) = rowHeights.getOrPut(size) {
        cells.orEmpty().indices.distinctBy { cells!![it].first }.maxOf { i ->
            tall(syllables!![i].text, character(size), Dp.Infinity) + tall(syllables[i].reading, reading(size), Dp.Infinity)
        }
    }

    /** The height of the syllables, wrapped the way the screen wraps them. */
    private fun cantoneseHeight(size: Dp, text: Float, width: Dp): Dp {
        if (cells == null) return tall(card.cantonese, character(size), width) + tall(jyutping, jyutping(text), width)
        val pixel = with(density) { 1.toDp() }
        val gap = cellGap(text)
        var rows = 1
        var used = 0.dp
        for ((latin, share) in cells) {
            val cell = pixel + if (latin) size * share else max(size, readingSize(size) * share)
            if (used > 0.dp && used + gap + cell > width) {
                rows++
                used = cell
            } else {
                used += cell + if (used > 0.dp) gap else 0.dp
            }
        }
        return rowHeight(size) * rows + rowGap(text) * (rows - 1)
    }

    /** Everything on a panel at the given sizes. */
    private fun tall(lang: Lang, place: Place, s: Sizes): Dp {
        val width = width - place.sides
        val parts = buildList {
            if (lang == Lang.Cantonese) {
                add(cantoneseHeight(s.glyph, s.text, width))
            } else {
                if (english.isNotEmpty()) add(tall(english, english(place, s.text), width))
                if (s.mandarin.isNotEmpty()) {
                    add(tall(s.mandarin, mandarin(s.glyph), width))
                    add(tall(card.pinyin, pinyin(place, s.text), if (place == Place.Face) width - MARK_ROOM else width))
                }
            }
            if (s.note) add(tall(note, note(s.text), width - MARK_ROOM))
        }
        // Without other text below them, big characters would run into the speaker mark.
        val mark = if (lang == Lang.Cantonese && place == Place.Face && !s.note) (40.dp * s.text).coerceAtLeast(if (fades) 50.dp - s.pad else 0.dp) else 0.dp
        return s.pad * 2 + mark + parts.fold(0.dp) { a, b -> a + b } + s.gap * (parts.size - 1)
    }

    private fun smallest(lang: Lang, place: Place, text: Float, note: Boolean) = Sizes(
        glyph = if (lang == Lang.Cantonese) (30.dp * text).coerceAtLeast(20.dp) else (28.dp * text).coerceAtLeast(18.dp),
        text = text,
        pad = if (place == Place.Strip) 12.dp else (24.dp * text).coerceAtLeast(16.dp),
        gap = if (place == Place.Strip) 4.dp else 20.dp * text * text,
        mandarin = characters,
        note = note && this.note.isNotEmpty(),
    )

    /** The largest characters with which everything fits in [room], or null if none do. */
    private fun sizes(lang: Lang, place: Place, text: Float, room: Dp, note: Boolean = false): Sizes? {
        // Every text and gap rounds to whole pixels.
        val height = room - 2.dp
        val least = smallest(lang, place, text, note)
        if (tall(lang, place, least) > height) return null
        val most = when {
            place == Place.Strip -> if (lang == Lang.Cantonese) 48.dp else 42.dp
            lang == Lang.Cantonese -> 200.dp
            else -> 150.dp
        }
        val width = width - place.sides
        fun grow(from: Sizes, phrases: List<Int>, gap: Dp): Sizes {
            var size = from.copy(glyph = max(from.glyph, largestGlyph(phrases, width, gap, most)))
            while (size.glyph > from.glyph && tall(lang, place, size) > height) size = size.copy(glyph = max(from.glyph, size.glyph - 1.dp))
            return size
        }
        if (lang == Lang.Cantonese) {
            // A run of Latin letters is narrower than that many characters.
            val count = cells?.sumOf { (latin, share) -> if (latin) ceil(share).toInt() else 1 } ?: card.cantonese.length
            return grow(least, listOf(count), cellGap(text))
        }
        if (characters.isEmpty()) return least
        val phrases = characters.split(Regex("(?<=[，。？！：])(?=.)"))
        val joined = grow(least, listOf(characters.length), 0.dp)
        val apart = least.copy(mandarin = phrases.joinToString("\n"))
        if (phrases.size == 1 || tall(lang, place, apart) > height) return joined
        // A line for each phrase reads better, unless many short ones make the characters small.
        return grow(apart, phrases.map { it.length }, 0.dp).takeIf { it.glyph >= joined.glyph * 0.75f } ?: joined
    }

    /** Shrinks the text first, then takes the extra room, then shrinks further. */
    fun fit(front: Lang, usual: Dp, most: Dp): Fit {
        val back = if (front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese
        val roomy = max(usual, most)
        val tries = steps.filter { it >= 0.8f }.map { it to usual } + steps.filter { it <= 0.8f }.map { it to roomy }
        for ((text, panels) in tries) {
            val least = tall(front, Place.Strip, smallest(front, Place.Strip, text, false))
            val strip = max(min(190.dp, panels * 0.4f), least + 2.dp)
            val lead = sizes(front, Place.Strip, text, strip) ?: continue
            val answer = sizes(back, Place.Face, text, panels - strip - SEAM, note = true) ?: continue
            return Fit(panels, strip, face(front, panels), lead, answer)
        }
        // A tiny screen or huge text. The panels scroll.
        val text = tries.last().first
        val lead = smallest(front, Place.Strip, text, false)
        return Fit(roomy, min(roomy * 0.45f, tall(front, Place.Strip, lead) + 2.dp), face(front, roomy), lead, smallest(back, Place.Face, text, true))
    }

    private fun face(lang: Lang, height: Dp) =
        steps.firstNotNullOfOrNull { sizes(lang, Place.Face, it, height, noteOnFront) } ?: smallest(lang, Place.Face, steps.last(), noteOnFront)
}

/**
 * The largest character size worth trying in [width], where [phrases] holds the number of square cells in each and each starts a new line.
 * Up to five characters stay on one row and up to fourteen on two, since many short rows read badly.
 */
internal fun largestGlyph(phrases: List<Int>, width: Dp, gap: Dp, most: Dp): Dp {
    val cells = phrases.sum()
    var size = if (most < 100.dp || cells <= 1) most else if (cells == 2) most * 0.75f else most * 0.54f
    while (size > 20.dp) {
        // A hair under the width, as glyph advances round up to whole pixels.
        val perRow = ((width + gap - 1.dp) / (size + gap)).toInt()
        if (phrases.all { it <= perRow || it in 6..14 && it <= perRow * 2 || it > 14 && perRow >= 6 }) return size
        size -= 1.dp
    }
    return size
}
