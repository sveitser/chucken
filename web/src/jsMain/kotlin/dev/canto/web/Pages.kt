package dev.canto.web

import dev.canto.CardFont
import dev.canto.DayStats
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.Settings
import dev.canto.Stats
import dev.canto.Study
import dev.canto.ThemeMode
import dev.canto.accents
import kotlin.js.Date
import kotlin.math.abs
import kotlin.math.roundToInt
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement

private fun Model.duration(millis: Long) = strings.duration((millis / 60_000.0).roundToInt(), millis > 0)

/** What is left today, what is done today, and where to go. */
fun Model.homePage(): HTMLElement {
    val stats = stats()
    val today = stats.days.last()
    val left = session.queue.size
    val new = session.queue.count { it.key !in session.reviews }
    fun big(colors: String, id: String, title: String?, vararg content: Any?, onClick: () -> Unit) =
        button("panel $colors", id, div("", *content), title?.let { div("row title", span("grow", it), Icon.Next()) }, onClick = onClick)
    return div(
        "screen",
        node("header", "", node("h1", "grow", "Chucken"), button("round", "settings", Icon.Tune(), label = strings.settings) { go("settings") }),
        when {
            left > 0 -> big("canto grow more", "study", strings.study, figure(left, strings.left), strings.makeup(left - new, new)) { go("study") }
            moreNew -> big("tick grow more", "study", strings.learnMore(Study.MORE), div("display", strings.done)) { learnMore(); go("study") }
            else -> div("panel tick grow more", div("display", strings.done))
        },
        button("wide title", "topics", Icon.Topic(), span("grow", settings.topic?.let(strings::topic) ?: strings.allTopics), Icon.Next()) { go("topics") },
        button("wide title", "tones", Icon.Tones(), span("grow", strings.tones), Icon.Next()) { go("tones") },
        button("wide title", "road", Icon.Road(), span("grow", strings.road), Icon.Next()) { go("road") },
        big("mando grow", "stats", strings.stats, figure(today.reviews, strings.answersToday(today.reviews)), strings.today(duration(today.millis), stats.streak)) { go("stats") },
        node("footer", "", link("Android app", "https://github.com/sveitser/chucken/releases/latest"), " · ", link("GitHub", "https://github.com/sveitser/chucken")),
    )
}

/** What to study and to hear on the road: everything, or the cards about one topic. */
fun Model.topicsPage() = div(
    "screen", bar(node("h1", "", strings.topic)),
    div("topics", topics.map { (topic, count) ->
        val on = topic == settings.topic
        button(if (on) "topic on" else "topic", "topic-$topic", span("grow", topic?.let(strings::topic) ?: strings.allTopics), span("small", strings.cardCount(count)), setUp = { setAttribute("aria-pressed", "$on") }) {
            change { it.withTopic(topic) }
            go("")
        }
    }),
)

private fun figure(number: Int, unit: String) = div("figure", span("display", number), " ", unit)

private fun link(text: String, to: String) = node("a", "", text) { setAttribute("href", to) }

fun Model.statsPage(): HTMLElement {
    val stats = stats()
    val today = stats.days.last()
    fun tile(label: String, value: String, detail: String) = div("tile", div("soft", label), div("value", value), div("soft", detail))
    return div(
        "screen", bar(node("h1", "", strings.stats)),
        div(
            "panel canto", div("title", strings.vocabulary), figure(stats.words, strings.words(stats.words)),
            div("", strings.share((100 * stats.speech).roundToInt())),
            // One day is no line.
            if (stats.growth.size > 1) stats.growth.let { points ->
                growth(points, strings.growth(points.first().second, date(points.first().first), points.last().second)) { "$it ${strings.words(it)}" }
            } else div("", strings.growthLater),
        ),
        button("wide title", "stats-tones", Icon.Tones(), span("grow", strings.tones), Icon.Next()) { go("stats-tones") },
        div(
            "tiles",
            tile(strings.studied, "${stats.studied}", strings.ofCards(stats.cards)),
            tile(strings.time, duration(stats.millis), strings.timeToday(duration(today.millis))),
            tile(strings.streak, strings.days(stats.streak), if (today.reviews > 0) strings.todayIncluded else strings.todayMissing),
            tile(strings.knew, if (stats.reviews == 0) "–" else "${(100.0 * stats.ticks / stats.reviews).roundToInt()}%", strings.ofAnswers(stats.reviews)),
            tile(strings.solid, "${stats.solid}", strings.solidDetail),
            tile(strings.due, "${stats.dueTomorrow}", strings.dueDetail),
        ),
        days(stats),
    )
}

internal fun Model.date(day: Long) = Date(day * 86_400_000.0).let { strings.day(it.getUTCMonth() + 1, it.getUTCDate()) }

