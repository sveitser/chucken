package dev.canto

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Keeps several devices the same through files in a place they share, after the rules proven in proofs/.
// Every device writes only files of its own, and shows what is in all of them together.

/** A file there. [md5] is that of what is in it. */
data class DriveFile(val id: String, val name: String, val md5: String)

/** Where the files are. Anything may fail, also after it was done. */
interface Drive {
    @Throws(SyncException::class, CancellationException::class)
    suspend fun list(): List<DriveFile>

    @Throws(SyncException::class, CancellationException::class)
    suspend fun read(file: DriveFile): String

    /** A new file, or all of [old] anew. */
    @Throws(SyncException::class, CancellationException::class)
    suspend fun write(old: DriveFile?, name: String, text: String): DriveFile
}

enum class SyncProblem { Offline, SignIn, Full, /** Another try will do. */ Changed, Other }

class SyncException(val problem: SyncProblem, message: String? = null) : Exception(message)

/** What was read before, by [DriveFile.md5], to read it only once. May forget anything. */
interface SyncCache {
    fun get(md5: String): String?
    fun put(md5: String, text: String)
    /** The others are not needed any more. */
    fun keep(md5s: Set<String>)
}

/** What is stored on this device. */
interface SyncStore {
    @Throws(CancellationException::class)
    suspend fun read(): Backup

    /** Stores [new] in place of [old], which is what [read] gave last. Does nothing and says false if anything was changed since. */
    @Throws(CancellationException::class)
    suspend fun take(old: Backup, new: Backup): Boolean
}

/** A device's file with the answers of a month, those that came since, or the rest. */
private const val NEW = "new"
private const val REST = "rest"

/** So many new answers go to the files of their months. Keeps small what is sent while studying. */
internal const val MANY = 100

/** Of some files, without telling apart whose. */
private fun List<Backup>.together() = fold(EMPTY, Backup::synced)
private val EMPTY = Backup(emptyList(), emptyList(), emptyList(), Stored().with(emptyList()).values)

private fun List<Answer>.once() = groupBy { it.copy(id = 0, undone = false) }.map { (answer, all) -> answer.copy(undone = all.any { it.undone }) }

/**
 * What this device has to write, in this order, so that everything it [known]s is in some file and nothing leaves them, even when it is
 * interrupted. [own] are its files, by the end of their names, and [there] is what is in all files.
 */
internal fun uploads(known: Backup, there: Backup, own: Map<String, Backup>, many: Int = MANY): List<Pair<String, Backup>> = buildList {
    if (known.rest() != there.rest()) add(REST to known.rest())
    val stored = there.answers.mapTo(HashSet()) { it.copy(id = 0) }
    val missing = known.answers.map { it.copy(id = 0) }.filter { it !in stored }
    val new = (own[NEW]?.answers.orEmpty() + missing).once()
    if (new.size <= many) {
        if (missing.isNotEmpty()) add(NEW to EMPTY.copy(answers = new))
    } else {
        for ((month, answers) in new.groupBy { month(it.at) }.entries.sortedBy { it.key }) {
            val old = own[month]?.answers.orEmpty()
            val all = (old + answers).once()
            if (all.toSet() != old.toSet()) add(month to EMPTY.copy(answers = all))
        }
        add(NEW to EMPTY)
    }
}

/** "2026-12", in UTC. */
internal fun month(at: Long): String {
    // Days to a date, by Howard Hinnant.
    val z = at.floorDiv(86_400_000L) + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val mp = (5 * (doe - (365 * yoe + yoe / 4 - yoe / 100)) + 2) / 153
    val month = if (mp < 10) mp + 3 else mp - 9
    return "${yoe + era * 400 + if (month <= 2) 1 else 0}-${"$month".padStart(2, '0')}"
}

/**
 * Syncs a device. Its name [device] is random, and no other may ever have it, also not one that was set up from a backup of this one.
 * Merging takes a moment, so [thread] should not be that of the screen.
 */
