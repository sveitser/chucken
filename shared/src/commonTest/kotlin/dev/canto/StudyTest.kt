package dev.canto

import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val DECK = listOf(
    "我好想做返嘢。" to "ngo5 hou2 soeng2 zou6 faan1 je5", "得啦，講下笑咋。" to "dak1 laa1 gong2 haa5 siu3 zaa3", "幾耐冇飲茶呢，你哋？" to "gei2 noi6 mou5 jam2 caa4 ne1 nei5 dei6",
    "收聲" to "sau1 seng1", "食飯" to "sik6 faan6", "OK" to "OK",
).let { texts -> List(18) { i -> texts[i % 6].let { (text, reading) -> Card("deck-$i", "card $i", "", "", "", text, reading, topics = setOf(if (i % 3 == 0) Topic.Food else Topic.Work)) } } }

/** What an app is around [Study], with a list for a database and a clock that only goes when told to. */
private class App(settings: Settings = Settings(newPerDay = 5), var cards: List<Card> = DECK) {
    var store = Backup(emptyList(), emptyList(), emptyList(), Stored().with(settings).values)
    var millis = (Fading.SINCE + 100) * 86_400_000L
    val now get() = Now(at = millis + 7, ticks = millis, day = millis / 86_400_000)
    var study = Study.empty(Random(1)).load(cards, emptyList(), emptyList(), Stored(store.settings), now).study
    val said = ArrayList<Say>()
    var waits: Long? = null
    /** Cards graded since the last question between them. */
    var graded = 0

    val card get() = study.session!!.current?.key
    val left get() = study.session!!.queue.size

    fun act(event: Study.(Now) -> Outcome): Outcome {
        millis++
        val before = study
        val outcome = study.event(now)
        study = outcome.study
        outcome.write?.let { store = store.with(it) }
        outcome.say?.let(said::add)
        waits = outcome.wait ?: waits
        (outcome.write as? Write.Graded)?.let { if (!ToneQuestion.isTone(it.answer.cardKey)) graded++ }
        if (outcome.ask) {
            assertTrue(!before.asking && (study.asking || before.tones != null))
            act { ask(practice(it), it) }
        }
        return outcome
    }

    fun answer(knew: Boolean = true) {
        act { reveal(it) }
        act { grade(knew, it) }
    }

    fun pick(right: Boolean = true) = act { now -> pickTone(study.tones?.question?.run { if (right) tone else choices.first { possible(it) && tone !in it }[0] } ?: 1, now) }

    fun change(settings: Settings) {
        store = store.copy(settings = Stored(store.settings).with(settings).values)
        act { withSettings(settings, it) }
    }
}

class StudyTest {
    /** Something someone can do, with a [name] for when it fails. */
    private class Event(val name: String, val run: App.() -> Unit) {
        override fun toString() = name
    }

    private val odd = listOf(
        Event("reveal") { act { reveal(it) } },
        Event("grade") { act { grade(true, it) } },
        Event("next") { act { next(it) } },
        Event("stopTones") { act { stopTones() } },
        Event("start") { act { start(it) } },
        Event("learnMore") { act { learnMore(it) } },
        Event("lookBack") { act { lookBack(it) } },
        Event("lookOn") { act { lookOn(it) } },
        Event("ask") { act { ask(practice(it), it) } },
    )

    /** Anything in any order, also when it makes no sense. */
    private val events: Arb<List<Event>> = Arb.list(
        Arb.choose(
            10 to Arb.boolean().map { knew -> Event("answer $knew") { answer(knew) } },
            2 to Arb.element(odd),
            3 to Arb.element(Event("undo") { act { undo(it) } }),
            1 to Arb.element(Event("remove") { act { remove(it) } }),
            1 to Arb.int(0..17).map { i -> Event("setRemoved $i") { act { setRemoved("deck-$i", i % 2 == 0, it) } } },
            3 to Arb.boolean().map { right -> Event("tone $right") { pick(right); act { next(it) } } },
            1 to Arb.long(1L..60L).map { hours -> Event("$hours hours") { millis += hours * 3_600_000; act { resume(it) } } },
            1 to Arb.int(0..3).map { i ->
                Event("settings $i") { change(Settings(newPerDay = 2 + i, mixTones = i > 0, front = Lang.sides[i / 3], topic = Topic.Food.takeIf { i == 2 }, autoSpeak = i != 1, soundAfter = listOf(3, 0, 1, Settings.NEVER)[i])) }
            },
            1 to Arb.boolean().map { adds ->
                Event(if (adds) "add own card" else "delete own card") {
                    // Its number is the time, so that none comes twice.
                    cards = if (adds) listOf(Card("user-${now.at}", "own", "", "", "", "你好", "nei5 hou2")) + cards else cards.drop(if (UserCard.isKey(cards[0].key)) 1 else 0)
                    // Deleting a card deletes its progress, as the apps do.
                    store = store.copy(reviews = store.reviews.filter { review -> cards.any { it.key == review.cardKey } || !UserCard.isKey(review.cardKey) })
                    act { withCards(cards, it) }
                }
            },
        ),
        0..60,
    )

