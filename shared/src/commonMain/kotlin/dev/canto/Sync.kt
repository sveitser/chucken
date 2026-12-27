package dev.canto

import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// Keeps several devices the same through encrypted files on Nostr relays, after the rules proven in proofs/, which hold for each relay by itself.
// Every device writes only files of its own, and shows what is in all of them together.

/** What is stored on this device. */
interface SyncStore {
    @Throws(CancellationException::class)
    suspend fun read(): Backup

    /** Stores [new] in place of [old], which is what [read] gave last. Does nothing and says false if anything was changed since. */
    @Throws(CancellationException::class)
    suspend fun take(old: Backup, new: Backup): Boolean
}

/** What syncing itself has to remember. */
interface SyncShelf {
    /** Null when it is off. Never in a backup, as a phone that was set up from one is another device. */
    var group: String?

    /** What was read before, to not read it again. May forget anything. */
    @Throws(CancellationException::class)
    suspend fun get(name: String): String?

    @Throws(CancellationException::class)
    suspend fun put(name: String, text: String)

    /** The others are not needed any more. */
    @Throws(CancellationException::class)
    suspend fun keep(names: Set<String>)
}

enum class SyncProblem { Offline, Other }

/** [done] once everything was the same. [others] are the devices that were seen, also those that are gone. */
data class SyncState(val done: Boolean = false, val problem: SyncProblem? = null, val others: Int = 0)

private const val NEW = "new"
private const val REST = "rest"
private const val MOVED = "moved"

/** So many new answers go to a file of many. Keeps small what is sent while studying. */
internal const val MANY = 100

/** Relays take 128 kB at least, and an answer needs about 40 bytes. */
internal const val FULL = 1500

/** So many files have what is not answers, by card. */
private const val RESTS = 8

private val EMPTY = Backup(emptyList(), emptyList(), emptyList(), Stored().with(emptyList()).values)

private fun List<Answer>.once() = groupBy { it.copy(id = 0, undone = false) }.map { (answer, all) -> answer.copy(undone = all.any { it.undone }) }

private fun part(key: String) = key.fold(0) { hash, char -> (hash * 31 + char.code) and 0xffffff } % RESTS

/**
 * What this device has to write, in this order, so that everything it [known]s is in some file and nothing leaves them, even when it is
 * interrupted. [there] are all files of a relay, and [own] those of this device by the end of their names, null if broken.
 */
internal fun uploads(known: Backup, there: Collection<Backup>, own: Map<String, Backup?>, many: Int = MANY, full: Int = FULL): List<Pair<String, Backup>> = buildList {
    val rest = (listOf(EMPTY) + there.map { it.copy(answers = emptyList()) }).together()
    for (i in 0..<RESTS) {
        val wanted = known.rest { part(it) == i }
        if (wanted != rest.rest { part(it) == i }) add("$REST$i" to wanted)
    }
    val stored = HashSet<Answer>()
    there.forEach { file -> file.answers.mapTo(stored) { it.copy(id = 0) } }
    val missing = known.answers.map { it.copy(id = 0) }.filter { it !in stored }
    val new = (own[NEW]?.answers.orEmpty() + missing).once()
    if (new.size <= many) {
        // Also with nothing in it, to show the others that there is this device.
        if (missing.isNotEmpty() || own[NEW] == null) add(NEW to EMPTY.copy(answers = new))
    } else {
        // Numbered. The last one is filled up first.
        var last = own.keys.mapNotNull { it.toIntOrNull() }.maxOrNull() ?: 0
        var file = own["$last"]?.answers.orEmpty()
        var left = new.sortedBy { it.at }
        while (left.isNotEmpty()) {
            val fits = left.take(maxOf(0, full - file.size))
            if (fits.isNotEmpty()) add("$last" to EMPTY.copy(answers = (file + fits).once()))
            left = left.drop(fits.size)
            last++
            file = emptyList()
        }
        add(NEW to EMPTY)
    }
}

/** The devices that have the same [key]. This one's name [device] is random, and no other may ever have it. */
@Serializable
private data class Group(
    val device: String, val key: String,
    /** Keys that this device or its group had before. Whoever comes back with one of them is told the new one. */
    val left: Set<String> = emptySet(),
)

/** What was read from a relay: when all of it last, in milliseconds, and the ids of its files. */
@Serializable
private data class Seen(val fully: Long, val ids: List<String>)

private class RelayException(message: String, val refused: Boolean = false) : Exception(message)

