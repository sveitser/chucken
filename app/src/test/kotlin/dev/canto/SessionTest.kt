package dev.canto

import java.time.LocalDateTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
        val evening = studyDay(LocalDateTime.of(2026, 12, 24, 23, 0))
        assertEquals(evening, studyDay(LocalDateTime.of(2026, 12, 25, 3, 59)))
        assertEquals(evening + 1, studyDay(LocalDateTime.of(2026, 12, 25, 4, 0)))
    }
}