    private fun App.check() {
        val session = study.session!!
        val stored = Stored(store.settings)
        assertEquals(store.reviews.toSet(), study.reviews.values.toSet(), "What is stored is what is on screen")
        assertEquals(emptyList(), Stored(store.upgraded().settings).bases, "The answers explain all progress, which merging counts on")
        assertEquals(session.queue.size, session.queue.map { it.key }.toSet().size, "Every card once")
        assertTrue(session.queue.none { it.key in stored.removed })
        assertEquals(store.reviews.filter { it.front == session.front && !ToneQuestion.isTone(it.cardKey) }.toSet(), session.reviews.values.toSet())
        assertTrue(store.answers.all { it.revealMillis in 0..it.totalMillis || it.picked in 1..6 })
        assertFalse(study.asking && study.tones == null)
        assertFalse(study.asking && study.canUndo)
        assertFalse(study.asking && study.tones?.back == true)
        if (session.current == null) assertFalse(study.revealed)
        // How much is hidden follows from what is stored. Which places does not, but stays while the card is on screen.
        val fading = Fading(stored.settings.soundAfter, store.answers)
        val faded = study.faded
        assertEquals(session.current?.takeIf { session.front == Lang.Cantonese }?.let { fading.of(it, 0) }?.run { listOf(shows, characters.size, then, helps) }, faded?.run { listOf(shows, characters.size, then, helps) })
        assertEquals(faded, study.faded)
    }

    @Test
    fun whateverHappens() = runTest {
        checkAll(300, events) { events ->
            val app = App()
            for (event in events) {
                event.run(app)
                app.check()
            }
            // Starting the app again finds the same.
            val again = Study.empty().load(app.cards, app.store.reviews, app.store.answers, Stored(app.store.settings), app.now).study
            app.act { withCards(app.cards, it) }
            assertEquals(app.study.session!!.queue.map { it.key }.toSet(), again.session!!.queue.map { it.key }.toSet())
            assertEquals(app.study.moreNew, again.moreNew)
            assertEquals(app.study.nextReview, again.nextReview)
        }
    }

    @Test
    fun undoingGivesBackWhatWasThere() = runTest {
        checkAll(300, events, Arb.boolean(), Arb.boolean()) { events, knew, removes ->
            val app = App()
            for (event in events) event.run(app)
            app.act { stopTones() }
            app.act { reveal(it) }
            if (app.card == null) return@checkAll
            val (study, store) = app.study to app.store
            if (removes) app.act { remove(it) } else app.act { grade(knew, it) }
            assertNotEquals(study.session, app.study.session)
            app.act { stopTones() }
            app.act { undo(it) }
            assertEquals(study.session, app.study.session)
            assertEquals(study.canUndo, app.study.canUndo)
            assertEquals(study.faded, app.study.faded, "The same places are hidden")
            assertTrue(app.study.revealed && app.study.turn != study.turn)
            assertEquals(store.reviews.toSet(), app.store.reviews.toSet())
            assertEquals(Stored(store.settings).removed, Stored(app.store.settings).removed)
            // The answer taken back stays in the log, marked.
            assertEquals(store.answers, app.store.answers.take(store.answers.size))
            assertEquals(if (removes) emptyList() else listOf(true), app.store.answers.drop(store.answers.size).map { it.undone })
        }
    }