/** A number by day. Pointing at the graph shows a day. [guide] is a line at a height, with what it says. */
internal fun Model.growth(points: List<Pair<Long, Int>>, described: String, top: Int = points.maxOf { it.second }, guide: Pair<Int, String>? = null, value: (Int) -> String): HTMLElement {
    val (width, height) = 400.0 to 120.0
    val (first, last) = points.first().first to points.last().first
    val most = top.coerceAtLeast(1)
    fun x(i: Int) = 7 + (width - 14) * (points[i].first - first).toDouble() / (last - first).toDouble()
    fun high(number: Int) = height - (height - 14) * number / most
    fun y(i: Int) = high(points[i].second)
    val line = points.indices.joinToString(" ") { "${x(it)},${y(it)}" }
    val chosen = span()
    val graph = div("graph") {
        setAttribute("role", "img")
        setAttribute("aria-label", described)
        innerHTML = """<svg viewBox="0 0 $width $height" preserveAspectRatio="none"><polygon points="${x(0)},$height $line ${x(points.lastIndex)},$height" fill="currentColor" opacity=".1"/>""" +
            """<polyline points="$line" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" vector-effect="non-scaling-stroke"/></svg><i></i>"""
        guide?.let { (at, says) -> insertBefore(div("guide small", says) { style.top = "${100 * high(at) / height}%" }, lastElementChild) }
    }
    val dot = graph.lastElementChild as HTMLElement
    fun choose(i: Int) {
        dot.style.left = "${100 * x(i) / width}%"
        dot.style.top = "${100 * y(i) / height}%"
        chosen.textContent = if (i == points.lastIndex) "" else "${date(points[i].first)}: ${value(points[i].second)}"
    }
    choose(points.lastIndex)
    graph.asDynamic().onpointermove = { event: dynamic ->
        val box = graph.getBoundingClientRect()
        val day = first.toDouble() + (event.clientX as Double - box.left) / box.width * (last - first).toDouble()
        choose(points.indices.minBy { abs(points[it].first.toDouble() - day) })
    }
    graph.onmouseleave = { choose(points.lastIndex) }
    return div("", graph, div("row spread small", span("", date(first)), chosen, span("", strings.today)))
}

/** Answers per day. Pointing at a bar shows its figures, which are today's at first. */
private fun Model.days(stats: Stats): HTMLElement {
    val days = stats.days
    val most = days.maxOf { it.reviews }.coerceAtLeast(1)
    val heading = div("title")
    fun name(day: DayStats) = if (day == days.last()) strings.today else date(day.day)
    fun choose(day: DayStats) {
        heading.textContent = "${name(day)}: ${strings.answers(day.reviews)}, ${duration(day.millis)}"
    }
    choose(days.last())
    return div(
        "tile", div("soft", strings.answersADay), heading,
        div("bars", days.map { day ->
            div("", div { style.height = if (day.reviews == 0) "0" else "${maxOf(4.0, 100.0 * day.reviews / most)}%" }) {
                title = "${name(day)}: ${strings.answers(day.reviews)}"
                onmouseenter = { choose(day) }
                onclick = { choose(day) }
            }
        }),
        div("row spread small soft", span("", name(days.first())), span("", strings.today)),
    )
}

/** After how many right answers only the sound is left. Only stored once let go of. */
private fun Model.soundAfter(): List<HTMLElement> {
    val says = span()
    val detail = div("small soft")
    val slider = node("input", "slider") {
        this as HTMLInputElement
        id = "sound-after"
        type = "range"
        min = "0"
        max = "${Settings.NEVER}"
        value = "${settings.soundAfter}"
        fun moved() = settings.copy(soundAfter = value.toInt())
        fun say() {
            says.textContent = strings.soundAfter(moved().soundAfter)
            detail.textContent = strings.learnedOn(moved().learnedOn)
            setAttribute("aria-valuetext", says.textContent.orEmpty())
        }
        setAttribute("aria-label", strings.soundOnly)
        say()
        oninput = { say() }
        onchange = { change { moved() } }
    }
    return listOf(div("setting", span("grow", strings.soundOnly), says, slider, div("row spread small soft ends", span("", strings.always), span("", strings.never)), detail))
}

/** How long the result of a tone shows. Only stored once let go of. */
private fun Model.toneTime(): HTMLElement {
    val says = span("", strings.seconds(settings.toneSeconds))
    val slider = node("input", "slider") {
        this as HTMLInputElement
        id = "tone-seconds"
        type = "range"
        min = "${Settings.TONE_SECONDS_LEAST}"
        max = "${Settings.TONE_SECONDS_MOST}"
        step = "0.1"
        value = "${settings.toneSeconds}"
        fun moved() = settings.withToneSeconds(value.toFloat())
        fun say() {
            says.textContent = strings.seconds(moved().toneSeconds)
            setAttribute("aria-valuetext", says.textContent.orEmpty())
        }
        setAttribute("aria-label", strings.toneSeconds)
        say()
        oninput = { say() }
        onchange = { change { moved() } }
    }
    return div("setting", span("grow", strings.toneSeconds), says, slider)
}

