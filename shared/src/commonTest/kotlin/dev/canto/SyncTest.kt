package dev.canto

import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Takes a while for everything, and sometimes fails, before or after it was done. */
private class FakeDrive(private val random: Random) : Drive {
    val files = LinkedHashMap<String, Pair<DriveFile, String>>()
    var failing = false
    var offline = false
    var reads = 0
    var written = 0
    private var ids = 0
    /** Sees every change. */
    var changed = {}

    private suspend fun <T> slowly(action: () -> T): T {
        delay(random.nextLong(5, 400))
        if (offline || failing && random.nextInt(6) == 0) throw SyncException(SyncProblem.Offline)
        val result = action()
        delay(random.nextLong(5, 400))
        if (failing && random.nextInt(6) == 0) throw SyncException(SyncProblem.Offline)
        return result
    }

    override suspend fun list() = slowly { files.values.map { it.first } }
    override suspend fun read(file: DriveFile) = slowly {
        reads++
        // It may be another by now, or gone.
        files[file.id]?.second ?: throw SyncException(SyncProblem.Other)
    }
    override suspend fun write(old: DriveFile?, name: String, text: String) = slowly {
        if (old != null && old.id !in files) throw SyncException(SyncProblem.Other)
        written += text.length
        DriveFile(old?.id ?: "id-${ids++}", name, md5(text)).also {
            files[it.id] = it to text
            changed()
        }
    }
}

private class FakeCache : SyncCache {
    val texts = HashMap<String, String>()
    override fun get(md5: String) = texts[md5]
    override fun put(md5: String, text: String) { texts[md5] = text }
    override fun keep(md5s: Set<String>) { texts.keys.retainAll(md5s) }
}

/** Does not take what was merged before the last change, as the apps do not. */
private class Device(name: String, drive: Drive, val phone: Phone, many: Int = MANY) : SyncStore {
    private var last: Backup? = null
    val syncer = Syncer(drive, name, FakeCache(), this, many = many)
    override suspend fun read() = phone.backup.also { last = it; delay(3) }
    override suspend fun take(old: Backup, new: Backup): Boolean {
        delay(3)
        if (phone.backup !== last) return false
        phone.backup = phone.backup.changed(old.changesTo(new), new)
        return true
    }
    suspend fun sync() = try { syncer.round() } catch (_: SyncException) { true }
}

/** What a database does with it. */
private fun Backup.changed(it: Changes, new: Backup): Backup {
    val slots = (it.reviews + it.noReviews).map { review -> review.slot }.toSet()
    val gone = (it.cards + it.noCards).map { card -> card.id }.toSet()
    return Backup(
        reviews.filter { it.slot !in slots } + it.reviews, cards.filter { it.id !in gone } + it.cards,
        answers.map { answer -> if (answer in it.undone) answer.copy(undone = true) else answer } + it.answers.mapIndexed { i, answer -> answer.copy(id = answers.size + i + 1L) },
        new.settings,
    )
}

/** What has to be the same everywhere. */
private fun Backup.shown() = reviews.map { "${it.copy(stability = 0.0, difficulty = 0.0)}" } + cards.map { "$it" } +
    answers.map { "${it.copy(id = 0)}" } + Stored(settings).removed.map { "removed $it" }

