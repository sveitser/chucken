package dev.canto

import kotlin.random.Random
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** Does what NIP-01 says. Takes a while for everything, and sometimes hangs up, before or after it was done. */
internal class FakeRelay(private val random: Random, private val limit: Int = 500, private val asksForNames: Boolean = false, private val clock: () -> Long = { Long.MAX_VALUE / 2 }) {
    val events = HashMap<Pair<String, String>, Note>()
    var failing = false
    var offline = false
    var refuses: String? = null
    var written = 0
    var sent = 0
    var asked = 0
    var biggest = 0
    /** Sees every file that is replaced. */
    var replaced: (Note) -> Unit = {}
    private val listeners = HashMap<Any, (Note) -> Unit>()

    private class Gone : Exception("Hung up")

    private fun matches(event: Note, filter: JsonObject): Boolean {
        fun words(name: String) = filter[name]?.jsonArray?.map { it.jsonPrimitive.content }
        return words("ids")?.contains(event.id) != false && words("authors")?.contains(event.pubkey) != false && words("kinds")?.contains("${event.kind}") != false &&
            event.at >= (filter["since"]?.jsonPrimitive?.long ?: 0) && event.at <= (filter["until"]?.jsonPrimitive?.long ?: Long.MAX_VALUE)
    }

    suspend fun connect(use: suspend (Connection) -> Unit) {
        delay(random.nextLong(5, 300))
        if (offline) throw Gone()
        val (toHere, toThere) = List(2) { Channel<String>(Channel.UNLIMITED) }
        val filters = HashMap<String, JsonObject>()
        var named = !asksForNames
        fun say(kind: String, vararg rest: Any) {
            sent++
            toThere.trySend("${JsonArray(listOf(RELAY_JSON.encodeToJsonElement(kind)) + rest.map { if (it is Note) RELAY_JSON.encodeToJsonElement(it) else if (it is Boolean) RELAY_JSON.encodeToJsonElement(it) else RELAY_JSON.encodeToJsonElement("$it") })}")
        }
        fun answer(text: String) {
            val message = RELAY_JSON.parseToJsonElement(text).jsonArray
            fun word(i: Int) = message[i].jsonPrimitive.content
            when (word(0)) {
                "AUTH" -> {
                    val event = RELAY_JSON.decodeFromJsonElement<Note>(message[1])
                    check(event.kind == Note.AUTH && listOf("challenge", "who?") in event.tags)
                    named = true
                    say("OK", event.id, true, "")
                }
                "CLOSE" -> filters -= word(1)
                "REQ" -> {
                    if (!named) return say("CLOSED", word(1), "auth-required: who are you?")
                    asked++
                    val filter = message[2].jsonObject
                    events.values.filter { matches(it, filter) }.sortedByDescending { it.at }.take(limit).forEach { say("EVENT", word(1), it) }
                    say("EOSE", word(1))
                    filters[word(1)] = filter
                }
                "EVENT" -> {
                    val event = RELAY_JSON.decodeFromJsonElement<Note>(message[1])
                    val key = event.pubkey to event.name
                    val old = events[key]
                    biggest = maxOf(biggest, text.length)
                    refuses?.let { return say("OK", event.id, false, it) }
                    if (event.at > clock() / 1000 + 900) return say("OK", event.id, false, "invalid: created_at too late")
                    if (old != null && old.id != event.id && old.at >= event.at) return say("OK", event.id, false, "replaced: have newer event")
                    events[key] = event
                    written += text.length
                    if (old != null) replaced(old)
                    say("OK", event.id, true, "")
                    listeners.values.toList().forEach { it(event) }
                }
            }
        }
        if (asksForNames) say("AUTH", "who?")
        listeners[toThere] = { event -> filters.forEach { (name, filter) -> if (matches(event, filter)) say("EVENT", name, event) } }
        try {
            coroutineScope {
                val relay = launch {
                    toHere.consumeEach { text ->
                        delay(random.nextLong(5, 300))
                        if (offline || failing && random.nextInt(10) == 0) throw Gone()
                        answer(text)
                        if (failing && random.nextInt(10) == 0) throw Gone()
                    }
                }
                use(Connection(toThere.receiveAsFlow()) { toHere.send(it) })
                relay.cancel()
            }
        } finally {
            listeners -= toThere
        }
    }
}

internal class FakeShelf : SyncShelf {
    val texts = HashMap<String, String>()
    override var group: String? = null
    override suspend fun get(name: String) = texts[name].also { delay(1) }
    override suspend fun put(name: String, text: String) { delay(1); texts[name] = text }
    override suspend fun keep(names: Set<String>) { texts.keys.retainAll(names) }
}