private fun Model.syncRows(): List<HTMLElement> {
    val state = sync.state
    val text = span("grow", strings.syncDevices, div("small soft", if (state == null) strings.syncOff else strings.syncState(state)))
    return listOf(
        div("setting", text, if (state == null) null else button("option", "sync-off", strings.stop) { sync.turnOff() }),
        button("setting", "sync-code", span("grow", strings.showCode), Icon.Next()) { showCode() },
    )
}

private fun Model.showCode() {
    val sheet = showDialog(div("invitation", code(sync.invite()), div("", strings.showCodeHow)))
    sync.onConnected = { if (sheet.isConnected) sheet.firstElementChild!!.textContent = strings.connected }
}

fun Model.settingsPage(): HTMLElement {
    fun group(title: String, vararg rows: Any?) = node("section", "tile", node("h2", "", title), *rows)
    fun <T> choice(title: String, options: List<T>, selected: T, label: (T) -> String, detail: String? = null, set: Settings.(T) -> Settings) = div(
        "setting", span("grow", title, detail?.let { div("small soft", it) }),
        div("options", options.map { option ->
            button(if (option == selected) "option on" else "option", "$title-$option", label(option), setUp = { setAttribute("aria-pressed", "${option == selected}") }) {
                change { it.set(option) }
            }
        }),
    )
    fun switch(title: String, on: Boolean, detail: String? = null, set: Settings.(Boolean) -> Settings) =
        button("setting", title, span("grow", title, detail?.let { div("small soft", it) }), span("switch"), setUp = { setAttribute("role", "switch"); setAttribute("aria-checked", "$on") }) { change { it.set(!on) } }
    val s = settings
    return div(
        "screen", bar(node("h1", "", strings.settings)),
        group(strings.sync, syncRows()),
        group(
            strings.appearance,
            choice(strings.language, Interface.entries, s.language, Interface::label) { copy(language = it) },
            choice(strings.theme, ThemeMode.entries, s.theme, strings::theme) { copy(theme = it) },
            div("setting", span("grow", strings.colors), div("options", themes.map { theme ->
                val colors = theme.accents(dark = false)?.run { listOf(cantonesePanel, mandarinPanel, tickPanel).map { it.css } } ?: listOf("#ffc4ea", "#a8f4ff", "#d3ff6b")
                val on = theme == s.colors || theme == themes.first() && s.colors !in themes
                button(if (on) "swatch on" else "swatch", "theme-$theme", label = strings.colors(theme), setUp = {
                    setAttribute("aria-pressed", "$on")
                    style.background = "conic-gradient(${colors[0]} 0 33%, ${colors[1]} 0 67%, ${colors[2]} 0)"
                }) { change { it.copy(colors = theme) } }
            })),
        ),
        group(
            strings.card,
            choice(strings.front, Lang.sides, s.front, { if (it == Lang.Mandarin && !s.mandarin) strings.english else strings.lang(it) }) { copy(front = it) },
            div("setting", span("grow", strings.meaning), div("options", listOf(Lang.English to s.english, Lang.Mandarin to s.mandarin).map { (lang, on) ->
                button(if (on) "option on" else "option", "meaning-$lang", if (lang == Lang.English) strings.english else strings.lang(lang), setUp = { setAttribute("aria-pressed", "$on") }) {
                    // One of them always stays on.
                    change { old -> (if (lang == Lang.English) old.copy(english = !on) else old.copy(mandarin = !on)).takeIf { it.english || it.mandarin } ?: old }
                }
            })),
            choice(strings.romanization, listOf(false, true), s.yale, { if (it) "Yale" else "Jyutping" }) { copy(yale = it) },
            choice(strings.font, CardFont.entries, s.font, { when (it) { CardFont.Sans -> "黑體"; CardFont.Serif -> "宋體"; CardFont.Kai -> "楷體" } }) { copy(font = it) },
            choice(strings.script, listOf(false, true), s.traditionalMandarin, { if (it) "繁體" else "简体" }) { copy(traditionalMandarin = it) },
            switch(strings.toneColors, s.toneColors) { copy(toneColors = it) },
        ),
        group(
            strings.learning,
            soundAfter(),
            choice(strings.newPerDay, listOf(5, 10, 20), s.newPerDay, { "$it" }) { copy(newPerDay = it) },
            switch(strings.mixTones, s.mixTones, strings.mixTonesDetail) { copy(mixTones = it) },
            choice(strings.fourTones, listOf(true, false), s.fourTones, { if (it) "4" else "6" }, strings.fourTonesDetail) { copy(fourTones = it) },
            toneTime(),
            choice(strings.speed, listOf(0.6f, 0.8f, 1f), s.speed, { "${(it * 10).roundToInt() / 10.0}×" }) { copy(speed = it) },
            switch(strings.autoSpeak, s.autoSpeak) { copy(autoSpeak = it) },
        ),
        if (problems.isEmpty()) null else group(
            strings.problems,
            div(
                "setting", span("grow", strings.problems(problems.size)),
                button("option", "clear-problems", strings.clear) { clearProblems() }, button("option", "export-problems", strings.export) { send(exportProblems()) },
            ),
        ),
    )
}
