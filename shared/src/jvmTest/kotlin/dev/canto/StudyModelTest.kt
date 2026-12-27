package dev.canto

import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.orNull
import io.kotest.property.checkAll
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest

/** Lets the proven model in proofs/Study.lean say what studying must do with random answers. */
class StudyModelTest {
    private val signs = "一二三四五六七八九十"
    private fun card(length: Int, key: String = "deck-1") = Card(key, "", "", "", "", signs.take(length), List(length) { "jat1" }.joinToString(" "))
    private fun List<Boolean>.bits() = joinToString("") { if (it) "1" else "0" }
    private fun answer(i: Int, day: Long, knew: Boolean) = Answer(at = i.toLong(), day = day, cardKey = "deck-1", front = Lang.Cantonese, knew = knew, revealMillis = 0, totalMillis = 0, plays = 0)

    @Test
    fun fadesAsTheModelDoes() = runTest(timeout = 60.minutes) {
        Lean("Study").use { lean ->
            checkAll(PropTestConfig(iterations = cases(1000)), Arb.int(0..Settings.NEVER), Arb.int(1..10), Arb.list(Arb.boolean(), 0..25), Arb.int(0..30), Arb.int()) { after, length, knew, wait, seed ->
                val n = if (after == Settings.NEVER) "-" else "$after"
                val last = Fading.SINCE + 100
                val answers = knew.mapIndexed { i, it -> answer(i, last, it) }
                val fading = Fading(after, answers.shuffled(Random(seed)))
                val faded = fading.of(card(length), seed)
                val review = Review("deck-1", Lang.Cantonese, 5.0, 5.0, lastDay = last, dueDay = last + wait, introducedDay = last)
                val (hides, learned, due) = lean.ask("fade $n $length $last ${last + wait} ${knew.bits()}").split(" ")
                assertEquals(due.toLong(), fading.due(review))
                for (places in listOf(faded?.characters, faded?.readings, faded?.tones)) assertEquals(hides.toInt(), places.orEmpty().size)
                assertEquals(faded?.shows == Shows.Sound, after != Settings.NEVER && hides.toInt() == length)
                // What the buttons promise is what the answer then does.
                val (less, learns) = lean.ask("fade $n $length 0 0 ${knew.bits()}1").split(" ")
                val then = when {
                    learns.toBooleanStrict() -> Then.Learned
                    after != Settings.NEVER && less.toInt() == length -> Then.Sound
                    less.toInt() > hides.toInt() -> Then.Less
                    else -> null
                }
                assertEquals(then, faded?.then)
                assertEquals(lean.ask("fade $n $length 0 0 ${knew.bits()}0").substringBefore(' ').toInt() < hides.toInt(), faded?.helps == true)
                if (learned.toBooleanStrict()) assertEquals(true, knew.last())
            }
        }
    }

    @Test
    fun asksWhatTheModelAsks() = runTest(timeout = 60.minutes) {
        Lean("Study").use { lean ->
            checkAll(PropTestConfig(iterations = cases(500)), Arb.list(Arb.int(0..6).orNull(0.4), 1..20), Arb.int(0..6), Arb.int(0..3), Arb.list(Arb.boolean(), 0..40)) { days, perDay, met, knew ->
                val cards = days.indices.map { card(3, "deck-$it") }
                val reviews = days.mapIndexedNotNull { i, day -> day?.let { Review("deck-$i", Lang.Cantonese, 5.0, 5.0, lastDay = 0, dueDay = it.toLong(), introducedDay = 0) } }
                // These came up today and are gone from the deck.
                val gone = List(met) { Review("gone-$it", Lang.Cantonese, 5.0, 5.0, lastDay = 3, dueDay = 9, introducedDay = 3) }
                var session = Session.build(cards, reviews + gone, Settings(newPerDay = perDay), 3)
                fun Session.queued() = queue.map { it.key.removePrefix("deck-").toInt() }
                val expected = lean.ask("today $perDay $met 3 ${days.joinToString(",") { "${it ?: "-"}" }}").numbers()
                assertEquals(expected.sorted(), session.queued().sorted())
                assertEquals(expected.filter { days[it] == null }, session.queued().takeLast(expected.count { days[it] == null }))
                val first = session.queued()
                for (it in knew) if (session.current != null) session = session.after(session.grade(it), it)
                assertEquals(lean.ask("queue ${first.size} ${knew.bits()}").numbers().map(first::get), session.queued())
                assertEquals(first.size, session.done + session.queue.size)
            }
        }
    }

    private fun String.numbers() = split(",").filter { it.isNotEmpty() }.map { it.toInt() }
}
