package dev.canto.web

import dev.canto.Google
import dev.canto.GoogleClients
import dev.canto.GoogleDrive
import dev.canto.Reply
import dev.canto.Request
import dev.canto.SyncCache
import dev.canto.SyncProblem
import dev.canto.SyncState
import dev.canto.SyncStore
import dev.canto.Syncer
import dev.canto.Syncing
import kotlin.js.Date
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.browser.sessionStorage
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.await
import org.w3c.dom.get
import org.w3c.dom.set
import org.w3c.fetch.RequestInit

/** Keeps this browser the same as your other devices, if you want. */
class WebSync(scope: CoroutineScope, store: SyncStore, private val onChange: () -> Unit) {
    /** Null when it is off. */
    var state: SyncState? = null
        private set
    private var syncing: Syncing? = null
    private val scope = scope
    private val store = store

    fun begin() {
        val device = localStorage[DEVICE] ?: return
        state = SyncState()
        syncing = Syncing(scope, Syncer(GoogleDrive(Browser), device, Memory(), store), { Date.now().toLong() }) { new ->
            val old = state
            state = new
            // Whether it is working just now is nothing to draw a page for.
            if (old?.problem != new.problem || old?.doneAt == null && new.doneAt != null) onChange()
        }
        if (Browser.canRenew()) return SignIn.go(silent = true)
        document.addEventListener("visibilitychange", { if (visible) syncing?.start() else syncing?.stop() })
        if (visible) syncing?.start()
    }

    private val visible get() = document.asDynamic().visibilityState == "visible"

    fun changed() {
        syncing?.changed()
    }

    /** At a moment when nothing is lost by leaving the page for a second. */
    fun renew() {
        if (syncing != null && Browser.canRenew()) SignIn.go(silent = true)
    }

    fun turnOn() = SignIn.go(silent = false)

    /** What is in Drive stays there, for your other devices. */
    fun turnOff() {
        syncing?.stop()
        syncing = null
        state = null
        listOf(DEVICE, TOKEN, UNTIL).forEach(localStorage::removeItem)
        onChange()
    }

    private class Memory : SyncCache {
        private val texts = HashMap<String, String>()
        override fun get(md5: String) = texts[md5]
        override fun put(md5: String, text: String) { texts[md5] = text }
        override fun keep(md5s: Set<String>) { texts.keys.retainAll(md5s) }
    }

    companion object {
        internal const val DEVICE = "chucken-device"
        internal const val TOKEN = "chucken-token"
        internal const val UNTIL = "chucken-token-until"
    }
}

/**
 * A page without a server gets a token for an hour only. For the next one it goes to Google and back, which shows nothing as long as you
 * are signed in to Google.
 */
object SignIn {
    private const val STATE = "chucken-state"
    private const val PLACE = "chucken-place"

    /** Google said that it has to ask you. */
    private const val ASK = "chucken-ask"
    val hasToAsk get() = sessionStorage[ASK] != null

    fun go(silent: Boolean) {
        val state = js("crypto.randomUUID()") as String
        sessionStorage[STATE] = state
        sessionStorage[PLACE] = window.location.hash
        val values = mapOf(
            "client_id" to GoogleClients.WEB, "redirect_uri" to window.location.run { origin + pathname }, "response_type" to "token",
            "scope" to GoogleDrive.SCOPE, "state" to state,
        ) + if (silent) mapOf("prompt" to "none") else emptyMap()
        window.location.assign("https://accounts.google.com/o/oauth2/v2/auth?" + values.entries.joinToString("&") { "${it.key}=${encode(it.value)}" })
    }

    /** Takes what Google said out of the address. To be called before anything else looks at it. */
    fun back() {
        val said = window.location.hash.removePrefix("#").split("&").associate { it.substringBefore('=') to decode(it.substringAfter('=', "")) }
        if ("state" !in said) return
        window.history.replaceState(null, "", window.location.pathname + sessionStorage[PLACE].orEmpty())
        // Not what this page asked for.
        if (said["state"] != sessionStorage[STATE]) return
        sessionStorage.removeItem(STATE)
        val token = said["access_token"]
        if (token == null || GoogleDrive.SCOPE !in said["scope"].orEmpty()) return run { sessionStorage[ASK] = said["error"].orEmpty() }
        sessionStorage.removeItem(ASK)
        localStorage[WebSync.TOKEN] = token
        localStorage[WebSync.UNTIL] = "${Date.now() + (said["expires_in"]?.toIntOrNull() ?: 3600) * 1000.0}"
        if (localStorage[WebSync.DEVICE] == null) localStorage[WebSync.DEVICE] = js("crypto.randomUUID()") as String
    }

    private fun encode(text: String) = js("encodeURIComponent(text)") as String
    private fun decode(text: String) = js("decodeURIComponent(text)") as String
}

private object Browser : Google {
    private fun lasts(minutes: Int) = (localStorage[WebSync.UNTIL]?.toDoubleOrNull() ?: 0.0) - Date.now() > minutes * 60_000

    /** Before it ends, so that it lasts for a while of studying. */
    fun canRenew() = !lasts(10) && !SignIn.hasToAsk && window.navigator.onLine

    override suspend fun token(refused: String?): String? {
        if (refused != null && refused == localStorage[WebSync.TOKEN]) localStorage.removeItem(WebSync.UNTIL)
        return if (lasts(0)) localStorage[WebSync.TOKEN] else null
    }

    override suspend fun send(request: Request, token: String): Reply = try {
        val headers = js("({})")
        headers["Authorization"] = "Bearer $token"
        request.type?.let { headers["Content-Type"] = it }
        val reply = window.fetch(request.url, RequestInit(method = request.method, headers = headers, body = request.body)).await()
        Reply(reply.status.toInt(), reply.text().await())
    } catch (e: Throwable) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Reply(0, "")
    }
}