    @Test
    fun gradesOnlyWhatWasRevealed() {
        val app = App()
        app.act { grade(true, it) }
        assertEquals(emptyList(), app.store.answers)
        app.millis += 1_000
        app.act { reveal(it) }
        app.act { played() }
        app.millis += 500
        app.act { reveal(it) }
        app.act { grade(true, it) }
        assertEquals("deck-1", app.card)
        assertEquals(listOf(1_002L, 1_505L, 1L), app.store.answers.single().run { listOf(revealMillis, totalMillis, plays.toLong()) })
        app.answer(knew = false)
        // The missed one is still there, the time starts anew.
        assertEquals(4 to 1, app.left to app.study.session!!.done)
        assertEquals(listOf(1L, 2L, 0L), app.store.answers.last().run { listOf(revealMillis, totalMillis, plays.toLong()) })
    }

    @Test
    fun speaksByItself() {
        val app = App(Settings(newPerDay = 2))
        app.act { start(it) }
        app.answer()
        app.answer()
        assertEquals(listOf("deck-0" to Lang.Cantonese, "deck-0" to Lang.Mandarin, "deck-1" to Lang.Cantonese, "deck-1" to Lang.Mandarin), app.said.map { it.card.key to it.lang })
        assertTrue(app.act { undo(it) }.hush)
        assertEquals(4, app.said.size)
        for (quiet in listOf(Settings(autoSpeak = false), Settings(front = Lang.Mandarin, mandarin = false))) {
            val other = App(quiet)
            other.act { start(it) }
            assertEquals(emptyList(), other.said)
        }
    }

    @Test
    fun asksForAToneAfterEveryThirdCard() {
        val app = App(Settings(newPerDay = 10, mixTones = true))
        repeat(2) { round ->
            repeat(3) {
                assertFalse(app.study.asking)
                app.answer()
            }
            assertEquals(7 - 3 * round, app.left)
            assertTrue(app.study.asking && app.study.tones?.question != null)
            // Neither goes on under the question.
            val before = app.store
            app.answer()
            app.act { undo(it) }
            assertEquals(before, app.store)
            app.pick()
            assertEquals(1_000, app.waits)
            // The result shows, and only the first choice counted.
            app.pick(right = false)
            assertTrue(app.study.asking)
            app.act { next(it) }
            assertNull(app.study.tones)
        }
        assertEquals(listOf(6, 2), app.store.answers.partition { !ToneQuestion.isTone(it.cardKey) }.toList().map { it.size })
        // Undo takes back the card, not the tone.
        app.act { undo(it) }
        assertEquals(listOf("deck-5"), app.store.answers.filter { it.undone }.map { it.cardKey })
    }

    @Test
    fun meetsAVoiceBeforeItAsksWhatItSays() {
        val snippets = listOf("宏觀經濟" to "wang4 gun1 ging1 zai3", "西方國家" to "sai1 fong1 gwok3 gaa1").map { (said, jyutping) ->
            Snippet(1, Card("voice-$said", "", "", "", "", said, jyutping), 1, Clip(said, "a.zip", 0, 1, 0, 40, 0), 5, 12, 0)
        }
        // They speak even if cards do not.
        val app = App(Settings(newPerDay = 5, autoSpeak = false))
        app.act { ask(practice(it, snippets), it) }
        assertNull(app.study.tones?.question?.heard)
        // Choosing it on the page starts again.
        app.act { withSettings(Settings(newPerDay = 5, autoSpeak = false, drill = Drill.Sounds), it) }
        app.act { ask(practice(it, snippets), it) }
        val hello = app.study.tones!!.hello!!
        assertEquals(hello.card.key, app.said.last().card.key)
        app.pick()
        assertEquals(0, app.store.answers.size)
        app.act { met(it) }
        val question = app.study.tones!!.question!!
        assertEquals(question.sound(Settings()).key, app.said.last().card.key)
        assertEquals(1, app.said.count { it.card.key.startsWith("syllable-") })
        // Once it is known what it is, all that was said is heard.
        app.act { pickTone(4, it) }
        assertEquals(listOf(question.sound(Settings()).key, question.card.key), app.said.takeLast(2).map { it.card.key })
        assertEquals(listOf(question.key to 4), app.store.answers.map { it.cardKey to it.picked })
        // Without recordings there is nothing to ask, but the page stays.
        app.act { ask(practice(it), it) }
        assertTrue(app.study.tones != null && app.study.tones?.question == null)
    }

    @Test
    fun ignoresAToneThatCannotBeChosen() {
        val app = App(cards = listOf(Card("deck-0", "", "", "", "", "做", "zou6")))
        app.act { ask(practice(it), it) }
        val study = app.study
        // A keyboard has all six.
        app.act { pickTone(4, it) }
        assertEquals(study, app.study)
        assertEquals(0, app.store.answers.size)
        app.act { pickTone(6, it) }
        assertEquals(1, app.store.answers.size)
    }