private fun assertSame(expected: Backup, actual: Backup) {
    val (a, b) = expected.shown().sorted() to actual.shown().sorted()
    assertEquals(a - b.toSet(), b - a.toSet())
    assertEquals(a, b)
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncTest {
    private sealed interface Act {
        data class Do(val move: Move) : Act
        /** Takes back its last answer, which may be on other devices already. */
        data object Undo : Act
        data object Sync : Act
        /** Another phone with nothing on it, in place of one that is lost, if it is not the last. */
        data object Replace : Act
        data object Wipe : Act
        data class Failing(val failing: Boolean) : Act
    }

    private companion object {
        /** So that answers move to the files of their months all the time. */
        const val FEW = 2
        const val NEWER = """{"app":"canto","version":99}"""
    }

    private data class Step(val device: Int, val wait: Long, val act: Act)

    private val steps = Arb.list(
        Arb.bind(
            Arb.int(0..2), Arb.long(0L..700L),
            Arb.choose(
                12 to moves.map(Act::Do), 10 to Arb.element(Act.Sync), 2 to Arb.element(Act.Undo), 1 to Arb.element(Act.Replace, Act.Wipe), 1 to Arb.element(Act.Failing(true), Act.Failing(false)),
            ),
            ::Step,
        ),
        0..60,
    )

    /** Of a kind with no answers from before 1.18, which [ModelTest] has. */
    private fun fresh() = Phone(Backup(emptyList(), emptyList(), emptyList(), Stored().with(Settings()).values).upgraded(), emptySet())

    private fun Phone.undo() {
        val last = backup.answers.filter { !it.undone }.maxByOrNull { it.at } ?: return
        backup = backup.copy(answers = backup.answers.map { if (it == last) it.copy(undone = true) else it }).let { it.synced(it) }
    }

    /** Three devices used at the same time, with syncs overlapping each other and the studying. */
    private suspend fun CoroutineScope.play(steps: List<Step>, seed: Long, drive: FakeDrive, clock: () -> Long): List<Device> {
        val devices = MutableList(3) { Device("device$it", drive, fresh(), FEW) }
        val running = steps.mapIndexed { i, step ->
            delay(step.wait)
            val device = devices[step.device]
            when (val act = step.act) {
                is Act.Do -> null.also { device.phone.make(act.move, 1_700_000_000_000 + clock() * 3_000_000, i * 3 + step.device, mutableListOf()) }
                Act.Undo -> null.also { device.phone.undo() }
                Act.Sync -> launch { device.sync() }
                Act.Replace -> null.also { devices[step.device] = Device("device${i + 3}", drive, fresh(), FEW) }
                Act.Wipe -> null.also { drive.files.clear() }
                is Act.Failing -> null.also { drive.failing = act.failing }
            }
        }
        running.filterNotNull().joinAll()
        return devices
    }

    @Test
    fun allDevicesEndUpTheSame() = runTest(timeout = 10.minutes) {
        checkAll(200, steps, Arb.long(0L..1_000_000L)) { steps, seed ->
            val drive = FakeDrive(Random(seed))
            val devices = coroutineScope { play(steps, seed, drive) { testScheduler.currentTime } }
            val all = devices.map { it.phone.backup }.reduce(Backup::synced)
            drive.failing = false
            // What is only in Drive counts too.
            repeat(2) { devices.forEach { it.sync() } }
            for (device in devices) {
                assertSame(devices[0].phone.backup, device.phone.backup)
                // Nothing left to do, not even on a new device.
                assertFalse(device.syncer.round())
            }
            // Nothing is lost that anyone still had.
            assertSame(all.synced(devices[0].phone.backup), devices[0].phone.backup)
            val new = Device("new", drive, fresh())
            new.sync()
            assertSame(devices[0].phone.backup, new.phone.backup)
            assertFalse(new.syncer.round())
            // What was worked out on the way is what follows from the answers.
            assertEquals(emptyList(), devices[0].phone.backup.let { it.changesTo(it.synced(it)) }.reviews)
        }
    }

    /** Whatever is in Drive once is there for good, or on a device that has not lost it. */
    @Test
    fun driveNeverForgets() = runTest(timeout = 10.minutes) {
        checkAll(200, steps, Arb.long(0L..1_000_000L)) { steps, seed ->
            val drive = FakeDrive(Random(seed))
            var before = emptySet<Answer>()
            drive.changed = {
                val now = drive.files.values.flatMap { Backup.parse(it.second).answers }.map { it.copy(id = 0) }
                val events = (now.map { it.copy(undone = false) } + now.filter { it.undone }).toSet()
                assertTrue(events.containsAll(before))
                before = events
            }
            coroutineScope { play(steps.filter { it.act != Act.Wipe }, seed, drive) { testScheduler.currentTime } }
        }
    }

    private fun Phone.answer(at: Long, card: Int = 0, knew: Boolean = true) = make(Move.Grade(card, Lang.Cantonese, knew, undone = false), at, 0, mutableListOf())

    @Test
    fun sendsLittleWhileStudying() = runTest {
        val drive = FakeDrive(Random(1))
        val (a, b) = List(2) { Device("device$it", drive, fresh()) }
        var most = 0
        repeat(350) { i ->
            a.phone.answer(1_700_000_000_000 + i * 20_000_000L, i % 3)
            val before = drive.written
            a.sync()
            most = maxOf(most, drive.written - before)
            if (i % 10 == 0) b.sync()
        }
        b.sync()
        assertEquals(350, b.phone.backup.answers.size)
        assertEquals(setOf("device0.new.json", "device0.rest.json") + listOf("2023-11", "2023-12", "2024-01").map { "device0.$it.json" }, drive.files.values.map { it.first.name }.toSet() + "device0.rest.json")
        // The file with new answers, or once in a while those of the months.
        assertTrue(drive.written / 350 < 15_000, "${drive.written / 350} on average")
        assertTrue(most < 60_000, "$most at most")
    }

    @Test
    fun keepsWhatItCannotRead() = runTest {
        val drive = FakeDrive(Random(1))
        val (a, b) = List(2) { Device("device$it", drive, fresh()) }
        a.phone.answer(1_700_000_000_000)
        a.sync()
        drive.files["newer"] = DriveFile("newer", "other.new.json", md5(NEWER)) to NEWER
        drive.files["broken"] = DriveFile("broken", "other.2024-01.json", md5("{")) to "{"
        b.sync()
        assertEquals(1, b.phone.backup.answers.size)
        assertTrue("newer" in drive.files && "broken" in drive.files)
        assertFalse(b.syncer.round())
    }

    @Test
    fun keepsTheSettingsOfTheDevice() = runTest {
        val drive = FakeDrive(Random(1))
        val (a, b) = List(2) { Device("device$it", drive, fresh()) }
        a.phone.answer(1_700_000_000_000)
        a.phone.backup = a.phone.backup.copy(settings = Stored(a.phone.backup.settings).with(Settings(newPerDay = 5)).values)
        b.phone.backup = b.phone.backup.copy(settings = Stored(b.phone.backup.settings).with(Settings(newPerDay = 20)).values)
        a.sync()
        b.sync()
        a.sync()
        assertEquals(listOf(5, 20), listOf(a, b).map { Stored(it.phone.backup.settings).settings.newPerDay })
    }

    @Test
    fun checksWhatItRead() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", md5(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", md5("abc"))
        assertEquals("57edf4a22be3c955ac49da2e2107b67a", md5("1234567890".repeat(8)))
    }

    @Test
    fun namesMonths() {
        assertEquals("1970-01", month(0))
        assertEquals("1969-12", month(-1))
        assertEquals("2024-02", month(1_709_251_199_999))
        assertEquals("2024-03", month(1_709_251_200_000))
        assertEquals("2026-12", month(1_798_300_000_000))
    }

    private fun TestScope.syncing(device: Device, states: MutableList<SyncState>) =
        Syncing(backgroundScope, device.syncer, { testScheduler.currentTime }, states::add)

    /** Both open at the same time, and what one does shows on the other without anyone asking for it. */
    @Test
    fun showsOnTheOtherWithinSeconds() = runTest {
        val drive = FakeDrive(Random(1))
        val devices = List(2) { Device("device$it", drive, fresh()) }
        val loops = devices.map { syncing(it, mutableListOf()) }
        loops.forEach { it.start() }
        delay(1.minutes * 30)
        for (i in 0..5) {
            val (from, to) = if (i % 2 == 0) devices else devices.reversed()
            from.phone.answer(1_700_000_000_000 + i, i % 3)
            loops[devices.indexOf(from)].changed()
            delay(if (i == 0) 14_000 else 8_000)
            assertEquals(i + 1, to.phone.backup.answers.size)
        }
        // Left alone, it only looks whether there is anything.
        delay(1.minutes)
        val (reads, written) = drive.reads to drive.written
        delay(1.minutes * 10)
        assertEquals(reads to written, drive.reads to drive.written)
        loops.forEach { it.stop() }
    }

    @Test
    fun goesOnWhenTheConnectionIsBack() = runTest {
        val drive = FakeDrive(Random(1)).apply { offline = true }
        val device = Device("device", drive, fresh())
        val states = ArrayList<SyncState>()
        val loop = syncing(device, states)
        loop.start()
        device.phone.answer(1_700_000_000_000)
        loop.changed()
        delay(5.minutes)
        assertEquals(SyncProblem.Offline, states.last { !it.working }.problem)
        assertNull(states.last().doneAt)
        assertTrue(states.size < 30, "Does not try all the time")
        drive.offline = false
        delay(3.minutes)
        assertNull(states.last { !it.working }.problem)
        assertEquals(1, drive.files.values.sumOf { Backup.parse(it.second).answers.size })
        loop.stop()
    }
}

