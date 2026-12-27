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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Signing takes long in JavaScript, and what is random here is the same code everywhere: so it does only one in so many of it. */
internal expect val PORTION: Int

private const val START = 1_800_000_000_000

/** Some relays, and what time it is. */
private class World(val test: TestScope, val relays: List<FakeRelay>) {
    val names = relays.indices.map { "relay$it" }
    var slept = 0L
    val now get() = test.now + slept
    val network = Network { name, use -> relays[names.indexOf(name)].connect(use) }
}

@OptIn(ExperimentalCoroutinesApi::class)
private val TestScope.now get() = START + testScheduler.currentTime

/** Does not take what was merged before the last change, as the apps do not. [wrong] is how far its clock is off. */
private class Device(world: World, val phone: Phone, wrong: Long = 0, many: Int = MANY, full: Int = FULL, val shelf: FakeShelf = FakeShelf()) : SyncStore {
    val states = ArrayList<SyncState?>()
    private var last: Backup? = null
    val sync = Sync(world.test.backgroundScope, this, shelf, world.network, { world.now + wrong }, kotlin.coroutines.EmptyCoroutineContext, world.names, many, full, states::add)
    val key get() = Regex("\"key\":\"(\\w+)\"").find(shelf.group!!)!!.groupValues[1]
    override suspend fun read() = phone.backup.also { last = it; delay(3) }
    override suspend fun take(old: Backup, new: Backup): Boolean {
        delay(3)
        if (phone.backup !== last) return false
        phone.backup = phone.backup.changed(old.changesTo(new), new)
        return true
    }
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
        data object Open : Act
        data object Close : Act
        /** All of them, for longer than a day. */
        data object Sleep : Act
        /** Another phone with nothing on it, in place of one that is lost. */
        data object Replace : Act
        /** A relay forgets everything. */
        data class Wipe(val relay: Int) : Act
        data class Failing(val relay: Int, val failing: Boolean) : Act
        data class Offline(val relay: Int, val offline: Boolean) : Act
    }

    private data class Step(val device: Int, val wait: Long, val act: Act)

    private val steps = Arb.list(
        Arb.bind(
            Arb.int(0..2), Arb.choose(8 to Arb.long(0L..700L), 1 to Arb.element(30_000L)),
            Arb.choose(
                12 to moves.map(Act::Do), 6 to Arb.element(Act.Open, Act.Close), 2 to Arb.element(Act.Undo),
                1 to Arb.element(Act.Replace, Act.Sleep, Act.Wipe(0), Act.Wipe(1)),
                2 to Arb.bind(Arb.int(0..1), Arb.element(true, false), Arb.element(true, false)) { relay, on, kind -> if (kind) Act.Failing(relay, on) else Act.Offline(relay, on) },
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

    private fun TestScope.world(relays: Int = 2, seed: Long = 1, limit: Int = 500) = World(this, List(relays) { FakeRelay(Random(seed + it), limit) })

    /** Few answers in a file, so that they move all the time, and clocks that are wrong. */
    private fun busy(world: World, i: Int) = Device(world, fresh(), listOf(0L, -2 * 3_600_000L, 600_000L)[i % 3], many = 2, full = 5)

    /** Three devices of a person, used at the same time. */
    private suspend fun World.play(steps: List<Step>, onKey: (String) -> Unit = {}): List<Device> {
        val devices = MutableList(3) { busy(this, it) }
        val code = devices[0].sync.invite()
        onKey(devices[0].key)
        devices.forEach { assertTrue(it.sync.join(code)) }
        steps.forEachIndexed { i, step ->
            delay(step.wait)
            val device = devices[step.device]
            when (val act = step.act) {
                is Act.Do -> device.phone.make(act.move, now, i * 3 + step.device, mutableListOf())
                Act.Undo -> device.phone.undo()
                Act.Open -> device.sync.start()
                Act.Close -> device.sync.stop()
                Act.Sleep -> slept += 100_000_000
                Act.Replace -> {
                    device.sync.stop()
                    devices[step.device] = busy(this, step.device).also { it.sync.join(code) }
                }
                is Act.Wipe -> relays[act.relay].events.clear()
                is Act.Failing -> relays[act.relay].failing = act.failing
                is Act.Offline -> relays[act.relay].offline = act.offline
            }
            device.sync.changed()
        }
        devices.forEach { it.sync.stop() }
        return devices
    }

    @Test
    fun allDevicesEndUpTheSame() = runTest(timeout = 10.minutes) {
        checkAll(150 / PORTION, steps, Arb.long(0L..1_000_000L)) { steps, seed ->
            // Gives a few files at a time only.
            val world = world(seed = seed, limit = 6)
            val devices = world.play(steps)
            val all = devices.map { it.phone.backup }.reduce(Backup::synced)
            world.relays.forEach { it.failing = false; it.offline = false }
            // By then, everybody has another look at all of it.
            world.slept += 100_000_000
            // What is only on a relay counts too.
            repeat(2) { devices.forEach { assertTrue(it.sync.finish()) } }
            devices.forEach { assertSame(devices[0].phone.backup, it.phone.backup) }
            // Nothing is lost that anyone still had.
            assertSame(all.synced(devices[0].phone.backup), devices[0].phone.backup)
            // Nothing left to do, and not even one of the relays is needed.
            val written = world.relays.map { it.written }
            devices.forEach { assertTrue(it.sync.finish()) }
            assertEquals(written, world.relays.map { it.written })
            for (relay in world.relays) {
                world.relays.forEach { it.offline = it !== relay }
                val new = Device(world, fresh())
                new.sync.join(devices[0].sync.invite())
                assertTrue(new.sync.finish())
                assertSame(devices[0].phone.backup, new.phone.backup)
            }
            // What was worked out on the way is what follows from the answers.
            assertEquals(emptyList(), devices[0].phone.backup.let { it.changesTo(it.synced(it)) }.reviews)
        }
    }

    /** Whatever was on a relay once stays there, unless it loses it itself. */
    @Test
    fun relaysNeverForget() = runTest(timeout = 10.minutes) {
        checkAll(150 / PORTION, steps, Arb.long(0L..1_000_000L)) { steps, seed ->
            val world = world(seed = seed, limit = 6)
            lateinit var keys: Keys
            for (relay in world.relays) {
                val read = HashMap<String, Set<Answer>>()
                /** Taking back counts by itself. */
                fun answers(note: Note) = read.getOrPut(note.id) { Backup.parse(keys.open(note)!!.second).answers.flatMapTo(HashSet()) { listOf(it.copy(id = 0), it.copy(id = 0, undone = false)) } }
                relay.replaced = { old -> assertEquals(emptySet(), answers(old) - relay.events.values.flatMap(::answers).toSet()) }
            }
            world.play(steps.filter { it.act !is Act.Wipe }) { keys = Keys(it) }
        }
    }

    private fun Phone.answer(at: Long, card: Int = 0, knew: Boolean = true) = make(Move.Grade(card, Lang.Cantonese, knew, undone = false), at, 0, mutableListOf())

    private fun pair(world: World) = List(2) { Device(world, fresh()) }.also { (a, b) -> b.sync.join(a.sync.invite()) }

    /** Both open at the same time, and what one does shows on the other without anyone asking for it. */
    @Test
    fun showsOnTheOtherWithinSeconds() = runTest {
        val world = world(5)
        val devices = pair(world)
        devices.forEach { it.sync.start() }
        delay(30.minutes)
        for (i in 0..5) {
            val (from, to) = if (i % 2 == 0) devices else devices.reversed()
            from.phone.answer(now, i % 3)
            from.sync.changed()
            delay(3.seconds)
            assertEquals(i + 1, to.phone.backup.answers.size)
        }
        assertEquals(SyncState(done = true, others = 1), devices[0].sync.state)
        // Left alone, it only looks whether somebody is there, and draws nothing.
        delay(1.minutes)
        fun work() = world.relays.map { it.written } + devices.map { it.states.size } + devices.map { it.shelf.texts.size }
        val (before, sent) = work() to world.relays.sumOf { it.sent }
        delay(10.minutes)
        assertEquals(before, work())
        assertTrue(world.relays.sumOf { it.sent } - sent < 200)
    }

    @Test
    fun picksUpWhereTheOtherLeftOff() = runTest {
        val world = world(5)
        val (a, b) = pair(world)
        a.phone.answer(now)
        assertTrue(a.sync.finish())
        // Two relays are gone since, and one has lost it.
        world.relays.take(2).forEach { it.offline = true }
        world.relays[2].events.clear()
        world.slept += 4_000_000_000
        assertTrue(b.sync.finish())
        assertSame(a.phone.backup, b.phone.backup)
        assertEquals(1, b.phone.backup.answers.size)
        // The one that lost it has it again.
        world.relays.forEach { it.offline = it !== world.relays[2] }
        val new = Device(world, fresh())
        new.sync.join(a.sync.invite())
        new.sync.finish()
        assertEquals(1, new.phone.backup.answers.size)
    }

    @Test
    fun sendsLittleWhileStudying() = runTest(timeout = 5.minutes) {
        val world = world(1)
        val (a, b) = pair(world)
        a.sync.start()
        var most = 0
        delay(1.minutes)
        repeat(350) { i ->
            a.phone.answer(now, i % 3)
            val before = world.relays[0].written
            a.sync.changed()
            delay(10.seconds)
            most = maxOf(most, world.relays[0].written - before)
        }
        assertTrue(b.sync.finish())
        assertEquals(350, b.phone.backup.answers.size)
        assertTrue(world.relays[0].written / 350 < 5_000, "${world.relays[0].written / 350} on average")
        assertTrue(most < 30_000, "$most at most")
    }

    /** Some relays take no more than 128 kB. */
    @Test
    fun yearsOfAnswersFit() = runTest(timeout = 5.minutes) {
        val world = world(1)
        val (a, b) = pair(world)
        val random = Random(1)
        val cards = List(2000) { UserCard(id = START + it, english = "a card with some text $it", simplified = "一张卡片$it", traditional = "一張卡片$it", pinyin = "yì zhāng kǎ piàn", cantonese = "一張卡片$it", jyutping = "jat1 zoeng1 kaat1 pin2") }
        a.phone.backup = Backup(emptyList(), cards, List(20_000) {
            Answer(it + 1L, START - it * 500_000L + random.nextInt(400_000), 20_000L - it / 170, "deck-${random.nextInt(2000)}-of-the-cards", Lang.entries.random(random), random.nextInt(4) > 0, random.nextLong(60_000), random.nextLong(90_000), random.nextInt(4))
        }, a.phone.backup.settings)
        assertTrue(a.sync.finish())
        assertTrue(world.relays[0].biggest < 120_000, "${world.relays[0].biggest}")
        assertTrue(world.relays[0].events.size < 30)
        assertTrue(b.sync.finish())
        assertEquals(20_000 to 2000, b.phone.backup.run { answers.size to this.cards.size })
    }

    @Test
    fun keepsWhatItCannotRead() = runTest {
        val world = world(1)
        val (a, b) = pair(world)
        a.phone.answer(now)
        a.sync.finish()
        val keys = Keys(a.key)
        val strange = listOf(keys.seal("other.new", """{"app":"canto","version":99}""", now / 1000), keys.seal("other.0", "{", now / 1000), Keys(Keys.random()).seal("x.new", "", now / 1000).copy(pubkey = keys.author))
        strange.forEach { world.relays[0].events[it.pubkey to it.name] = it }
        assertTrue(b.sync.finish())
        assertEquals(1, b.phone.backup.answers.size)
        assertTrue(world.relays[0].events.values.containsAll(strange))
        val written = world.relays[0].written
        assertTrue(b.sync.finish())
        assertEquals(written, world.relays[0].written)
    }

    @Test
    fun startsAgainWithWhatWasCutShort() = runTest {
        val world = world()
        val (a, b) = pair(world)
        a.phone.answer(now)
        a.sync.finish()
        b.sync.finish()
        b.shelf.texts.keys.toList().forEach { b.shelf.texts[it] = b.shelf.texts[it]!!.let { text -> if (it.startsWith("seen")) text else text.take(50) } }
        a.phone.answer(now + 1)
        a.sync.finish()
        // As the same device, after the app was closed.
        val again = Device(world, b.phone, shelf = b.shelf)
        assertTrue(again.sync.finish())
        assertEquals(2, again.phone.backup.answers.size)
        assertEquals(SyncState(done = true, others = 1), again.sync.state)
    }

    @Test
    fun keepsTheSettingsOfTheDevice() = runTest {
        val (a, b) = pair(world())
        a.phone.answer(now)
        a.phone.backup = a.phone.backup.copy(settings = Stored(a.phone.backup.settings).with(Settings(newPerDay = 5)).values)
        b.phone.backup = b.phone.backup.copy(settings = Stored(b.phone.backup.settings).with(Settings(newPerDay = 20)).values)
        listOf(a, b, a).forEach { it.sync.finish() }
        assertEquals(listOf(5, 20), listOf(a, b).map { Stored(it.phone.backup.settings).settings.newPerDay })
    }

    @Test
    fun goesOnWhenTheConnectionIsBack() = runTest {
        val world = world()
        world.relays.forEach { it.offline = true }
        val device = Device(world, fresh())
        device.sync.invite()
        device.sync.start()
        device.phone.answer(now)
        device.sync.changed()
        delay(10.minutes)
        assertEquals(SyncProblem.Offline, device.sync.state!!.problem)
        assertFalse(device.sync.state!!.done)
        assertTrue(device.states.size < 5, "Does not draw all the time")
        world.relays[1].offline = false
        delay(90.seconds)
        assertEquals(SyncState(done = true), device.sync.state)
        assertFalse(world.relays[1].events.isEmpty())
    }

    @Test
    fun saysWhenNoRelayWantsIt() = runTest {
        val world = world()
        world.relays.forEach { it.refuses = "blocked: go away" }
        val device = Device(world, fresh())
        device.sync.invite()
        assertFalse(device.sync.finish())
        assertEquals(SyncProblem.Other, device.sync.state!!.problem)
        // One is enough.
        world.relays[1].refuses = null
        assertTrue(device.sync.finish())
        assertEquals(SyncState(done = true), device.sync.state)
    }

    @Test
    fun tellsItsNameToRelaysThatAsk() = runTest {
        val world = World(this, listOf(FakeRelay(Random(1), asksForNames = true)))
        val (a, b) = pair(world)
        a.phone.answer(now)
        listOf(a, b).forEach { it.sync.start() }
        delay(1.minutes)
        assertEquals(1, b.phone.backup.answers.size)
    }

    /** Whichever device shows its code, and whichever scans it, all that either was connected with end up together. */
    @Test
    fun connectsGroups() = runTest(timeout = 5.minutes) {
        // The keys are other ones each time.
        repeat(10 / PORTION) { for (first in listOf(false, true)) for (second in listOf(false, true)) for (open in listOf(false, true)) {
            val world = world()
            val (a, a2) = pair(world)
            val (b, b2) = pair(world)
            // One with nobody else, that only showed its code, as a computer does.
            val alone = Device(world, fresh())
            val all = listOf(a, a2, b, b2, alone)
            all.forEachIndexed { i, device -> device.phone.answer(now + i); if (open) device.sync.start() else device.sync.finish() }
            if (first) a.sync.join(alone.sync.invite()) else alone.sync.join(a.sync.invite())
            if (open) delay(20.seconds)
            if (second) b.sync.join(a2.sync.invite()) else a2.sync.join(b.sync.invite())
            // Some come back only much later.
            repeat(4) { if (open) delay(1.minutes) else { world.slept += 300_000_000; all.forEach { it.sync.finish() } } }
            assertEquals(1, all.map { it.key }.toSet().size, "$first $second $open")
            all.forEach {
                assertEquals(5, it.phone.backup.answers.size)
                assertEquals(SyncState(done = true, others = 4), it.sync.state, "$first $second $open")
            }
            all.forEach { it.sync.stop() }
        } }
    }

    @Test
    fun stops() = runTest {
        val world = world()
        val (a, b) = pair(world)
        listOf(a, b).forEach { it.sync.start() }
        delay(10.seconds)
        a.sync.turnOff()
        assertNull(a.sync.state)
        assertNull(a.shelf.group)
        a.phone.answer(now)
        a.sync.changed()
        delay(1.minutes)
        assertEquals(0, b.phone.backup.answers.size)
        assertTrue(a.shelf.texts.isEmpty())
        // Not the same key again, for whoever may have the old one.
        val code = b.sync.invite()
        assertEquals(code, b.sync.invite())
        assertNotEquals(code, a.sync.invite())
        assertFalse(a.sync.join("https://example.com/#join=abc"))
        assertFalse(a.sync.join("WIFI:S:home;;"))
    }

    /** What a relay, or anyone who listens there, gets to see. */
    @Test
    fun relaysCannotReadIt() = runTest {
        val world = world(1)
        val device = Device(world, fresh())
        device.sync.invite()
        device.phone.answer(now)
        device.sync.finish()
        val seen = RELAY_JSON.encodeToString(world.relays[0].events.values.toList())
        for (secret in listOf(device.key, "canto", "new", "rest", device.phone.backup.answers[0].cardKey, "${device.phone.backup.answers[0].at}")) assertFalse(secret in seen, secret)
    }

    @Test
    fun noticesAnyChange() {
        val keys = Keys("00".repeat(31) + "07")
        val event = keys.seal("a.new", "text", 5)
        assertEquals("a.new" to "text", keys.open(event))
        val other = keys.seal("a.0", "text", 5)
        for (changed in listOf(
            event.copy(at = 6), event.copy(tags = other.tags), event.copy(content = other.content), event.copy(content = ""), event.copy(content = "?"),
            event.copy(content = event.content.replaceRange(30, 31, if (event.content[30] == 'A') "B" else "A")), Keys(Keys.random()).seal("a.new", "text", 5),
        )) assertNull(keys.open(changed))
        // Not the same twice.
        assertNotEquals(event.content, keys.seal("a.new", "text", 5).content)
    }

    /** From the standards, so that all platforms do the same. */
    @Test
    fun knowsItsCryptography() {
        fun hex(text: String) = text.hexToByteArray()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256("abc".encodeToByteArray()).toHexString())
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", hmacSha256("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()).toHexString())
        // BIP 340, vector 0.
        assertEquals("f9308a019258c31049344f85f89d5229b531c845836f99b08601f113bce036f9", publicKey(hex("00".repeat(31) + "03")).toHexString())
        assertEquals(64, sign(ByteArray(32), hex("00".repeat(31) + "03")).size)
        // The GCM paper's test case 16.
        val key = hex("feffe9928665731c6d6a8f9467308308".repeat(2))
        val nonce = hex("cafebabefacedbaddecaf888")
        val text = hex("d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39")
        val about = hex("feedfacedeadbeeffeedfacedeadbeefabaddad2")
        val sealed = encrypt(key, nonce, text, about)
        assertEquals("522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f662" + "76fc6ece0f4e1768cddf8853bb2d551b", sealed.toHexString())
        assertContentEquals(text, decrypt(key, nonce, sealed, about))
        // What zlib itself makes of "abc" a hundred times.
        assertEquals("abc".repeat(100), inflate(hex("789c4b4c4a4e1c45c42100884d72d9")).decodeToString())
        assertContentEquals(ByteArray(0), inflate(deflate(ByteArray(0))))
        val long = ByteArray(200_000) { (it * it / 7).toByte() }
        assertContentEquals(long, inflate(deflate(long)))
    }
}
