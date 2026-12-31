package dev.canto.web

import kotlinx.browser.document
import org.w3c.dom.HTMLElement
import org.w3c.dom.Node

/** An element with [classes] and [children]: other elements, text, lists of those, or null for nothing. */
fun node(tag: String, classes: String = "", vararg children: Any?, setUp: HTMLElement.() -> Unit = {}): HTMLElement {
    val element = document.createElement(tag) as HTMLElement
    if (classes.isNotEmpty()) element.className = classes
    element.add(children.asList())
    element.setUp()
    return element
}

private fun Node.add(child: Any?) {
    when (child) {
        null -> {}
        is Node -> appendChild(child)
        is List<*> -> child.forEach(::add)
        else -> appendChild(document.createTextNode("$child"))
    }
}

fun div(classes: String = "", vararg children: Any?, setUp: HTMLElement.() -> Unit = {}) = node("div", classes, *children, setUp = setUp)

fun span(classes: String = "", vararg children: Any?, setUp: HTMLElement.() -> Unit = {}) = node("span", classes, *children, setUp = setUp)

/** [id] finds the button again after the page is drawn anew, so that the keyboard stays where it was. */
fun button(classes: String, id: String, vararg children: Any?, label: String? = null, setUp: HTMLElement.() -> Unit = {}, onClick: () -> Unit) =
    node("button", classes, *children) {
        this.id = id
        label?.let { setAttribute("aria-label", it); title = it }
        onclick = { onClick() }
        setUp()
    }

/** At the bottom of the page, until you tap outside of it. */
fun showDialog(vararg children: Any?): HTMLElement {
    val sheet = node("dialog", "", *children) { onclick = { if (it.target == this) closeDialog() } }
    sheet.addEventListener("close", { sheet.remove() })
    document.body!!.appendChild(sheet)
    sheet.asDynamic().showModal()
    return sheet
}

fun closeDialog() {
    document.querySelector("dialog")?.asDynamic()?.close()
}

@JsModule("qrcode-generator")
private external fun qrCode(size: Int, correction: String): dynamic

/** Black on white in dark mode, too, as not every camera reads it the other way around. */
fun code(text: String): HTMLElement {
    val code = qrCode(0, "M")
    code.addData(text)
    code.make()
    val size = code.getModuleCount() as Int
    val squares = (0..<size).flatMap { y -> (0..<size).filter { x -> code.isDark(y, x) as Boolean }.map { x -> "M$x ${y}h1v1h-1z" } }.joinToString("")
    return div("code") { innerHTML = """<svg viewBox="-4 -4 ${size + 8} ${size + 8}" shape-rendering="crispEdges" role="img"><path d="$squares"/></svg>""" }
}

/** The icons of the Android app. */
enum class Icon(private val lines: String, private val filled: String = "", private val stroke: Double = 2.0) {
    Undo("M8 5 4 9l4 4M4 9h10a5.5 5.5 0 0 1 0 11H9"),
    Tune("M4 7h9.4M18.6 7H20M4 17h1.4M10.6 17H20M13.4 7a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0M5.4 17a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0"),
    Back("M19 12H5M11 6l-6 6 6 6"),
    Flag("M6 21V4M6 4.5h12l-3 4.5 3 4.5H6"),
    Flagged("M6 21V4", "M6 4.5h12l-3 4.5 3 4.5H6z"),
    Next("m9.5 6 6 6-6 6"),
    Cross("M6 6l12 12M18 6 6 18", stroke = 2.6),
    Tick("M4.5 12.5 10 18 20 6.5", stroke = 2.6),
    Speak("M15.5 9a4.2 4.2 0 0 1 0 6M18 6.5a7.8 7.8 0 0 1 0 11", "M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z"),
    Road("M4 15v-3a8 8 0 0 1 16 0v3", "M4 14h3v6H5.5A1.5 1.5 0 0 1 4 18.5zM20 14h-3v6h1.5a1.5 1.5 0 0 0 1.5 -1.5z"),
    Share("M12 15V4M8 7.5 12 3.5l4 4M7 11H5v9.5h14V11h-2"),
    Tones("M3 7h5M9.5 17l5-9M16.5 9l4.5 9", stroke = 2.4),
    Topic("M4 4.5h7.5l8 8-7 7-8.5-8.5zM8.3 8.8v.01"),
    Play("", "M8 5.5v13l10.5-6.5z"),
    Pause("M8.5 6v12M15.5 6v12", stroke = 3.4),
    Skip("M18 6v12", "M6 6.5v11l8.5-5.5z"),
    Previous("M6 6v12", "M18 6.5v11L9.5 12z");

    operator fun invoke(size: Int = 24) = span("icon") {
        setAttribute("aria-hidden", "true")
        innerHTML = """<svg viewBox="0 0 24 24" width="$size" height="$size" fill="none" stroke="currentColor" stroke-width="$stroke" """ +
            """stroke-linecap="round" stroke-linejoin="round"><path d="$filled" fill="currentColor"/><path d="$lines"/></svg>"""
    }
}
