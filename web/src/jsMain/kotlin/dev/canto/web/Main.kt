package dev.canto.web

import dev.canto.ColorTheme
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.Sync
import dev.canto.ThemeMode
import dev.canto.accents
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import org.w3c.dom.asList
import org.w3c.dom.events.KeyboardEvent

private val page = document.getElementById("page") as HTMLElement
private var model: Model? = null
private val darkness = window.matchMedia("(prefers-color-scheme: dark)")

fun main() {
    val scope = MainScope()
    scope.launch {
        val model = Model.load(scope, ::draw, ::showSpeaking)
        dev.canto.web.model = model
        document.addEventListener("click", { model.sound.unlock() }, js("({ once: true, capture: true })"))
        document.addEventListener("keydown", { model.key(it as KeyboardEvent) })
        window.addEventListener("hashchange", { model.open() })
        darkness.addListener { draw() }
        model.open()
        model.sync.begin()
    }
}

/** From a code that a phone's camera read. The link says it all, so it should not stay in the address or the history. */
private fun Model.askToJoin(link: String) {
    window.history.replaceState(null, "", window.location.pathname)
    open()
    showDialog(div(
        "invitation", div("title", strings.join), div("", strings.joinHow),
        div("options", button("option on", "join-yes", strings.connect) { closeDialog(); sync.join(link); go("settings") }, button("option", "join-no", strings.cancel, onClick = ::closeDialog)),
    ))
}

private val place get() = window.location.hash.removePrefix("#")

fun go(to: String) {
    window.location.hash = to
}

private fun Model.open() {
    if (Sync.isInvitation(window.location.hash)) return askToJoin(window.location.href)
    if (place != "road") road.stop()
    sound.stop()
    stopTones()
    if (place == "road") startRoad()
    draw()
    window.scrollTo(0.0, 0.0)
    if (place == "study") startStudy()
    if (place == "tones") startTones()
}

/** Draws the page anew. They are small, and nothing on them needs to survive. */
private fun draw() {
    val model = model ?: return
    val focused = document.activeElement?.id.orEmpty()
    dress(model)
    page.replaceChildren(
        when (place) {
            "study" -> model.studyPage()
            "road" -> model.roadPage()
            "tones" -> model.tonesPage()
            "topics" -> model.topicsPage()
            "stats" -> model.statsPage()
            "stats-tones" -> model.toneStatsPage()
            in TONE_PAGES -> model.oneTonePage(TONE_PAGES.indexOf(place) + 1)
            "settings" -> model.settingsPage()
            else -> model.homePage()
        },
    )
    if (focused.isNotEmpty()) (document.getElementById(focused) as? HTMLElement)?.focus()
}

/** On the panels there are now, as drawing them anew would only disturb. */
private fun showSpeaking(lang: Lang?) =
    document.querySelectorAll("[data-side]").asList().forEach { (it as HTMLElement).classList.toggle("speaking", it.getAttribute("data-side") == lang?.side?.name) }

/** Neon's colours are in the style sheet. The published themes are shared with the apps. */
private fun dress(model: Model) {
    val settings = model.settings
    val root = document.documentElement as HTMLElement
    val dark = if (settings.theme == ThemeMode.System) darkness.matches else settings.theme == ThemeMode.Dark
    root.className = (if (dark) "dark " else "") + settings.font.name.lowercase() + if (settings.toneColors) " tones" else ""
    root.lang = when (settings.language) { Interface.English -> "en"; Interface.Simplified -> "zh-Hans"; Interface.Traditional -> "zh-Hant" }
    root.removeAttribute("style")
    settings.colors.accents(dark)?.run {
        val colors = mapOf(
            "page" to page, "raised" to raised, "highest" to highest, "line" to outlineVariant, "ink" to ink, "soft" to softInk,
            "canto" to cantonese, "canto-panel" to cantonesePanel, "canto-ink" to ink,
            "mando" to mandarin, "mando-panel" to mandarinPanel, "mando-ink" to ink, "on-accent" to page,
            "tick-panel" to tickPanel, "tick-ink" to ink, "cross-panel" to crossPanel, "cross-ink" to ink,
        ) + tones.mapIndexed { i, tone -> "t$i" to tone }
        for ((name, color) in colors) root.style.setProperty("--$name", color.css)
    }
}

/** From 0xAARRGGBB. */
val Long.css get() = "#" + toString(16).takeLast(6)

/** What the web offers. The browser does not tell the phone's own colours. */
val themes = ColorTheme.entries - ColorTheme.Phone

private fun Model.key(event: KeyboardEvent) {
    if (place != "study" && place != "tones" || event.ctrlKey || event.metaKey || event.altKey || document.querySelector("dialog") != null) return
    when {
        tones != null && event.key == "ArrowLeft" && canLookBack -> lookBack()
        tones?.back == true -> if (event.key == "ArrowRight") lookOn() else return
        tones != null -> pickTone(event.key.toIntOrNull()?.takeIf { it in 1..6 } ?: return)
        place != "study" -> return
        else -> when (event.key) {
            " ", "Enter" -> if (!revealed) reveal() else return
            "1", "ArrowLeft" -> grade(false)
            "2", "ArrowRight" -> grade(true)
            "z" -> undo()
            else -> return
        }
    }
    event.preventDefault()
}

private fun HTMLElement.replaceChildren(child: HTMLElement) {
    asDynamic().replaceChildren(child)
}
