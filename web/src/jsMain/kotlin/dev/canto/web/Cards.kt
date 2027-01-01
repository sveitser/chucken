package dev.canto.web

import dev.canto.Card
import dev.canto.Drill
import dev.canto.Faded
import dev.canto.Lang
import dev.canto.Romanization
import dev.canto.Shows
import dev.canto.Study
import dev.canto.TonePractice
import dev.canto.ToneQuestion
import dev.canto.Contour
import dev.canto.isFlagged
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement

fun Model.bar(title: Any?, vararg actions: Any?, back: String = "") = node(
    "header", "", button("round", "back", Icon.Back(), label = strings.back) { go(back) }, title, *actions,
)

fun Model.studyPage(): HTMLElement {
    val session = session
    val card = session.current
    val left = session.queue.size
    val undo = button("round", "undo", Icon.Undo(), label = strings.undo, setUp = { if (!canUndo) setAttribute("disabled", "") }) { undo() }
    tones?.let { practice ->
        val progress = div("progress", div { style.width = "${100.0 * session.done / (session.done + left).coerceAtLeast(1)}%" })
        return div("screen", bar(progress, span("soft", strings.leftToday(left))), toneAsked(practice))
    }
    if (card == null) return div(
        "screen", bar(span("grow"), undo),
        div("panel tick grow", div("display", strings.done), div("", strings.reviewed(session.done) + nextReview?.let(strings::nextReview).orEmpty())),
        if (moreNew) button("wide primary", "more", strings.learnMore(Study.MORE)) { learnMore(); startStudy() } else null,
        button("wide", "stats", strings.seeStats) { go("stats") },
    )
    // Only with the answer, as it is there to be asked about.
    val share = button("round", "share", Icon.Share(), label = strings.share, setUp = { if (!revealed) setAttribute("disabled", "") }) { share(card) }
    val progress = div("progress", div { style.width = "${100.0 * session.done / (session.done + left)}%" })
    return div(
        "screen", bar(progress, span("soft", strings.leftToday(left)), undo, share),
        panels(card, session.front, revealed, onLookUp = { lookUp(card, it) }, faded = faded) { play(card, it) },
        if (revealed) {
            div(
                "grades",
                button("cross", "cross", Icon.Cross(48), span("", strings.soon), if (faded?.helps == true) span("small", strings.thenMore) else null, label = strings.cross) { grade(false) },
                button("tick", "tick", Icon.Tick(48), span("", strings.inDays(wait)), faded?.then?.let { span("small", strings.then(it)) }, label = strings.tick) { grade(true) },
            )
        } else button("reveal", "reveal", if (session.front == Lang.Cantonese) strings.showMeaning else strings.showCantonese) { reveal() },
    )
}

