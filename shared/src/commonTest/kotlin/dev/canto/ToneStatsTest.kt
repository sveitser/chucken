package dev.canto

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ToneStatsTest {
    private val snippet = Snippet(1, Card("voice-a", "", "", "", "", "啲錢", "di1 cin2"), 1, Clip("a", "a.zip", 0, 1, 0, 40, 0), 5, 12, 0)
    private val word = Snippet(
        1, Card("voice-b", "", "", "", "", "你買", "nei5 maai5"), 1, Clip("b", "a.zip", 0, 1, 0, 40, 0), 5, 12, 0, clear = false, word = Snippet.Stretch(4, 12, 1, 0),
        words = listOf(ToneWord("maai4", "埋", "to gather"), ToneWord("maai5", "買", "to buy"), ToneWord("maai6", "賣", "to sell")),
    )
    private var at = 0L

    /** [picked] is null as in answers from before it was stored. */
    private fun answer(key: String, day: Long, knew: Boolean, picked: Int? = null, undone: Boolean = false) =
        Answer(0, ++at, day, key, Lang.Cantonese, knew, -(picked ?: 0).toLong(), 900, 0, undone)

    private fun stats(answers: List<Answer>, today: Long = 100) = ToneStats.of(answers, listOf(snippet, word), today)

    @Test
    fun startsAtNothing() {
        val card = List(9) { answer("deck-y1", 100, true) }
        assertEquals(ToneStats(), stats(card))
        assertNull(stats(card).sounds.all.now)
        // Too few to say something.
        assertNull(stats(List(4) { answer("tone-我-ngo5", 100, true) }).sentences.all.now)
    }

    @Test
    fun tellsTonesAndWaysToPractiseApart() {
        val stats = stats(
            List(6) { answer("tone-heard-a", 100, it < 3) } + List(5) { answer("tone-我-ngo5", 100, it < 4) } + List(5) { answer("tone-4-食-sik6", 100, false) } +
                answer("tone-heard-gone", 100, true) + answer("tone-我-ngo5", 100, false, undone = true),
        )
        assertEquals(listOf(null, 50, null, null, null, null), stats.sounds.tones.map { it.now })
        assertEquals(listOf(null, null, null, null, 80, 0), stats.sentences.tones.map { it.now })
        assertEquals(listOf(50 to 6, 40 to 10), listOf(stats.sounds, stats.sentences).map { it.all.now to it.all.count })
        // One of three, and half of the time each one of four and of two, as nobody says ngo1 and ngo3, or any of sik2 to sik5.
        assertEquals(listOf(33, 38), listOf(stats.sounds.guess, stats.sentences.guess))
    }

    @Test
    fun showsProgress() {
        // Wrong for ten days, then right.
        val log = (81L..100).flatMap { day -> List(10) { answer("tone-食-sik6", day, day > 90) } }
        val hearing = stats(log).sentences
        assertEquals(100, hearing.all.now)
        assertEquals(100, hearing.all.points.last().first)
        assertEquals(hearing.all.points.map { it.second }.sorted(), hearing.all.points.map { it.second })
        assertEquals(0, hearing.all.points.first().second)
        // A tone counts fewer answers, so it is there sooner.
        assertEquals(listOf(20, 67), listOf(hearing.all, hearing.tones[5]).map { trend -> trend.points.last { it.first <= 92 }.second })
        val years = List(3_000) { answer("tone-食-sik6", it.toLong(), true) }
        assertEquals(true, stats(years, today = 3_000).sentences.all.points.size <= 14)
    }

    @Test
    fun countsWordsByTheirTone() {
        // None of a word that is gone, and of sounds none from when 3 was there.
        val log = listOf(5, 5, 4, 6, 6).map { answer("tone-word-maai5", 100, it == 5, it) } + answer("tone-word-gone5", 100, true, 5) + listOf(2, 2, 4, 3).map { answer("tone-heard-a", 100, it == 2, it) }
        val stats = stats(log)
        assertEquals(40 to 33, stats.words.all.now to stats.words.guess)
        assertEquals(listOf(Picked(listOf(5), 40, true), Picked(listOf(6), 40, false), Picked(listOf(4), 20, false)), stats.words.picked[4])
        assertEquals(listOf(Picked(listOf(2), 67, true), Picked(listOf(4), 33, false)), stats.sounds.picked[1])
        assertEquals(Hearing(), stats.sentences)
    }

    @Test
    fun saysWhatItIsTakenFor() {
        val six = "tone-食-sik6"
        // Before it was stored, and with other buttons, do not count.
        val log = List(9) { answer(six, 99, false) } + List(9) { answer("tone-4-食-sik6", 99, false, 4) } +
            listOf(6, 3, 6, 3, 6, 1, 6, 3, 6, 6).map { answer(six, 100, it == 6, it) }
        assertEquals(listOf(Picked(listOf(6), 60, true), Picked(listOf(3), 30, false), Picked(listOf(1), 10, false)), stats(log).sentences.picked[5])
        val four = log + answer("tone-4-食-sik6", 100, true, 3)
        assertEquals(listOf(Picked(listOf(3, 6), 10, true), Picked(listOf(4), 90, false)), stats(four).sentences.picked[5])
        assertEquals(emptyList(), stats(log).sentences.picked[0])
    }
}
