package dev.canto

import io.kotest.property.checkAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** What must hold whatever the rules are. That the code follows the proven ones is up to ModelTest. */
class MergeTest {
    private val nothing = Backup(emptyList(), emptyList(), emptyList(), emptyMap())

    /** All but the settings, which stay each phone's own. */
    private fun Backup.shared() = listOf(reviews, cards, answers, Stored(settings).run { listOf(bases, removed, removedTimes, cardTimes) })

    @Test
    fun orderAndRepeatingDoNotMatter() = runTest {
        checkAll(200, histories) { history ->
            val (a, b, c) = history.play().map { it.backup }
            val both = a.merged(b)
            assertEquals(both.shared(), b.merged(a).shared())
            assertEquals(both.merged(c).shared(), a.merged(b.merged(c)).shared())
            assertEquals(both.shared(), both.merged(b).shared())
            assertEquals(both.shared(), both.merged(a).shared())
            assertEquals(a.merged(nothing).shared(), a.merged(a).shared())
        }
    }

    private fun answer(at: Long, day: Long, knew: Boolean = true, key: String = "deck-a") = Answer(at, at, day, key, Lang.Cantonese, knew, 1, 2, 0)

    private fun studied(vararg answers: Answer) =
        Backup(listOfNotNull(answers.fold(null as Review?) { old, it -> Session.grade(it.cardKey, it.front, old, it.day, it.knew) }), emptyList(), answers.toList(), emptyMap())

    @Test
    fun bothPhonesCount() {
        val merged = studied(answer(1, 0), answer(3, 5)).merged(studied(answer(1, 0), answer(2, 2, knew = false)))
        assertEquals(studied(answer(1, 0), answer(2, 2, knew = false), answer(3, 5)).reviews, merged.reviews)
        assertEquals(listOf(1L, 2L, 3L), merged.answers.map { it.at })
    }

    @Test
    fun upgradingChangesNothingThatShows() = runTest {
        checkAll(300, histories) { history ->
            val old = history.befores[0].backup()
            val new = old.upgraded()
            assertEquals(new, new.upgraded())
            assertEquals(new.reviews.toSet(), new.merged(new).reviews.toSet())
            assertEquals(old.reviews.map { it.copy(cardKey = "") }, new.reviews.map { it.copy(cardKey = "") })
            assertEquals(old.cards.map { it.copy(id = 0) }, new.cards.map { it.copy(id = 0) })
            assertEquals(new.cards, new.cards.sortedBy { it.id })
        }
    }

    @Test
    fun onlyProgressFromBeforeAnswersNeedsKeeping() {
        assertEquals(emptyList(), Stored(studied(answer(1, 0), answer(3, 5)).upgraded().settings).bases)
        val old = studied(answer(1, 0), answer(3, 5)).let { it.copy(answers = it.answers.drop(1)) }.upgraded()
        assertEquals(listOf(Base(old.reviews.single(), listOf(3))), Stored(old.settings).bases)
    }

    @Test
    fun numberedCardsStayApart() {
        fun phone(text: String) = Backup(listOf(Review("user-1", Lang.Cantonese, 2.0, 5.0, 1, 3, 1)), listOf(UserCard(1, text)), emptyList(), mapOf("problems" to "user-1 Phone"))
        val merged = phone("Octopus").merged(phone("Umbrella"))
        assertEquals(setOf("Octopus", "Umbrella"), merged.cards.map { it.english }.toSet())
        assertEquals(merged.cards.map { it.key }.toSet(), merged.reviews.map { it.cardKey }.toSet())
        assertEquals(1, phone("Octopus").merged(phone("Octopus")).cards.size)
        assertEquals(merged.cards.single { it.english == "Octopus" }.key, Stored(merged.settings).problems.keys.single())
        assertTrue(merged.cards.all { it.id < 1_700_000_000_000 })
        assertNotEquals(1, merged.cards[0].id)
    }

    @Test
    fun settingsStayUnlessThereIsNothing() {
        val other = studied(answer(1, 0)).copy(settings = Stored().with(Settings(yale = true)).values)
        assertTrue(Stored(nothing.merged(other).settings).settings.yale)
        assertFalse(Stored(studied(answer(2, 0)).merged(other).settings).settings.yale)
    }
}
