package dev.canto

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {
    private val frequency = Frequency.parse(File("src/main/assets/frequency.tsv").readLines().asSequence())
    private val deck = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) } +
        listOf("我", "我都係").map { Card(it, "", "", "", "", it, "") }
    private fun card(text: String) = deck.single { it.cantonese == text }

    private fun review(text: String, last: Long = 100, stability: Double = 30.0, due: Long = last + 30, front: Lang = Lang.Cantonese) =
        Review(card(text).key, front, stability, 5.0, last, due, introducedDay = last)

    private fun stats(reviews: List<Review> = emptyList(), log: List<Answer> = emptyList(), today: Long = 100) =
        Stats.of(deck, reviews, log, frequency, today)

    @Test
    fun startsAtNothing() {
        val stats = stats()
        assertEquals(listOf(0, 0, 0, 0, 0), listOf(stats.words, stats.studied, stats.solid, stats.streak, stats.dueTomorrow))
        assertEquals(0.0, stats.speech, 0.0)
        assertEquals(Stats.DAYS, stats.days.size)
        assertEquals(deck.size, stats.cards)
    }

    @Test
    fun countsWordsInsideSentencesOnce() {
        assertEquals(setOf("我", "都", "係"), frequency.words("我都係"))
        assertEquals(3, stats(listOf(review("我都係"))).words)
        assertEquals(3, stats(listOf(review("我都係"), review("我"))).words)
        assertEquals(3, stats(listOf(review("我都係"), review("我都係", front = Lang.Mandarin))).words)
        assertEquals(1, stats(listOf(review("我都係"), review("我都係", front = Lang.Mandarin))).studied)
    }

    @Test
    fun leavesOutCardsThatAreGone() {
        val gone = Review("deck-w1", Lang.Cantonese, 30.0, 5.0, 100, 101, 100)
        val stats = stats(listOf(gone, review("我都係")))
        assertEquals(listOf(1, 1, 0), listOf(stats.studied, stats.solid, stats.dueTomorrow))
    }

    @Test
    fun forgettingLowersTheEstimate() {
        val all = deck.map { Review(it.key, Lang.Cantonese, 5.0, 5.0, 100, 105, 100) }
        val now = stats(all)
        assertTrue("${now.words}", now.words in 250..600)
        assertTrue("${now.speech}", now.speech in 0.5..0.85)
        val later = stats(all, today = 200)
        assertTrue(later.words < now.words && later.speech < now.speech)
        // Missed today, so not known.
        assertEquals(0, stats(listOf(review("我都係", stability = 0.2, due = 100))).words)
    }

    @Test
    fun streakSurvivesUntilTheDayIsOver() {
        fun answer(day: Long, knew: Boolean = true, millis: Long = 10_000, undone: Boolean = false) =
            Answer(0, 0, day, "deck-p1", Lang.Cantonese, knew, 0, millis, 0, undone)
        val log = listOf(96L, 97L, 98L, 99L).flatMap { listOf(answer(it), answer(it, knew = false)) }
        assertEquals(4, stats(log = log).streak)
        assertEquals(5, stats(log = log + answer(100)).streak)
        assertEquals(0, stats(log = log, today = 101).streak)
        assertEquals(8, stats(log = log).reviews)
        assertEquals(4, stats(log = log).ticks)
        assertEquals(80_000L, stats(log = log).millis)
        // An answer taken back is no answer, and a long look is time away.
        val undone = stats(log = log + answer(100, millis = 500_000, undone = true))
        assertEquals(listOf(8, 4), listOf(undone.reviews, undone.streak))
        assertEquals(140_000L, undone.millis)
    }
}
