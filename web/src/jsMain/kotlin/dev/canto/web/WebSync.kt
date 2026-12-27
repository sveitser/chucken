package dev.canto.web

import dev.canto.Sync
import dev.canto.SyncShelf
import dev.canto.SyncState
import dev.canto.SyncStore
import kotlin.js.Date
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.w3c.dom.get
import org.w3c.dom.set

/** Keeps this browser the same as your other devices, if you want. */
class WebSync(private val scope: CoroutineScope, store: SyncStore, shelf: Shelf, private val onChange: () -> Unit) {
    private var others = 0

    /** Another device was seen for the first time. */
    var onConnected: () -> Unit = {}

    private val sync: Sync = Sync(scope, store, Files(shelf), { Date.now().toLong() }) { new ->
        if ((new?.others ?: 0) > others) onConnected()
        others = new?.others ?: 0
        onChange()
    }

    /** Null when it is off. */
    val state: SyncState? get() = sync.state

    fun begin() {
        fun look() = if (document.asDynamic().visibilityState == "visible") sync.start() else {
            sync.stop()
            // The browser gives it a moment.
            scope.launch { sync.finish() }
        }
        document.addEventListener("visibilitychange", { look() })
        look()
        // Turned on or off in another tab.
        window.addEventListener("storage", { if (it.asDynamic().key == GROUP) window.location.reload() })
    }

    fun invite() = sync.invite()

    fun join(link: String) = sync.join(link)

    fun turnOff() = sync.turnOff()

    fun changed() = sync.changed()

    private class Files(private val shelf: Shelf) : SyncShelf {
        override var group: String?
            get() = localStorage[GROUP]
            set(value) = if (value == null) localStorage.removeItem(GROUP) else localStorage[GROUP] = value

        override suspend fun get(name: String) = shelf.get(FOLDER + name)

        override suspend fun put(name: String, text: String) {
            shelf.put(FOLDER + name, text).await()
        }

        override suspend fun keep(names: Set<String>) = shelf.names().filter { it.startsWith(FOLDER) && it.removePrefix(FOLDER) !in names }.forEach { shelf.remove(it) }
    }

    private companion object {
        const val GROUP = "chucken-group"
        const val FOLDER = "sync/"
    }
}
