package dev.canto

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class SessionTest {
    private fun card(key: String) = Card(key, key, key, key, key, key, "")
    private val cards = (1..40).map { card("e$it") }
    private val settings = Settings(newPerDay = 8)
    private fun build(reviews: List<Review> = emptyList(), settings: Settings = this.settings, day: Long = 100, allowed: Int = 0) =
        Session.build(cards, reviews, settings, day, allowed, Random(1))

    private fun review(key: String, due: Long, introduced: Long = 1) =
        Review(key, Lang.Cantonese, 5.0, 5.0, lastDay = 90, dueDay = due, introducedDay = introduced)

    @Test
    fun newCardsComeInOrder() = assertEquals((1..8).map { "e$it" }, build().queue.map { it.key })

    /** Progress outlives the cards it belongs to. */
    @Test
    fun ignoresReviewsOfCardsThatAreGone() {
        assertEquals((1..8).map { "e$it" }, build(listOf(review("gone", due = 90))).queue.map { it.key })
    }

    @Test
    fun putsDueCardsBeforeNewOnes() {
        val session = build(listOf(review("e9", due = 100), review("e8", due = 98), review("e7", due = 101)))
        assertEquals(setOf("e8", "e9"), session.queue.take(2).map { it.key }.toSet())
        assertEquals(10, session.queue.size)
        assertTrue(session.queue.none { it.key == "e7" })
    }

    @Test
    fun dailyLimitCountsCardsAlreadyMet() {
        val met = (1..8).map { review("e$it", due = 105, introduced = 100) }
        assertEquals(0, build(met).queue.size)
        assertEquals(10, build(met, allowed = 18).queue.size)
        assertEquals(0, build(met, allowed = 5).queue.size)
        assertEquals(8, build(met, day = 101).queue.size)
    }

    @Test
    fun studiesOnlyTheTopic() {
        val cards = cards.mapIndexed { i, card -> if (i % 3 == 0) card.copy(topics = setOf(Topic.Food, Topic.Swearing)) else card.copy(topics = setOf(Topic.Food)) }
        val swearing = settings.withTopic(Topic.Swearing)
        val due = listOf(review("e2", due = 90), review("e4", due = 90))
        val session = Session.build(cards, due, swearing, 100, random = Random(1))
        assertEquals(listOf("e4", "e1", "e7", "e10", "e13", "e16", "e19", "e22", "e25"), session.queue.map { it.key })
        // The daily amount is for all topics together.
        val met = (2..3).map { review("e$it", due = 105, introduced = 100) }
        assertEquals(6, Session.build(cards, met, swearing, 100).queue.size)
        assertEquals(mapOf(Topic.Swearing to 14, Topic.Food to 40), Topic.count(cards))
        assertTrue(Session.build(cards, met, settings.withTopic(Topic.Travel), 100).queue.isEmpty())
    }

    @Test
    fun remembersTheTopic() {
        val stored = Stored().with(settings.withTopic(Topic.EatingOut))
        assertEquals(Topic.EatingOut, Stored.parse(stored.toJson()).settings.topic)
        assertNull(stored.with(settings.withTopic(null)).settings.topic)
        // From a newer version.
        assertNull(Stored(mapOf("topic" to "Gardening")).settings.topic)
    }

    @Test
    fun tickSchedulesAndCrossRepeats() {
        val start = build()
        val known = start.grade(true)
        assertEquals(102, known.dueDay)
        val afterTick = start.after(known, true)
        assertEquals("e2", afterTick.current?.key)
        assertEquals(1, afterTick.done)

        val missed = start.grade(false)
        assertEquals(100, missed.dueDay)
        val afterCross = start.after(missed, false)
        assertEquals("e1", afterCross.queue[5].key)
        assertEquals(8, afterCross.queue.size)
        assertEquals(0, afterCross.done)
        // Closing the app does not lose a missed card.
        assertTrue(build(listOf(missed)).queue.any { it.key == "e1" })
    }

    @Test
    fun missingTheLastCardShowsItAgain() {
        val session = Session(100, Lang.Cantonese, listOf(card("a")), emptyMap())
        val again = session.after(session.grade(false), false)
        assertEquals("a", again.current?.key)
        assertNull(again.after(again.grade(true), true).current)
    }

    @Test
    fun dayTurnsOverAtFour() {
        val midnight = 20_812L * 86_400
        assertEquals(20_811, studyDay(midnight - 3600))
        assertEquals(20_811, studyDay(midnight + 4 * 3600 - 1))
        assertEquals(20_812, studyDay(midnight + 4 * 3600))
    }
}