class GoogleDriveTest {
    private class FakeGoogle(var answer: (Request) -> Reply) : Google {
        val requests = ArrayList<Request>()
        var tokens = arrayListOf("good")
        override suspend fun token(refused: String?): String? {
            tokens.remove(refused)
            return tokens.firstOrNull()
        }
        override suspend fun send(request: Request, token: String): Reply {
            requests += request
            return if (token == "old") Reply(401, "") else answer(request)
        }
    }

    private val file = DriveFile("1", "a.new.json", "x")

    @Test
    fun listsAllPages() = runTest {
        val google = FakeGoogle {
            Reply(200, if ("pageToken=2" in it.url) """{"files":[]}""" else """{"kind":"x","nextPageToken":"2","files":[{"id":"1","name":"a.new.json","md5Checksum":"x"}]}""")
        }
        assertEquals(listOf(file), GoogleDrive(google).list())
        assertEquals(2, google.requests.size)
    }

    @Test
    fun writes() = runTest {
        val google = FakeGoogle { Reply(200, """{"id":"1","name":"a.new.json","md5Checksum":"x"}""") }
        assertEquals(file, GoogleDrive(google).write(null, "a.new.json", "{}"))
        assertEquals(file, GoogleDrive(google).write(file, "a.new.json", "{}"))
        val (new, old) = google.requests
        assertEquals("POST", new.method)
        assertTrue("""{"name":"a.new.json","parents":["appDataFolder"]}""" in new.body!! && new.body.endsWith("\r\n\r\n{}\r\n--chucken-file--"))
        assertEquals("PATCH" to "{}", old.method to old.body)
        assertTrue("/files/1?" in old.url)
    }

    @Test
    fun saysWhatIsWrong() = runTest {
        suspend fun problem(google: FakeGoogle) = try { GoogleDrive(google).list(); null } catch (e: SyncException) { e.problem }
        assertEquals(SyncProblem.Offline, problem(FakeGoogle { Reply(0, "") }))
        assertEquals(SyncProblem.Full, problem(FakeGoogle { Reply(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""") }))
        assertEquals(SyncProblem.Other, problem(FakeGoogle { Reply(500, "") }))
        assertEquals(SyncProblem.Other, problem(FakeGoogle { Reply(200, "<html>") }))
        assertEquals(SyncProblem.SignIn, problem(FakeGoogle { Reply(200, """{"files":[]}""") }.apply { tokens = arrayListOf("old") }))
        // Another one is good.
        assertNull(problem(FakeGoogle { Reply(200, """{"files":[]}""") }.apply { tokens = arrayListOf("old", "good") }))
    }
}
