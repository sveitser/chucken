package dev.canto.web

import dev.canto.Trend
import dev.canto.Picked
import org.w3c.dom.HTMLElement

/** The places of the pages about one tone, 1 to 6. */
val TONE_PAGES = List(6) { "stats-tone-${it + 1}" }

private val Trend.percent get() = now?.let { "$it%" } ?: "–"

/** How well each tone is told apart, in single sounds or in sentences. */
fun Model.toneStatsPage(): HTMLElement {
    val listening = toneStatsOf ?: settings.listening
    val hearing = stats().tones.of(listening)
    val points = hearing.all.points
    val now = hearing.all.now
    return div(
        "screen", bar(node("h1", "", strings.tones), back = "stats"),
        div("options", listOf(true, false).map { on ->
            button(if (listening == on) "option on" else "option", "of-$on", if (on) strings.listening else strings.sentences, setUp = { setAttribute("aria-pressed", "${listening == on}") }) { showToneStats(on) }
        }),
        div(
            "panel canto", div("title", strings.right),
            if (now == null) div("", strings.tonesLater) else div("figure", span("display", "$now%"), " ", strings.ofLast(hearing.all.count)),
            // One day is no line.
            if (points.size > 1) points.first().let { (since, was) ->
                div(
                    "", div("", strings.percentOn(was, date(since))),
                    growth(points, strings.percents(was, date(since), now!!), top = 100, guide = hearing.guess to strings.guessing(hearing.guess)) { "$it%" },
                )
            } else if (now != null) div("", strings.guessing(hearing.guess)) else null,
        ),
        div("tile", div("soft", strings.eachTone), hearing.tones.mapIndexed { i, trend ->
            button(
                "tone-row", TONE_PAGES[i], contours(listOf(i + 1)), span("grow", div("title", "${i + 1}"), div("small soft", strings.toneNames[i])),
                lines(listOf(Line("", trend, "soft")), labels = false), span("title percent", trend.percent), Icon.Next(),
            ) { go(TONE_PAGES[i]) }
        }),
    )
}

/** One tone in both ways to practise, and what it is mistaken for. */
fun Model.oneTonePage(tone: Int): HTMLElement {
    val stats = stats().tones
    val both = listOf(Line(strings.listening, stats.sounds.tones[tone - 1], "sounds"), Line(strings.sentences, stats.sentences.tones[tone - 1], "sentences"))
    val drawn = both.filter { it.trend.points.size > 1 }
    val picked = listOf(true, false).map { it to stats.of(it).picked[tone - 1] }.filter { it.second.isNotEmpty() }
    fun detail(trend: Trend) = trend.points.firstOrNull()?.takeIf { trend.points.size > 1 }?.let { (day, was) -> strings.percentOn(was, date(day)) }
        ?: if (trend.now != null) strings.ofLast(trend.count) else strings.tonesLater
    return div(
        "screen", bar(node("h1", "", strings.toneTitle(tone)), back = "stats-tones"),
        div("tiles", both.map { div("tile", div("row", span("dot ${it.color}"), it.name), div("value", it.trend.percent), div("soft", detail(it.trend))) }),
        if (drawn.isEmpty()) null else div(
            "tile", div("soft", strings.rightOverTime), lines(drawn, labels = true),
            div("row spread small soft scaled", span("", date(drawn.minOf { it.trend.points.first().first })), span("", strings.today)),
        ),
        picked.map { (listening, choices) -> div("tile", div("soft", strings.pickedFor(tone, listening)), choices.map(::choice)) },
        if (picked.isEmpty()) div("tile", div("soft", strings.pickedFor(tone, settings.listening)), div("", strings.pickedLater)) else null,
    )
}

/** What was chosen, with a bar for how often. */
private fun Model.choice(choice: Picked) = div(
    "picked", contours(choice.tones), span("", "${choice.tones.joinToString(" / ")} ${strings.toneName(choice.tones)}"),
    div("track", div(if (choice.right) "right" else "") { style.width = "${maxOf(2, choice.percent)}%" }), span("percent", "${choice.percent}%"),
)

private class Line(val name: String, val trend: Trend, val color: String)

/** Percent over time, with a scale and names if there is room for [labels]. */
private fun Model.lines(lines: List<Line>, labels: Boolean): HTMLElement {
    val drawn = lines.filter { it.trend.points.isNotEmpty() }
    return div(if (labels) "lines labelled" else "lines") {
        if (labels) {
            setAttribute("role", "img")
            setAttribute("aria-label", drawn.joinToString { it.name + ": " + strings.percents(it.trend.points.first().second, date(it.trend.points.first().first), it.trend.now!!) })
        } else setAttribute("aria-hidden", "true")
        if (drawn.isEmpty()) return@div
        val (first, last) = drawn.minOf { it.trend.points.first().first } to drawn.maxOf { it.trend.points.last().first }
        fun x(day: Long) = if (last == first) 100.0 else 100.0 * (day - first).toDouble() / (last - first).toDouble()
        val graph = drawn.joinToString("") { line ->
            """<polyline class="${line.color}" points="${line.trend.points.joinToString(" ") { "${x(it.first)},${100 - it.second}" }}" vector-effect="non-scaling-stroke"/>"""
        }
        innerHTML = """<div><svg viewBox="0 0 100 100" preserveAspectRatio="none">$graph</svg></div>"""
        val plot = firstElementChild as HTMLElement
        if (labels) for (percent in listOf(0, 50, 100)) plot.insertBefore(div("scale small soft", "$percent%") { style.top = "${100 - percent}%" }, plot.firstChild)
        val byHeight = drawn.sortedByDescending { it.trend.now }
        for ((i, line) in byHeight.withIndex()) {
            val height = 100 - line.trend.now!!
            plot.appendChild(node("i", line.color) { style.top = "$height%" })
            // The upper one above its line, the lower one below, so that they stay apart.
            if (labels) plot.appendChild(span(if (i == 0 && height >= 15) "name above small" else "name small", line.name).also { it.style.top = "$height%" })
        }
    }
}
