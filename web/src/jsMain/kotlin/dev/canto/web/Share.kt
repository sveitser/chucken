package dev.canto.web

import dev.canto.Card
import dev.canto.Lang
import dev.canto.Romanization
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag
import org.w3c.files.File
import org.w3c.files.FilePropertyBag

// A card as a picture, to ask somebody about it. A page cannot be photographed, so it is drawn anew.

/** Something not to be broken over two lines, with its reading below it. The [punctuation] after it is in [ink]. */
private class Cell(val text: String, val color: String, val reading: String = "", val punctuation: String = "", val ink: String = color)

/** Text below other text. [space] is between the cells and [size] in pixels. */
private class Lines(val cells: List<Cell>, val font: String, val size: Double, val space: Double, val language: String)

private const val WIDTH = 1080.0
private const val MARGIN = 40.0
private const val PAD = 56.0
private const val READING = 34.0

/** Hands the picture to the browser to send, or saves it where that is not possible. */
fun Model.share(card: Card) = picture(card).toBlob({ blob ->
    if (blob != null) {
        val file = File(arrayOf(blob), "chucken.png", FilePropertyBag(type = "image/png"))
        val content = js("({})")
        content.files = arrayOf(file)
        val browser = window.navigator.asDynamic()
        // Closing the choice of apps is an error to the browser, but not to us.
        if (browser.canShare && browser.canShare(content)) browser.share(content).catch { _: dynamic -> } else save(blob, "chucken.png")
    }
}, "image/png")

/** Hands a text to the browser to send, or saves it where that is not possible. */
fun send(text: String) {
    val content = js("({})")
    content.text = text
    val browser = window.navigator.asDynamic()
    if (browser.canShare && browser.canShare(content)) browser.share(content).catch { _: dynamic -> } else save(Blob(arrayOf(text), BlobPropertyBag("text/plain")), "chucken-problems.txt")
}

private fun save(blob: Blob, name: String) {
    val address = URL.createObjectURL(blob)
    (document.createElement("a") as HTMLAnchorElement).apply { href = address; download = name }.click()
    window.setTimeout({ URL.revokeObjectURL(address) }, 60_000)
}

private fun Model.picture(card: Card): HTMLCanvasElement {
    val style = window.getComputedStyle(document.documentElement!!)
    fun color(name: String) = style.getPropertyValue("--$name").trim()
    val plain = window.getComputedStyle(document.body!!).fontFamily
    val han = document.querySelector(".cards .han")?.let { window.getComputedStyle(it as HTMLElement).fontFamily } ?: plain
    fun tone(tone: Int?, ink: String) = if (tone == null || !settings.toneColors) ink else color("t$tone")
    fun words(text: String, size: Double, ink: String, weight: Int = 400) =
        Lines(text.split(' ').map { Cell(it, ink) }, "$weight ${size}px $plain", size, size * 0.27, "en")

    val cantonese = color("canto-ink").let { ink ->
        val syllables = Romanization.align(card.cantonese, card.jyutping, settings.yale)
        val tones = Romanization.tones(card.cantonese, card.jyutping)
        if (syllables == null) listOf(
            Lines(card.cantonese.map { Cell("$it", ink) }, "700 88px $han", 88.0, 0.0, "zh-HK"),
            words(Romanization.show(card.jyutping, settings.yale), 40.0, ink),
        ) else listOf(Lines(syllables.mapIndexed { i, it -> Cell(it.text, tone(tones?.get(i), ink), it.reading) }, "700 88px $han", 88.0, 18.0, "zh-HK"))
    }
    val meaning = color("mando-ink").let { ink ->
        val mandarin = card.mandarin(settings)
        listOfNotNull(
            card.english(settings).takeIf { it.isNotEmpty() }?.let { words(it, 50.0, ink, 500) },
            mandarin.takeIf { it.isNotEmpty() }?.let {
                Lines(characters(it, card.pinyin, ink) { tone -> tone(tone, ink) }, "700 72px $han", 72.0, 0.0, if (settings.traditionalMandarin) "zh-TW" else "zh-CN")
            },
            card.pinyin.takeIf { mandarin.isNotEmpty() && it.isNotEmpty() }?.let { words(it, 42.0, ink) },
            card.note(settings).takeIf { it.isNotEmpty() }?.let { words(it, 34.0, ink) },
        )
    }
    val panels = listOf("canto-panel" to cantonese, "mando-panel" to meaning).let { if (session.front == Lang.Cantonese) it else it.reversed() }

    val canvas = document.createElement("canvas") as HTMLCanvasElement
    val pen = canvas.getContext("2d") as CanvasRenderingContext2D
    val heights = panels.map { (_, lines) -> 2 * PAD + lines.sumOf { pen.write(it, 0.0, draw = false) } + 28 * (lines.size - 1) }
    canvas.width = WIDTH.toInt()
    // This also forgets how the pen was set.
    canvas.height = (2 * MARGIN + heights.sum() + 12).toInt()
    pen.fillStyle = color("page")
    pen.fillRect(0.0, 0.0, WIDTH, canvas.height.toDouble())
    var top = MARGIN
    panels.forEachIndexed { i, (panel, lines) ->
        pen.fillStyle = color(panel)
        pen.asDynamic().beginPath()
        pen.asDynamic().roundRect(MARGIN, top, WIDTH - 2 * MARGIN, heights[i], if (i == 0) arrayOf(64, 64, 20, 20) else arrayOf(20, 20, 64, 64))
        pen.fill()
        var y = top + PAD
        for (line in lines) y += pen.write(line, y, draw = true) + 28
        top += heights[i] + 12
    }
    return canvas
}

