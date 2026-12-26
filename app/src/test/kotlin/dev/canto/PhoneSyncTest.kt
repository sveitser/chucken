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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Answers as Google does. */
class FakeGoogle : Google {
    private val files = LinkedHashMap<String, Pair<String, String>>()
    var status = 0

    @Synchronized
    private fun answer(request: Request): String {
        val id = request.url.substringBefore('?').substringAfterLast('/')
        fun about(id: String) = JSONObject().put("id", id).put("name", files[id]!!.first).put("md5Checksum", md5(files[id]!!.second))
        return when (request.method) {
            "GET" -> if (id == "files") JSONObject().put("files", JSONArray(files.keys.map(::about))).toString() else files[id]!!.second
            "PATCH" -> {
                files[id] = files[id]!!.first to request.body!!
                about(id).toString()
            }
            else -> {
                val (about, text) = request.body!!.split("\r\n\r\n").drop(1).map { it.substringBefore("\r\n--") }
                val new = "id${files.size}"
                files[new] = JSONObject(about).getString("name") to text
                about(new).toString()
            }
        }
    }

    val answers get() = files.values.flatMap { Backup.parse(it.second).answers }.map { it.copy(id = 0) }.toSet()

    override suspend fun token(refused: String?) = "token"

    override suspend fun send(request: Request, token: String): Reply {
        delay(5)
        return if (status != 0) Reply(status, "") else Reply(200, answer(request))
    }
}

/** What a phone stores and shows, with everything but Google and the screen. */
private class TestPhone(google: Google, private val scope: CoroutineScope) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = UUID.randomUUID().toString()
    val database = Room.inMemoryDatabaseBuilder<CantoDatabase>(context).setDriver(AndroidSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val store = SettingsStore(PreferenceDataStoreFactory.create { File(context.cacheDir, "$name.preferences_pb") })
    val progress = Progress(database.dao(), store, scope)
    private val deck = List(30) { Card("deck-$it", "card $it", "", "", "", "收聲", "sau1 seng1") }
    var study = Study.empty(Random(1))
    private val given = HashSet<Long>()
    private var clock = 1_800_000_000_000 + name.hashCode()
    private val cache = object : SyncCache {
        val texts = HashMap<String, String>()
        override fun get(md5: String) = texts[md5]
        override fun put(md5: String, text: String) { texts[md5] = text }
        override fun keep(md5s: Set<String>) { texts.keys.retainAll(md5s) }
    }
    val syncer = Syncer(GoogleDrive(google), name, cache, progress, Dispatchers.Default)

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
            act { it.load(deck, all.reviews, Stored(all.settings), now()) }
        }
        val start = progress.read()
        act { it.load(deck, start.reviews, Stored(start.settings), now()) }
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
        val google = FakeGoogle()
        val phones = List(2) { TestPhone(google, this) }
        phones.forEach { it.start() }
        val random = Random.Default
        val syncs = phones.map { phone -> launch { repeat(15) { phone.syncer.round() } } }
        while (syncs.any { it.isActive }) {
            val phone = phones[random.nextInt(2)]
            if (random.nextInt(6) == 0) phone.undo() else phone.answer(random.nextInt(3) > 0)
            if (random.nextInt(3) == 0) delay(random.nextLong(1, 25)) else yield()
        }
        repeat(2) { phones.forEach { it.syncer.round() } }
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
        assertEquals(stored[0].answers.size, google.answers.map { it.copy(undone = false) }.toSet().size)
        phones.forEach { it.database.close() }
    }

    /** From turning it on to leaving the app. */
    @Test
    fun turnsOnAndOff() = onMain {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val google = FakeGoogle()
        val phone = TestPhone(google, this)
        phone.start()
        val sync = PhoneSync(context, phone.progress, this, google)
        sync.onStart()
        assertNull(sync.state.value)
        phone.answer(true)
        sync.turnOn()
        suspend fun waitFor(what: () -> Boolean) { while (!what()) delay(5) }
        waitFor { sync.state.value?.doneAt != null }
        assertEquals(1, google.answers.size)
        // By itself, after the next one.
        phone.answer(true)
        waitFor { google.answers.size == 2 }
        google.status = 503
        phone.answer(true)
        waitFor { sync.state.value?.problem == SyncProblem.Other }
        google.status = 0
        assertTrue(sync.once())
        assertEquals(3, google.answers.size)
        // Still on after a restart, as the same device.
        val again = PhoneSync(context, phone.progress, this, google)
        assertTrue(again.state.value != null)
        again.once()
        assertEquals(3, google.answers.size)
        sync.turnOff()
        assertNull(PhoneSync(context, phone.progress, this, google).state.value)
        phone.database.close()
    }
}