    @Test
    fun playsTheWholeWordIfWanted() {
        val words = listOf(ToneWord("si1", "師", "master"), ToneWord("si6", "事", "matter"))
        val snippets = List(8) { Snippet(1, Card("voice-$it", "", "", "", "", "做事", "zou6 si6"), 1, Clip("$it", "a.zip", 0, 1, 0, 40, 0), 5, 12, 0, word = Snippet.Stretch(3, 12, 1, 0), words = words) }
        val only = Settings(newPerDay = 5, drill = Drill.Words)
        val app = App(only)
        app.act { ask(practice(it, snippets), it) }
        val question = app.study.tones!!.question!!
        assertEquals("tone-word-si6", question.key)
        assertEquals(listOf("syllable-", question.card.key), app.study.soon.map { it.key.replace(Regex("(?<=syllable-).*"), "") })
        // The question stays, and sounds as chosen right away.
        app.act { withSettings(only.copy(wholeWord = true), it) }
        assertEquals(question, app.study.tones?.question)
        assertEquals(listOf("syllable-", "word-"), app.said.takeLast(2).map { it.card.key.substringBefore('-') + "-" })
        app.pick()
        val said = app.said.size
        app.act { withSettings(only, it) }
        assertEquals(said, app.said.size)
    }

    @Test
    fun goesOnWithoutAnythingToAsk() {
        val app = App(Settings(newPerDay = 5, mixTones = true), DECK.filter { it.cantonese == "OK" })
        repeat(3) { app.answer() }
        assertFalse(app.study.asking)
        assertNull(app.study.tones)
    }

    @Test
    fun asksToneAfterToneOnItsOwnPage() {
        val app = App()
        app.act { ask(practice(it), it) }
        val keys = List(4) { i ->
            val question = app.study.tones!!.question!!
            assertEquals(listOf(question.card), app.study.soon)
            app.pick(right = i % 2 == 0)
            assertEquals(i + 1, app.study.tones!!.total)
            // Already chosen, to have its recording in time.
            val soon = app.study.soon
            app.act { next(it) }
            assertEquals(soon, app.study.soon)
            question.key
        }
        assertEquals(4, keys.toSet().size)
        assertEquals(mapOf(keys[0] to true, keys[1] to false, keys[2] to true, keys[3] to false), app.store.answers.associate { it.cardKey to it.knew })
        assertEquals(app.now.day, app.store.reviews.single { it.cardKey == keys[1] }.dueDay)
        // Too late, the page was left.
        app.act { stopTones() }
        app.act { next(it) }
        assertNull(app.study.tones)
        // None of today's new cards are used up.
        assertEquals(5, app.left)
    }

    @Test
    fun looksBackAtTones() {
        val app = App()
        app.act { ask(practice(it), it) }
        assertFalse(app.study.canLookBack)
        val asked = List(2) { i ->
            app.pick(right = i == 0)
            app.study.tones!!.question!!.also { app.act { next(it) } }
        }
        val open = app.study.tones!!
        fun seen() = app.study.tones!!.run { Triple(question, knew, back) }
        app.act { lookBack(it) }
        assertEquals(Triple(asked[1], false, true), seen())
        app.act { lookBack(it) }
        assertEquals(Triple(asked[0], true, true), seen())
        assertFalse(app.study.canLookBack)
        app.act { lookBack(it) }
        // Nothing can be answered twice, and it stays.
        app.pick()
        app.act { next(it) }
        assertEquals(Triple(asked[0], true, true), seen())
        assertEquals(2, app.store.answers.size)
        assertEquals(1 to 2, app.study.tones!!.run { right to total })
        app.act { lookOn(it) }
        assertEquals(open, app.study.tones)
        // While the result shows, it is that one. Then the next question comes.
        app.pick()
        app.act { lookBack(it) }
        assertEquals(Triple(open.question, true, true), seen())
        app.act { next(it) }
        assertEquals(Triple(open.question, true, true), seen())
        app.act { lookOn(it) }
        assertEquals(null to 3, app.study.tones!!.run { picked to total })
        assertNotEquals(open.question, app.study.tones!!.question)
        app.act { stopTones() }
        app.act { ask(practice(it), it) }
        assertFalse(app.study.canLookBack)
    }