/** A file on a relay. [content] is null if it is broken, from a newer version, or not a backup, and only then is there [text]. */
private class Held(val event: Note, val name: String?, val text: String?, val content: Backup?)

/**
 * All of syncing but storing. To be used on the main thread, on which [scope] has to be, too. Merging takes a moment, so [thread] should be
 * another one.
 */
class Sync internal constructor(
    private val scope: CoroutineScope, private val store: SyncStore, private val shelf: SyncShelf, private val network: Network, private val clock: () -> Long,
    private val thread: CoroutineContext, private val relays: List<String>, private val many: Int, private val full: Int, private val onState: (SyncState?) -> Unit,
) {
    constructor(
        scope: CoroutineScope, store: SyncStore, shelf: SyncShelf, clock: () -> Long, thread: CoroutineContext = EmptyCoroutineContext,
        network: Network? = null, onState: (SyncState?) -> Unit,
    ) : this(scope, store, shelf, network ?: WebNetwork(), clock, thread, RELAYS, MANY, FULL, onState)

    private var group: Group? = shelf.group?.let { RELAY_JSON.decodeFromString<Group>(it) }
    private var session = group?.let(::Session)
    private var open = false

    /** Null when it is off. */
    var state: SyncState? = session?.let { SyncState() }
        private set

    /** What another device has to [join]: a link, so that a phone's camera can open it, too. Turns syncing on. Nobody else may see it. */
    fun invite(): String {
        val group = group ?: Group(random(), Keys.random()).also(::change)
        return LINK + BASE64.encode(group.key.hexToByteArray())
    }

    /** With the code of another device. False if it is not one. */
    fun join(link: String): Boolean {
        val key = keyOf(link) ?: return false
        if (group == null) change(Group(random(), key)) else meet(key)
        return true
    }

    /** Whoever has [key] belongs to this device's group, too. All move to the lower key, so that they never go around in a circle. */
    private fun meet(key: String) {
        val old = group!!
        if (key != old.key && key !in old.left) change(old.copy(key = minOf(old.key, key), left = old.left + maxOf(old.key, key)))
    }

    /** What is on the relays stays there, for your other devices. */
    fun turnOff() = change(null)

    private fun change(new: Group?) {
        val old = session
        old?.stop()
        group = new
        shelf.group = new?.let { RELAY_JSON.encodeToString(it) }
        session = new?.let(::Session)
        tell(new?.let { SyncState() })
        if (new == null) scope.launch { shelf.keep(emptySet()) }
        if (open) session?.start()
        // Whoever waits for it should look at the new one.
        old?.settled?.value = true
    }

    /** Something was stored on this device. */
    fun changed() {
        session?.changed()
    }

    /** The app came to the screen. */
    fun start() {
        open = true
        session?.start()
    }

    /** The app left the screen. What is not there yet should be sent with [finish]. */
    fun stop() {
        open = false
        session?.stop()
    }

    /** Sends and reads all that there is, for as long as that may take. Says whether it could. */
    @Throws(CancellationException::class)
    suspend fun finish(): Boolean {
        val settled = try {
            withTimeoutOrNull(25.seconds) {
                do {
                    val now = session ?: break
                    // Not only when it is their turn again.
                    if (state?.problem != null) now.stop()
                    now.start()
                    now.hurry()
                    now.settled.first { it }
                } while (now !== session)
            } != null
        } finally {
            if (!open) session?.stop()
        }
        return settled && state?.problem == null
    }

    private fun random() = randomBytes(8).toHexString()

    private fun tell(new: SyncState?) {
        if (new == state) return
        state = new
        onState(new)
    }

    /** As long as the key is the same. */
    private inner class Session(private val group: Group) {
        private val keys = Keys(group.key)
        /** Where [saved] is on the shelf. Of another key nothing is of use. */
        private val index = "seen-" + keys.author.take(16)
        private val places = relays.map(::Place)
        private var job: Job? = null
        private val wake = Channel<Unit>(Channel.CONFLATED)
        private var soon: Job? = null
        /** What the device knew after merging for the [round]th time, or null before the first. */
        private var known: Backup? = null
        private var round = 0
        /** Whether there is something to merge. */
        private var dirty = true
        private val merged = HashSet<String>()
        /** What was written last by name, as every relay should get the same. */
        private val made = HashMap<String, Pair<String, Held>>()
        private var wanted: Triple<Int, Set<String>, List<Pair<String, Backup>>>? = null
        private var saved: Map<String, Seen>? = null
        val settled = MutableStateFlow(false)

        fun start() {
            if (job?.isActive == true) return
            dirty = true
            places.forEach { it.failure = null; it.done = 0 }
            job = scope.launch {
                if (saved == null) load()
                launch { merging() }
                places.forEach { launch { it.stayConnected() } }
            }
            check()
        }

        fun stop() {
            job?.cancel()
            job = null
        }

        fun changed() {
            if (job?.isActive != true) return
            dirty = true
            check()
            // Another answer may follow.
            if (soon?.isActive != true) soon = scope.launch { delay(1.seconds); wake.trySend(Unit) }
        }

        fun hurry() {
            wake.trySend(Unit)
        }

        private suspend fun load() {
            val seen = shelf.get(index)?.let { runCatching { RELAY_JSON.decodeFromString<Map<String, Seen>>(it) }.getOrNull() }.orEmpty()
            val files = seen.values.flatMap { it.ids }.distinct().mapNotNull { id ->
                // It may have been cut short.
                shelf.get(id)?.let { runCatching { RELAY_JSON.decodeFromString<Note>(it) }.getOrNull() }?.let { held(it) }
            }.associateBy { it.event.id }
            for (place in places) {
                val before = seen[place.relay] ?: continue
                val kept = before.ids.mapNotNull(files::get)
                place.files = kept.associateBy { it.event.name }
                if (kept.size == before.ids.size) place.fully = before.fully
            }
            saved = seen
        }

        private suspend fun save() {
            val seen = places.filter { it.fully > 0 }.associate { place -> place.relay to Seen(place.fully, place.files.values.map { it.event.id }) }
            if (seen == saved) return
            val old = saved.orEmpty().values.flatMapTo(HashSet()) { it.ids }
            for (held in places.flatMap { it.files.values }.distinctBy { it.event.id }) if (held.event.id !in old) shelf.put(held.event.id, RELAY_JSON.encodeToString(held.event))
            shelf.put(index, RELAY_JSON.encodeToString(seen))
            shelf.keep(seen.values.flatMapTo(hashSetOf(index)) { it.ids })
            saved = seen
        }

        private suspend fun held(event: Note): Held = withContext(thread) {
            val file = keys.open(event)
            val content = file?.let { (_, text) -> try { Backup.parse(text) } catch (_: IllegalArgumentException) { null } }
            Held(event, file?.first, file?.second.takeIf { content == null }, content)
        }

        private suspend fun merging() {
            while (true) {
                if (dirty) merge()
                wake.receive()
                dirty = true
            }
        }

        private suspend fun merge() {
            dirty = false
            val new = places.flatMap { it.files.values }.distinctBy { it.event.id }.filter { it.event.id !in merged }
            val files = new.mapNotNull { it.content }
            while (true) {
                val old = store.read()
                val all = if (files.isEmpty()) old else withContext(thread) { (listOf(old) + files).together().takeIf { !old.changesTo(it).isEmpty } }
                if (all == null || all === old || store.take(old, all)) {
                    known = all ?: old
                    break
                }
            }
            new.mapTo(merged) { it.event.id }
            round++
            places.forEach { it.push.trySend(Unit) }
            check()
            new.filter { it.name.orEmpty().endsWith(".$MOVED") }.mapNotNull { it.text }.firstOrNull(::isElsewhere)?.let(::meet)
        }

        /** Meeting it ends this session, and with it what runs here. */
        private fun isElsewhere(key: String) = Keys.isKey(key) && key != group.key && key !in group.left

        private fun check() {
            if (this !== session) return
            val ready = !dirty && places.any { it.done == round }
            val failed = places.all { it.failure != null }
            val devices = places.flatMap { it.files.values }.mapNotNullTo(HashSet()) { it.name?.substringBefore('.') } - group.device
            tell(SyncState(
                done = ready || !failed && state?.done == true,
                problem = if (!failed) null else if (places.any { it.failure!!.refused }) SyncProblem.Other else SyncProblem.Offline,
                others = devices.size,
            ))
            // Last, as whoever waits for it looks at the state at once.
            settled.value = !dirty && round > 0 && places.all { it.done == round || it.failure != null }
        }

        /** The same for all relays that have the same. */
        private suspend fun missing(files: Map<String, Held>): List<Pair<String, Backup>> {
            val (round, known) = round to known!!
            val ids = files.values.mapTo(HashSet()) { it.event.id }
            wanted?.let { (forRound, forIds, answer) -> if (forRound == round && forIds == ids) return answer }
            val own = files.values.filter { it.name.orEmpty().startsWith("${group.device}.") }.associate { it.name!!.substringAfter('.') to it.content }
            return withContext(thread) { uploads(known, files.values.mapNotNull { it.content }, own, many, full) }.also { wanted = Triple(round, ids, it) }
        }

        /** What to write to [place]. */
        private suspend fun file(part: String, content: Backup, place: Place): Held {
            val text = content.toJson()
            made[part]?.let { (before, held) -> if (before == text && held.event.at > place.newest) return held }
            // Always later than all that is there, whatever the clock says, so that nobody misses it who asks for what is new.
            val at = maxOf(clock() / 1000, 1 + maxOf(places.maxOf { it.newest }, made.values.maxOfOrNull { it.second.event.at } ?: 0))
            val name = "${group.device}.$part"
            return Held(withContext(thread) { keys.seal(name, text, at) }, name, null, content).also { made[part] = text to it }
        }

        /** One relay. */
        private inner class Place(val relay: String) {
            /** By [Note.name]. */
            var files = emptyMap<String, Held>()
            /** When all was read last. 0 if something may be missing. */
            var fully = 0L
            var failure: RelayException? = null
            /** The [round] of which everything is there. */
            var done = 0
            val push = Channel<Unit>(Channel.CONFLATED)
            private var needsName = false
            private var told = false

            val newest get() = files.values.maxOfOrNull { it.event.at } ?: 0

            suspend fun stayConnected() {
                // A web socket calls back on a thread of its own.
                val home = currentCoroutineContext()[ContinuationInterceptor] ?: EmptyCoroutineContext
                var failures = 0
                while (true) {
                    var ready = false
                    failure = try {
                        network.connect(relay) { withContext(home) { Talk(it).talk { ready = true } } }
                        RelayException("Closed")
                    } catch (e: Throwable) {
                        // Only a relay that is silent for too long is a failure here, not that the app left the screen.
                        currentCoroutineContext().ensureActive()
                        e as? RelayException ?: RelayException("$e")
                    }
                    done = 0
                    check()
                    failures = if (ready) 0 else failures + 1
                    delay(minOf(60, 5 shl minOf(failures, 4)).seconds)
                }
            }

            private suspend fun receive(event: Note) {
                val old = files[event.name]?.event
                // As relays decide it, too.
                if (event.kind != Note.FILE || event.pubkey != keys.author || old != null && (event.at < old.at || event.at == old.at && event.id >= old.id)) return
                val known = places.firstNotNullOfOrNull { place -> place.files[event.name]?.takeIf { it.event.id == event.id } }
                val new = known ?: held(event)
                files = files + (event.name to new)
            }

            private inner class Talk(private val connection: Connection) {
                private val replies = HashMap<String, CompletableDeferred<Pair<Boolean, String>>>()
                private val named = CompletableDeferred<Unit>()
                private var live = false
                /** The time of what came last while reading. */
                private var oldest: Long? = null
                /** Whose notices are read just now. */
                private var old: Keys? = null

                private suspend fun reply(to: String, message: JsonArray): Pair<Boolean, String> {
                    val reply = CompletableDeferred<Pair<Boolean, String>>()
                    replies[to] = reply
                    connection.send("$message")
                    return (withTimeoutOrNull(20.seconds) { reply.await() } ?: throw RelayException("No answer")).also { replies -= to }
                }

                private suspend fun ask(name: String, filter: JsonObject) {
                    val (ok, message) = reply(name, buildJsonArray { add(JsonPrimitive("REQ")); add(JsonPrimitive(name)); add(filter) })
                    if (!ok) throw RelayException(message, refused = true)
                }

                private suspend fun send(event: Note, type: String = "EVENT") = reply(event.id, buildJsonArray { add(JsonPrimitive(type)); add(RELAY_JSON.encodeToJsonElement(event)) })

                private fun mine(since: Long? = null, until: Long? = null) = buildJsonObject {
                    putJsonArray("kinds") { add(JsonPrimitive(Note.FILE)) }
                    putJsonArray("authors") { add(JsonPrimitive(keys.author)) }
                    since?.let { put("since", it) }
                    until?.let { put("until", it) }
                }

                suspend fun talk(onReady: () -> Unit) = coroutineScope {
                    launch {
                        connection.incoming.collect(::hear)
                        throw RelayException("Closed")
                    }
                    if (needsName) withTimeoutOrNull(20.seconds) { named.await() } ?: throw RelayException("Did not ask for a name", refused = true)
                    read()
                    onReady()
                    live = true
                    failure = null
                    dirty = true
                    hurry()
                    launch {
                        // Finds out when nobody is there any more, which not every phone or browser says.
                        while (true) {
                            delay(45.seconds)
                            ask("there", buildJsonObject { putJsonArray("ids") { add(JsonPrimitive("0".repeat(64))) }; put("limit", 1) })
                            connection.send("""["CLOSE","there"]""")
                        }
                    }
                    if (!told) group.left.map(::Keys).forEach { old ->
                        send(old.seal("${group.device}.$MOVED", group.key, clock() / 1000, isNotice = true))
                        // Another device may have gone elsewhere from there. One of the two sees it, as both look after they wrote.
                        this@Talk.old = old
                        ask("moved", buildJsonObject {
                            putJsonArray("kinds") { add(JsonPrimitive(Note.FILE)) }
                            putJsonArray("authors") { add(JsonPrimitive(old.author)) }
                            putJsonArray("#t") { add(JsonPrimitive(old.notices)) }
                        })
                    }
                    told = true
                    while (true) {
                        push.receive()
                        if (!dirty) write()
                    }
                }

                /** Once a day all of it, to notice if the relay has lost something. Else what is new since the last time. */
                private suspend fun read() {
                    val all = clock() - fully !in 0..<1.days.inWholeMilliseconds
                    val since = if (all) null else newest - 600
                    val from = if (all) clock() else fully
                    if (all) files = emptyMap()
                    // Until it is through.
                    fully = 0
                    ask("live", mine(since))
                    // Relays give only so many at once, the newest first.
                    while (true) {
                        val until = oldest ?: break
                        ask("older", mine(since, until))
                        connection.send("""["CLOSE","older"]""")
                        if (oldest == until) break
                    }
                    fully = from
                }

                private suspend fun hear(text: String) {
                    val message = runCatching { RELAY_JSON.parseToJsonElement(text) as JsonArray }.getOrNull() ?: return
                    fun word(i: Int) = (message.getOrNull(i) as? JsonPrimitive)?.content.orEmpty()
                    when (word(0)) {
                        "EVENT" -> {
                            val event = message.getOrNull(2)?.let { runCatching { RELAY_JSON.decodeFromJsonElement<Note>(it) }.getOrNull() } ?: return
                            if (event.pubkey != keys.author) {
                                old?.open(event)?.second?.takeIf(::isElsewhere)?.let(::meet)
                                return
                            }
                            val before = files
                            receive(event)
                            if (!live) oldest = minOf(oldest ?: event.at, event.at)
                            if (live && files !== before) {
                                dirty = true
                                check()
                                hurry()
                            }
                        }
                        "EOSE" -> replies[word(1)]?.complete(true to "")
                        "OK" -> replies[word(1)]?.complete((message.getOrNull(2)?.jsonPrimitive?.boolean == true) to word(3))
                        "CLOSED" -> {
                            if (word(2).startsWith("auth-required")) needsName = true
                            throw RelayException(word(2), refused = true)
                        }
                        // Any name will do. That of the files is no news to it.
                        "AUTH" -> {
                            val event = keys.signed(Note.AUTH, listOf(listOf("relay", relay), listOf("challenge", word(1))), "", clock() / 1000)
                            replies[event.id] = CompletableDeferred<Pair<Boolean, String>>().also { reply -> reply.invokeOnCompletion { named.complete(Unit) } }
                            connection.send("${buildJsonArray { add(JsonPrimitive("AUTH")); add(RELAY_JSON.encodeToJsonElement(event)) }}")
                        }
                    }
                }

                private suspend fun write() {
                    val round = round
                    for ((part, content) in missing(files)) {
                        val new = file(part, content, this@Place)
                        val (ok, message) = send(new.event)
                        if (!ok) {
                            // It may have something that is not known here.
                            fully = 0
                            throw RelayException(message, refused = true)
                        }
                        files = files + (new.event.name to new)
                        merged += new.event.id
                    }
                    done = round
                    check()
                    if (settled.value) save()
                }
            }
        }
    }

    companion object {
        private const val LINK = "https://sveitser.github.io/chucken/#join="
        private val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        private fun keyOf(link: String): String? =
            if ("#join=" !in link) null else runCatching { BASE64.decode(link.substringAfter("#join=").trim()).toHexString() }.getOrNull()?.takeIf(Keys::isKey)

        fun isInvitation(link: String) = keyOf(link) != null
    }
}