/** One by one in the colours of their tones, each with the punctuation after it. */
private fun characters(text: String, pinyin: String, ink: String, color: (Int?) -> String): List<Cell> {
    val tones = HashMap<Int, Int?>()
    Romanization.tokens(text).zip(Romanization.mandarinTones(text, pinyin).orEmpty()).forEach { (place, tone) ->
        // As on the card, Mandarin's third tone looks like the low one of Cantonese.
        for (i in place) tones[i] = if (tone == 3) 6 else tone
    }
    return buildList {
        text.forEachIndexed { i, char ->
            val last = lastOrNull()
            when {
                last != null && char in "，。？！、：；…”’）" -> this[lastIndex] = Cell(last.text, last.color, punctuation = last.punctuation + char, ink = ink)
                last != null && char.code < 128 && text[i - 1].code < 128 -> this[lastIndex] = Cell(last.text + char, last.color)
                else -> add(Cell("$char", color(tones[i])))
            }
        }
    }
}

/** Writes [lines] from [top] on, or only measures them. Returns their height. */
private fun CanvasRenderingContext2D.write(lines: Lines, top: Double, draw: Boolean): Double {
    val left = MARGIN + PAD
    val room = WIDTH - 2 * left
    val readings = lines.cells.any { it.reading.isNotEmpty() }
    val height = lines.size * 1.25 + if (readings) READING * 1.5 else 0.0
    val reading = "500 ${READING}px ${window.getComputedStyle(document.body!!).fontFamily}"
    asDynamic().lang = lines.language
    var x = 0.0
    var y = top
    for (cell in lines.cells) {
        font = lines.font
        val character = measureText(cell.text).width
        val text = character + measureText(cell.punctuation).width
        font = reading
        val width = maxOf(text, if (cell.reading.isEmpty()) 0.0 else measureText(cell.reading).width)
        if (x > 0 && x + width > room) {
            x = 0.0
            y += height
        }
        if (draw) {
            fillStyle = cell.color
            fillText(cell.reading, left + x + (width - measureText(cell.reading).width) / 2, y + lines.size * 1.25 + READING)
            font = lines.font
            fillText(cell.text, left + x + (width - text) / 2, y + lines.size)
            fillStyle = cell.ink
            fillText(cell.punctuation, left + x + (width - text) / 2 + character, y + lines.size)
        }
        x += width + lines.space
    }
    return y - top + height
}
