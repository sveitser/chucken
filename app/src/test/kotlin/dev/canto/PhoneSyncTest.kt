package dev.canto

import android.content.Context
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Keeps the last file of each name, and tells everybody who is connected. How relays misbehave is in shared's tests. */
private class FakeRelay : Network {
    val files = HashMap<String, JSONObject>()
    var refuses = false
    private val listeners = ArrayList<Channel<String>>()

    override suspend fun connect(relay: String, use: suspend (Connection) -> Unit) {
        val back = Channel<String>(Channel.UNLIMITED)
        listeners += back
        fun say(vararg words: Any) = back.trySend("${JSONArray(words.toList())}")
        try {
            use(Connection(back.receiveAsFlow()) { text ->
                delay(5)
                val message = JSONArray(text)
                when (message.getString(0)) {
                    "REQ" -> {
                        files.values.forEach { say("EVENT", message.getString(1), it) }
                        say("EOSE", message.getString(1))
                    }
                    "EVENT" -> {
                        val file = message.getJSONObject(1)
                        if (!refuses) {
                            files["${file.getJSONArray("tags")}"] = file
                            listeners.forEach { it.trySend("${JSONArray(listOf("EVENT", "live", file))}") }
                        }
                        say("OK", file.getString("id"), !refuses, "blocked: no")
                    }
                }
            })
        } finally {
            listeners -= back
        }
    }
}

/** What a phone stores and shows, with everything but the relay and the screen. */
private class TestPhone(relay: Network, private val scope: CoroutineScope) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = UUID.randomUUID().toString()
    val database = Room.inMemoryDatabaseBuilder<CantoDatabase>(context).setDriver(AndroidSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val store = SettingsStore(PreferenceDataStoreFactory.create { File(context.cacheDir, "$name.preferences_pb") })
    val progress = Progress(database.dao(), store, scope)
    private val deck = List(30) { Card("deck-$it", "card $it", "", "", "", "收聲", "sau1 seng1") }
    var study = Study.empty(Random(1))
    private val given = HashSet<Long>()
    private var clock = 1_800_000_000_000 + name.hashCode()
    private val shelf = object : SyncShelf {
        override var group: String? = null
        override suspend fun get(name: String): String? = null
        override suspend fun put(name: String, text: String) {}
        override suspend fun keep(names: Set<String>) {}
    }
    val sync = Sync(scope, progress, shelf, System::currentTimeMillis, Dispatchers.Default, relay) {}

    private fun now() = Now(clock++, clock, 20_000)

    fun act(event: (Study) -> Outcome) {
        val outcome = event(study)
        study = outcome.study
        outcome.write?.let(progress::keep)
        (outcome.write as? Write.Graded)?.let { given += it.answer.at }
    }

    fun answer(knew: Boolean) {
        act { it.reveal(now()) }
        act { it.grade(knew, now()) }
    }

    fun undo() = act { it.undo(now()) }

    suspend fun start() {
        progress.onMerged = { all ->
            // Not even for a moment is an answer gone that was given while merging.
            assertTrue(all.answers.map { it.at }.containsAll(given))
            act { it.load(deck, all.reviews, all.answers, Stored(all.settings), now()) }
        }
        val start = progress.read()
        act { it.load(deck, start.reviews, start.answers, Stored(start.settings), now()) }
    }
}

@RunWith(RobolectricTestRunner::class)
class PhoneSyncTest {
    @get:Rule
    val limit = TimeLimit(20)

    private fun onMain(block: suspend CoroutineScope.() -> Unit) {
        val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
        var failure: Throwable? = null
        val job = scope.launch {
            try {
                block()
            } catch (e: Throwable) {
                failure = e
            }
            coroutineContext.cancelChildren()
        }
        while (!job.isCompleted) {
            // Its clock stands still otherwise.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(5))
            Thread.sleep(1)
        }
        scope.cancel()
        failure?.let { throw it }
    }

    /** Both studied at the same time, with answers coming in the middle of merging. What is stored, what is on screen and what is in Drive stay the same. */
    @Test
    fun studiesOnTwoPhonesAtOnce() = onMain {
        val relay = FakeRelay()
        val phones = List(2) { TestPhone(relay, this) }
        phones.forEach { it.start() }
        phones[1].sync.join(phones[0].sync.invite())
        val random = Random.Default
        phones.forEach { it.sync.start() }
        // Merges all the time.
        val hurry = phones.map { phone -> launch { while (true) phone.sync.finish().also { delay(1) } } }
        repeat(150) {
            val phone = phones[random.nextInt(2)]
            if (random.nextInt(6) == 0) phone.undo() else phone.answer(random.nextInt(3) > 0)
            if (random.nextInt(3) == 0) delay(random.nextLong(1, 25)) else yield()
        }
        hurry.forEach { it.cancel() }
        repeat(2) { phones.forEach { assertTrue(it.sync.finish()) } }
        val stored = phones.map { it.progress.read() }
        fun Backup.shown() = reviews.map { "${it.copy(stability = 0.0, difficulty = 0.0)}" }.sorted()
        assertTrue(stored[0].answers.size > 10)
        assertEquals(stored[0].answers.map { it.copy(id = 0) }.toSet(), stored[1].answers.map { it.copy(id = 0) }.toSet())
        assertEquals(stored[0].answers.size, stored[1].answers.size)
        assertEquals(stored[0].shown(), stored[1].shown())
        for ((phone, backup) in phones zip stored) {
            assertEquals(backup.shown(), phone.study.session!!.reviews.values.map { "${it.copy(stability = 0.0, difficulty = 0.0)}" }.sorted())
            // The schedule is what follows from all the answers.
            assertTrue(backup.changesTo(backup.synced(backup)).isEmpty)
        }
        phones.forEach { it.database.close() }
    }

    /** From turning it on to leaving the app. */
    @Test
    fun turnsOnAndOff() = onMain {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val relay = FakeRelay()
        val (phone, other) = List(2) { TestPhone(relay, this) }
        listOf(phone, other).forEach { it.start() }
        val sync = PhoneSync(context, phone.progress, this, relay)
        sync.onStart()
        assertNull(sync.state.value)
        phone.answer(true)
        other.sync.start()
        assertTrue(other.sync.join(sync.invite()))
        suspend fun waitFor(what: suspend () -> Boolean) { while (!what()) delay(5) }
        waitFor { sync.state.value == SyncState(done = true, others = 1) }
        waitFor { other.progress.answers().size == 1 }
        // By itself, after the next one.
        phone.answer(true)
        waitFor { other.progress.answers().size == 2 }
        relay.refuses = true
        phone.answer(true)
        waitFor { sync.state.value?.problem == SyncProblem.Other }
        assertFalse(sync.finish())
        relay.refuses = false
        assertTrue(sync.finish())
        waitFor { other.progress.answers().size == 3 }
        // Still on after a restart, as the same device.
        val again = PhoneSync(context, phone.progress, this, relay)
        assertTrue(again.finish())
        assertEquals(SyncState(done = true, others = 1), again.state.value)
        sync.turnOff()
        assertNull(PhoneSync(context, phone.progress, this, relay).state.value)
        other.database.close()
        phone.database.close()
    }
}