class Syncer(
    private val drive: Drive, private val device: String, private val cache: SyncCache, private val store: SyncStore,
    private val thread: CoroutineContext = EmptyCoroutineContext, private val many: Int = MANY,
) {
    /** What was there after the last round, or null if that is not known. */
    private var seen: Set<DriveFile>? = null
    private var there = EMPTY
    private var own = emptyMap<String, Pair<DriveFile, Backup?>>()
    private val rounds = Mutex()

    /** Whether anything went either way. */
    @Throws(SyncException::class, CancellationException::class)
    suspend fun round(): Boolean = rounds.withLock { withContext(thread) { sync(tries = 5) } }

    private suspend fun sync(tries: Int): Boolean = try {
        sync()
    } catch (e: SyncException) {
        // The other device is busy too.
        if (e.problem == SyncProblem.Changed && tries > 1) sync(tries - 1) else throw e
    }

    private suspend fun sync(): Boolean {
        val files = drive.list().toSet()
        var changed = false
        if (files != seen) {
            val read = files.map { it to parse(cache.get(it.md5) ?: read(it)) }
            cache.keep(files.mapTo(HashSet()) { it.md5 })
            there = read.mapNotNull { it.second }.together()
            // Should there be two of a name, after an answer from Drive got lost, one is written from now on, with what is in both.
            own = read.filter { it.first.name.startsWith("$device.") }.groupBy { it.first.name.removePrefix("$device.").removeSuffix(".json") }
                .mapValues { (_, all) -> all.minBy { it.first.id }.first to all.mapNotNull { it.second }.takeIf { it.isNotEmpty() }?.together() }
            seen = files
        }
        var known: Backup
        while (true) {
            val old = store.read()
            known = old.synced(there)
            if (old.changesTo(known).isEmpty) break
            if (store.take(old, known)) {
                changed = true
                break
            }
        }
        for ((part, content) in uploads(known, there, own.mapNotNull { (part, file) -> file.second?.let { part to it } }.toMap(), many)) {
            val text = content.toJson()
            val old = own[part]?.first
            val file = drive.write(old, "$device.$part.json", text)
            seen = seen!! - setOfNotNull(old) + file
            cache.put(file.md5, text)
            own = own + (part to (file to content))
            there = there.synced(content)
            changed = true
        }
        return changed
    }

    private suspend fun read(file: DriveFile): String {
        val text = drive.read(file)
        // Cut short, or replaced by another device since it was listed.
        if (md5(text) != file.md5) throw SyncException(SyncProblem.Changed)
        cache.put(file.md5, text)
        return text
    }

    /** Null for what is broken, or from a newer version. */
    private fun parse(text: String) = try {
        Backup.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }
}

data class SyncState(val working: Boolean = false, /** Epoch milliseconds, or null if not since the app started. */ val doneAt: Long? = null, val problem: SyncProblem? = null)

/** Syncs again and again while the app is open. */
class Syncing(private val scope: CoroutineScope, private val syncer: Syncer, private val clock: () -> Long, private val onState: (SyncState) -> Unit) {
    private var state = SyncState()
    private var job: Job? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** Something was stored on this device. */
    fun changed() {
        wake.trySend(Unit)
    }

    /** The app came to the screen. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var lively = LIVELY
            var failures = 0
            while (true) {
                val changed = once()
                failures = if (state.problem == null) 0 else failures + 1
                lively = if (changed) 0 else lively + 1
                val pause = when {
                    failures > 0 -> (5 shl minOf(failures - 1, 4)).seconds
                    // Somebody is studying, here or there.
                    lively < LIVELY -> 3.seconds
                    else -> 10.seconds
                }
                withTimeoutOrNull(pause) { wake.receive() } ?: continue
                // Until the next answer, or a failure is over, there is no hurry.
                delay(if (failures > 0) pause else 1.seconds)
                lively = 0
            }
        }
    }

    /** The app left the screen. What is not there yet should be sent with [once]. */
    fun stop() {
        job?.cancel()
        job = null
    }

    /** Once, now. Says whether anything went either way. */
    suspend fun once(): Boolean {
        tell(state.copy(working = true))
        return try {
            val changed = syncer.round()
            tell(SyncState(doneAt = clock()))
            changed
        } catch (e: SyncException) {
            tell(state.copy(working = false, problem = e.problem))
            false
        } catch (e: CancellationException) {
            tell(state.copy(working = false))
            throw e
        }
    }

    private fun tell(new: SyncState) {
        state = new
        onState(new)
    }

    private companion object {
        /** So many times with nothing new, and it slows down. */
        const val LIVELY = 40
    }
}