/** The front of [card], and below it the answer once that shows. */
fun Model.panels(card: Card, front: Lang, revealed: Boolean, onLookUp: ((Int) -> Unit)?, practice: TonePractice? = null, faded: Faded? = null, onlyHeard: Boolean = false, syllable: HTMLElement? = null, under: String? = null, onPlay: (Lang) -> Unit): HTMLElement {
    fun panel(side: Lang, small: Boolean): HTMLElement {
        val speaks = settings.speaks(side) && sound.canSay(side, card, settings)
        val fades = faded.takeIf { side == Lang.Cantonese }
        val ear = onlyHeard || fades?.shows == Shows.Sound && !revealed
        val content = when {
            ear && syllable != null -> div("sounding", syllable, span("ear", Icon.Speak(64)))
            ear -> span("ear", Icon.Speak(88))
            side == Lang.Cantonese -> cantonese(card, small, onLookUp.takeIf { revealed }, practice, faded, revealed)
            else -> meaning(card, small)
        }
        val stage = if (fades == null || revealed) null else div("stage", div("left", div { style.width = "${100 * fades.left}%" }), strings.shows(fades.shows))
        val note = card.note(settings).takeIf { side != front && it.isNotEmpty() }?.let { div("note", it) } ?: under?.let { div("under", it) { lang = "zh-HK" } }
        return div("panel ${if (side == Lang.Cantonese) "canto" else "mando"}${if (small) "" else " grow"}${if (stage == null) "" else " fades"}", content, note, stage, if (speaks && !ear) Icon.Speak(28) else null) {
            setAttribute("data-side", side.name)
            if (speaks) {
                classList.add("speaks")
                setAttribute("role", "button")
                setAttribute("aria-label", strings.playLang(side))
                tabIndex = 0
                onclick = { onPlay(side) }
            }
        }
    }
    val answer = if (front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese
    return div("cards", panel(front, small = revealed), if (revealed) panel(answer, small = false) else null)
}

/** Every character with its reading below it. */
private fun Model.cantonese(card: Card, small: Boolean, onLookUp: ((Int) -> Unit)?, practice: TonePractice? = null, faded: Faded? = null, revealed: Boolean = false): HTMLElement {
    val syllables = Romanization.align(card.cantonese, card.jyutping, settings.yale)
        ?: return div("", div("han", card.cantonese), div("", Romanization.show(card.jyutping, settings.yale)))
    val tones = Romanization.tones(card.cantonese, card.jyutping)
    return div("syllables", syllables.mapIndexed { i, syllable ->
        val asked = practice?.question?.let { if (practice.picked == null) it else it.shown }?.takeIf { it.at == i }
        val open = asked != null && practice.picked == null
        val hidden = faded.takeIf { !revealed }
        // The answer marks what was hidden, unless that was everything.
        val told = asked != null && !open || revealed && faded != null && faded.shows != Shows.Sound && i in faded.characters
        val toneless = open || hidden != null && i in hidden.tones
        span(
            if (open) "syllable asked" else if (told) "syllable asked told" else "syllable",
            // As wide as what it is in place of.
            if (hidden != null && i in hidden.characters) span("han gone", "\u3000".repeat(if (syllable.reading.isEmpty()) (syllable.text.length + 1) / 2 else 1))
            else span(if (toneless) "han" else "han t${tones?.get(i) ?: ""}", syllable.text),
            if (hidden != null && i in hidden.readings) span("reading gone", "\u00a0")
            else span("reading", if (open) asked.open(settings.yale) else if (toneless) syllable.toneless else syllable.reading),
        ) {
            // Letters are not in the dictionary. Tapping those plays the card.
            if (onLookUp != null && syllable.reading.isNotEmpty()) onclick = {
                it.stopPropagation()
                onLookUp(i)
            }
        }
    }) { lang = "zh-HK"; size(syllables.size, small) }
}

private fun Model.meaning(card: Card, small: Boolean): HTMLElement {
    val mandarin = card.mandarin(settings)
    return div(
        "meaning",
        card.english(settings).takeIf { it.isNotEmpty() }?.let { div("english", it) },
        if (mandarin.isEmpty()) null else div("han", toned(mandarin, Romanization.mandarinTones(mandarin, card.pinyin)) { if (it == 3) 6 else it }) {
            lang = if (settings.traditionalMandarin) "zh-TW" else "zh-CN"
        },
        if (mandarin.isEmpty()) null else div("pinyin", card.pinyin),
    ) { size(maxOf(mandarin.length, card.english(settings).length / 3), small) }
}

/** [text] with its characters in the colours of their [tones]. Mandarin's tones look like the Cantonese ones of the same melody. */
private fun toned(text: String, tones: List<Int?>?, color: (Int) -> Int = { it }): List<Any> {
    var at = 0
    return buildList {
        for ((place, tone) in Romanization.tokens(text).zip(tones.orEmpty())) {
            add(text.substring(at, place.first))
            add(span(tone?.let { "t${color(it)}" }.orEmpty(), text.substring(place)))
            at = place.last + 1
        }
        add(text.substring(at))
    }
}

/** Short sentences get larger characters. */
private fun HTMLElement.size(count: Int, small: Boolean) {
    val rem = when { count <= 4 -> 4.5; count <= 9 -> 3.4; count <= 16 -> 2.7; count <= 25 -> 2.2; else -> 1.8 }
    style.setProperty("--size", "${if (small) maxOf(1.7, rem * 0.7) else rem}rem")
}

/** The words of [card] with their meanings, opened at the one that syllable [at] belongs to. */
private fun Model.lookUp(card: Card, at: Int) {
    val list = div("words", div("soft", strings.loading))
    val sheet = showDialog(list)
    MainScope().launch {
        val words = try {
            words(card)
        } catch (e: Throwable) {
            console.warn("No dictionary: ${e.message}")
            sheet.asDynamic().close()
            return@launch
        }
        val rows = words.map { word ->
            div(
                if (at in word.from..<word.to) "word chosen" else "word",
                div("", span("han", toned(word.text, Romanization.tones(word.text, word.reading))) { lang = "zh-HK" }, span("soft", Romanization.show(word.reading, settings.yale))),
                div("", word.meanings.joinToString("; ").ifEmpty { strings.notInDictionary }),
            )
        }
        list.replaceChildren(*rows.toTypedArray())
        rows.find { it.classList.contains("chosen") }?.scrollIntoView(js("({ block: 'center' })"))
    }
}

private fun HTMLElement.replaceChildren(vararg children: HTMLElement) {
    innerHTML = ""
    children.forEach(::appendChild)
}

/** One tone after another, for as long as you like. */
fun Model.tonesPage(): HTMLElement {
    val practice = tones
    val score = practice?.takeIf { it.total > 0 }?.let { span("soft", strings.toneScore(it.right, it.total)) }
    val title = if (settings.drill != Drill.Sentences) strings.tones else strings.tones(settings.topic)
    val modes = drills("drill", settings.drill) { drill -> change { it.copy(drill = drill) } }
    val hear = if (settings.drill != Drill.Words) null else oneOf("whole", listOf(false, true), settings.wholeWord, { if (it) strings.wholeWord else strings.alone }) { on -> change { it.copy(wholeWord = on) } }
    val question = practice?.question?.takeIf { practice.picked != null }
    val flagged = question?.isFlagged(problems) == true
    // Always there, so that nothing moves.
    val back = button("round", "look-back", Icon.Previous(), label = strings.lookBack, setUp = { if (!canLookBack) setAttribute("disabled", "") }) { lookBack() }
    val flag = button(if (flagged) "round flagged" else "round", "flag", if (flagged) Icon.Flagged() else Icon.Flag(), label = if (flagged) strings.flaggedTone else strings.flagTone, setUp = { if (question == null) setAttribute("disabled", "") }) { question?.let { flag(it) } }
    return div("screen", bar(node("h1", "grow", title), score, back, flag), modes, hear, practice?.let { toneAsked(it) })
}

/** What to practise tones with. */
fun Model.drills(id: String, chosen: Drill, onChoose: (Drill) -> Unit) =
    oneOf(id, Drill.entries, chosen, strings::drill, onChoose).also { it.setAttribute("aria-label", strings.toneAsks) }

/** Buttons that have all the width, of which one is on. */
private fun <T> oneOf(id: String, options: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) = div("options one-of", options.map { option ->
    button(if (option == chosen) "option on" else "option", "$id-$option", label(option), setUp = { setAttribute("aria-pressed", "${option == chosen}") }) { onChoose(option) }
}) { setAttribute("role", "group") }

/** How the pitch of tones goes, each in its colour. */
fun contours(tones: List<Int>) = span("contour") {
    val lines = tones.joinToString("") { tone -> Contour.all[tone - 1].let { """<path class="t$tone" stroke="currentColor" d="M5 ${it.from}L35 ${it.to}"/>""" } }
    setAttribute("aria-hidden", "true")
    innerHTML = """<svg viewBox="0 0 40 22" width="40" height="22" stroke-width="4" stroke-linecap="round">$lines</svg>"""
}

/** The sentence with a tone left out, and what to choose from. */
private fun Model.toneAsked(practice: TonePractice): List<HTMLElement> {
    practice.hello?.let { return meetVoice(it) }
    val question = practice.question ?: return emptyList()
    val picked = practice.picked
    val listens = question.heard != null && picked == null
    val says = when {
        listens -> if (question.drill == Drill.Words) strings.whichWord else strings.whichHeard
        picked == null -> strings.whichTone(question.character)
        !practice.knew -> strings.itsTone(question.answer(settings.yale), question.tone.takeIf { question.drill != Drill.Words })
        question.four || question.heard != null -> strings.rightTone(question.answer(settings.yale), question.tone.takeIf { question.drill != Drill.Words })
        else -> strings.right
    }
    val syllable = if (question.drill != Drill.Words) null else {
        val around = question.around(settings)
        div("display", List(around?.before ?: 0) { span("other") }, question.toneless(settings.yale), List(around?.after ?: 0) { span("other") })
    }
    return listOf(
        panels(if (picked == null) question.card else question.shown.card, Lang.Cantonese, false, null, practice, onlyHeard = listens, syllable = syllable, under = question.under(settings).takeIf { picked != null && question.drill == Drill.Words }) { play(if (listens) question.sound(settings) else question.card, it) },
        div("title says", says) { setAttribute("aria-live", "polite") },
        div("choices of-${question.choices.size}", question.choices.map { tones ->
            val right = picked != null && question.tone in tones
            val wrong = picked in tones && !right
            val mark = if (right) Icon.Tick(22) else if (wrong) Icon.Cross(22) else null
            button(
                "tone" + if (right) " tick" else if (wrong) " cross" else if (question.possible(tones)) "" else " never", "tone-${tones[0]}",
                question.word(tones)?.let { span("sign t${it.tone}", it.character) { lang = "zh-HK" } } ?: contours(tones), span("tone-reading", question.options(tones, settings.yale)),
                if (question.word(tones) == null) span("small", strings.toneName(tones)) else null, mark,
                setUp = { if (picked != null || !question.possible(tones)) setAttribute("disabled", "") },
            ) { pickTone(tones[0]) }
        }),
    ) + listOfNotNull(
        // The panel plays all that is said.
        if (!practice.back) null else div(
            "row look",
            if (question.heard == null) null else button("wide", "alone", Icon.Speak(), strings.onlySyllable) { play(question.heard!!.sound, Lang.Cantonese) },
            button("wide primary", "look-on", strings.lookOn) { lookOn() },
        ),
    )
}

/** Something else by the voice that comes next. */
private fun Model.meetVoice(hello: ToneQuestion) = listOf(
    panels(hello.card, Lang.Cantonese, false, null) { play(hello.card, it) },
    div("title says", strings.voice(hello.heard!!.voice)),
    div("says", strings.voiceHow),
    button("reveal", "met", strings.begin) { metVoice() },
)

/** Hands-free: the card being played, big buttons, and what to play. */
fun Model.roadPage(): HTMLElement {
    val state = road.state.value
    val order = settings.roadOrder.filter(settings::speaks)
    return div(
        "screen", bar(node("h1", "", strings.road(settings.topic))),
        state.card?.let { card -> panels(card, settings.road.first().side, true, null) { road.play() } } ?: div("grow"),
        if (state.silent) div("error", strings.silent) else null,
        div(
            "controls",
            button("round tonal", "previous", Icon.Previous(32), label = strings.previous) { road.previous() },
            if (state.playing) button("round large primary", "play", Icon.Pause(44), label = strings.pause) { road.pause(); sound.stop() }
            else button("round large primary", "play", Icon.Play(44), label = strings.play) { road.play() },
            button("round tonal", "next", Icon.Skip(32), label = strings.next) { road.next() },
        ),
        div("chips", order.map { lang ->
            val plays = lang in settings.road
            button(if (plays) "chip on" else "chip", "road-$lang", strings.lang(lang), setUp = { setAttribute("aria-pressed", "$plays") }) {
                // One that is ticked plays after the others.
                change { old -> old.toggleRoad(lang).let { if (plays) it else it.orderRoad(order - lang + lang) } }
            }
        }),
    )
}
