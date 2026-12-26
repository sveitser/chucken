package dev.canto

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What is stored about you, but for settings and reports. All changes to it go through here, one after the other. To be used on the main thread. */
class Progress(private val dao: CantoDao, private val store: SettingsStore, private val scope: CoroutineScope) : SyncStore {
    private val writes = Mutex()

    /** Goes up with every change that was asked for, also when it still has to be stored. */
    var changes = 0
        private set
    /** What [read] gave last, and [changes] then. */
    private var last: Pair<Backup, Int>? = null

    /** Shows what came from elsewhere. */
    var onMerged: (Backup) -> Unit = {}

    /** Something was changed on this phone. */
    var onChange: () -> Unit = {}

    /** To what this version expects. Cut short, it can be done again: until the last step, nothing says that it was done. */
    private val upgrade = scope.async(start = CoroutineStart.LAZY) {
        if (!store.isUpgraded()) {
            val old = everything()
            val new = withContext(Dispatchers.Default) { old.upgraded() }
            dao.replaceAll(new)
            store.change(old.settings, new.settings)
        }
    }

    private suspend fun everything() = Backup(dao.reviews(), dao.allUserCards(), dao.answers(), store.export())

    /** With everything that was asked for before stored. */
    private suspend fun <T> stored(block: suspend () -> T): T {
        upgrade.await()
        return writes.withLock { block() }
    }

    suspend fun reviews() = stored { dao.reviews() }

    suspend fun answers() = stored { dao.answers() }

    suspend fun cards() = stored { dao.allUserCards() }

    override suspend fun read(): Backup = withContext(Dispatchers.Main.immediate) {
        val at = changes
        stored { everything() }.also { last = it to at }
    }

    override suspend fun take(old: Backup, new: Backup): Boolean = withContext(Dispatchers.Main.immediate) {
        val difference = withContext(Dispatchers.Default) { old.changesTo(new) }
        val (read, at) = last ?: return@withContext false
        if (read !== old || at != changes) return@withContext false
        // From here to the end of onMerged nothing else can happen, so the next answer builds on this.
        val stored = write {
            dao.change(difference)
            store.change(old.settings, new.settings)
        }
        onMerged(new)
        stored.join()
        true
    }

    /** Adds [backup] to what is here. */
    suspend fun merge(backup: Backup) {
        do {
            val old = read()
            val new = withContext(Dispatchers.Default) { old.merged(backup) }
        } while (!take(old, new))
        onChange()
    }

    private fun write(block: suspend () -> Unit) = run {
        changes++
        scope.launch { stored(block) }
    }

    private fun change(block: suspend () -> Unit) {
        write {
            block()
            onChange()
        }
    }

    /** Stores what [Study] asks for. */
    fun keep(it: Write) = change {
        when (it) {
            is Write.Graded -> {
                dao.save(it.review)
                dao.log(it.answer)
            }
            is Write.TakenBack -> {
                val previous = it.previous
                if (previous != null) dao.save(previous) else dao.forget(it.key, it.front)
                dao.undo(it.key, it.front, it.at)
            }
            is Write.Removal -> store.setRemoved(it.key, it.removed)
            is Write.Allowed -> store.allow(it.front, it.day, it.total)
        }
    }

    fun save(card: UserCard) {
        // The time is a number that no card had before, here or on another device.
        val numbered = if (card.id == 0L) card.copy(id = System.currentTimeMillis()) else card
        change {
            store.touch(numbered.key)
            dao.save(numbered)
        }
    }

    fun delete(card: UserCard) = change {
        store.touch(card.key)
        dao.delete(card)
        dao.forget(card.key)
    }
}