    @Test
    fun leavesOutBadSounds() {
        val snippets = List(6) { Snippet(1, Card("voice-$it", "", "", "", "", "西方國家$it", "sai1 fong1 gwok3 gaa1 $it"), 1, Clip("$it", "a.zip", 0, 1, 0, 40, 0), 5, 12, 0) }
        val app = App(Settings(newPerDay = 5, drill = Drill.Sounds))
        app.act { ask(practice(it, snippets), it) }
        app.act { met(it) }
        val bad = app.study.tones!!.question!!
        app.pick()
        app.act { next(it) }
        app.act { lookBack(it) }
        assertEquals(bad.sound(Settings()), app.said.last().card)
        app.act { leaveOut(bad) }
        app.act { lookOn(it) }
        repeat(30) {
            assertNotEquals(bad.key, app.study.tones!!.question!!.key)
            app.pick(right = false)
            app.act { next(it) }
        }
        // Not next time either, as long as it is reported.
        val problems = mapOf(bad.card.key to bad.flag(null, Source.Person)!!)
        assertEquals(snippets - bad.heard!!, snippets.fine(problems))
        assertEquals(Problem(Source.Person, setOf(Part(Field.Voice, 1))), Problem.parse("${problems.values.single()}"))
        assertNull(bad.flag(problems.values.single(), Source.Person))
        // What was marked on the card before stays.
        val question = ToneQuestion.of(DECK[0])[0]
        val before = Problem(Source.Phone, setOf(Part(Field.English)))
        assertTrue(question.isFlagged(mapOf(DECK[0].key to question.flag(before, Source.Person)!!)))
        assertEquals(before, question.flag(question.flag(before, Source.Person), Source.Person))
    }

    @Test
    fun removesAndPutsBack() {
        val app = App()
        app.act { remove(it) }
        assertEquals("deck-1" to 4, app.card to app.left)
        app.change(Settings(newPerDay = 5, front = Lang.Mandarin))
        assertEquals("deck-1" to 5, app.card to app.left)
        app.act { setRemoved("deck-0", false, it) }
        assertEquals(setOf("deck-0", "deck-1", "deck-2", "deck-3", "deck-4"), app.study.session!!.queue.map { it.key }.toSet())
        assertEquals("deck-1", app.card, "The card on screen stays")
        assertEquals(emptyList(), app.store.answers)
    }

    /** Answers the only card on the day it is due, and gives what it showed before that with the days it then waited. */
    private fun App.visit(knew: Boolean): Pair<Shows?, Int> {
        act { resume(it) }
        val shows = study.faded?.shows
        val wait = study.wait!!
        answer(knew)
        if (knew) {
            assertEquals(wait, study.nextReview)
            millis += wait * 86_400_000L
        }
        return shows to wait
    }

    @Test
    fun fadesUntilOnlyTheSoundIsLeft() {
        val app = App(Settings(newPerDay = 1), DECK.take(1))
        assertEquals(listOf(Shows.Everything to 2, Shows.Most to 4, Shows.Little to 4), List(3) { app.visit(true) })
        app.act { resume(it) }
        assertEquals(Then.Learned, app.study.faded?.then)
        val (shows, wait) = app.visit(true)
        assertEquals(Shows.Sound, shows)
        assertTrue(wait > 4, "Learned, so it waits $wait days")
        // Missed, it shows something again, and comes back at once.
        assertEquals(Shows.Sound, app.visit(false).first)
        assertEquals(Shows.Little, app.study.faded?.shows)
        assertEquals(Shows.Little, app.visit(true).first)
        assertEquals(Shows.Sound, app.visit(true).first)
    }

    @Test
    fun saysWhenACardIsLearned() {
        assertEquals(listOf(1, 3, 7, 11, null), listOf(0, 1, 2, 3, Settings.NEVER).map { Settings(soundAfter = it).learnedOn })
        assertEquals(39, Settings(soundAfter = 10).learnedOn)
    }

    @Test
    fun neverFadesNothing() {
        val app = App(Settings(newPerDay = 1, soundAfter = Settings.NEVER), DECK.take(1))
        assertEquals(listOf(null, null, null), List(3) { app.visit(true).first })
        assertTrue(app.study.nextReview!! > 40, "As FSRS says")
        // Another choice applies to all cards at once, also when they are due.
        app.millis -= 30 * 86_400_000L
        app.act { resume(it) }
        assertNull(app.card)
        app.change(Settings(newPerDay = 1, soundAfter = 3))
        assertEquals(Shows.Sound, app.study.faded?.shows)
    }

    @Test
    fun cardsFromBeforeKeepTheirDay() {
        val old = Review("deck-0", Lang.Cantonese, 90.0, 5.0, lastDay = Fading.SINCE - 1, dueDay = Fading.SINCE + 89, introducedDay = 1)
        val before = Answer(at = 1, day = Fading.SINCE - 1, cardKey = "deck-0", front = Lang.Cantonese, knew = true, revealMillis = 0, totalMillis = 0, plays = 0)
        val app = App(Settings(newPerDay = 0))
        fun load() = app.act { load(app.cards, listOf(old), listOf(before), Stored(app.store.settings), it) }
        app.millis = (Fading.SINCE + 88) * 86_400_000
        load()
        assertEquals(null to 1, app.card to app.study.nextReview)
        app.millis += 86_400_000
        load()
        assertEquals("deck-0" to Shows.Everything, app.card to app.study.faded?.shows)
        assertEquals(4, app.study.wait)
    }

    @Test
    fun hidesOtherPlacesEachTime() {
        val app = App(Settings(newPerDay = 1, soundAfter = 10), DECK.take(1))
        repeat(5) { app.visit(true) }
        val places = List(20) {
            app.visit(false)
            app.visit(true)
            app.act { resume(it) }
            app.study.faded!!.characters
        }
        assertTrue(places.toSet().size > 8)
        assertTrue(app.study.faded!!.run { setOf(characters, readings, tones).size > 1 }, "Each has places of its own")
    }

    @Test
    fun learnMoreGivesTenHoweverManyWereMetToday() {
        val many = List(60) { Card("deck-$it", "card $it", "", "", "", "收聲", "sau1 seng1") }
        val app = App(Settings(newPerDay = 27), many)
        repeat(27) { app.answer() }
        assertEquals(0 to true, app.left to app.study.moreNew)
        app.change(Settings(newPerDay = 5))
        assertEquals(0, app.left)
        app.act { learnMore(it) }
        assertEquals(10, app.left)
        assertEquals(37, Stored(app.store.settings).allowed(Lang.Cantonese, app.now.day))
        // Not tomorrow, when the first are due again.
        app.millis += 86_400_000
        app.act { resume(it) }
        assertEquals(5, app.study.session!!.queue.count { it.key !in app.study.session!!.reviews })
        assertEquals(0, app.study.session!!.done)
    }

    @Test
    fun keepsTheCardOnScreen() {
        val app = App()
        app.answer()
        app.act { reveal(it) }
        val turn = app.study.turn
        app.change(Settings(newPerDay = 8))
        assertEquals("deck-1" to 7, app.card to app.left)
        app.act { withCards(listOf(Card("user-9", "own", "", "", "", "你好", "nei5 hou2")) + DECK, it) }
        assertEquals("deck-1", app.card)
        assertTrue(app.study.revealed && app.study.turn == turn && app.study.session!!.done == 1)
        // What was before it is no longer there to go back to.
        assertFalse(app.study.canUndo)
        app.change(Settings(newPerDay = 8, topic = Topic.Food))
        assertFalse(app.study.revealed)
        assertTrue(app.study.session!!.queue.none { Topic.Work in it.topics })
    }

    @Test
    fun playsTheTopicOnTheRoadWithTheCardsYouHaveMetFirst() {
        val app = App()
        repeat(4) { app.answer() }
        app.act { remove(it) }
        assertEquals(setOf(0, 1, 2, 3).map { "deck-$it" }.toSet(), app.study.road().take(4).map { it.key }.toSet())
        assertEquals((5..17).map { "deck-$it" }, app.study.road().drop(4).map { it.key })
        app.change(Settings(topic = Topic.Food))
        assertTrue(app.study.road().all { Topic.Food in it.topics })
    }

    @Test
    fun beforeAnythingIsLoaded() {
        val now = Now(1, 1, 1)
        val empty = Study.empty()
        for (event in listOf<Study.() -> Outcome>({ reveal(now) }, { grade(true, now) }, { undo(now) }, { remove(now) }, { start(now) }, { learnMore(now) }, { pickTone(1, now) }, { next(now) })) {
            val outcome = empty.event()
            assertNull(outcome.study.session)
            assertNull(outcome.write)
            assertNull(outcome.say)
        }
    }
}
