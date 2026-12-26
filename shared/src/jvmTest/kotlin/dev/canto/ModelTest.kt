package dev.canto

import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue

/**
 * Plays random histories and lets the proven model in proofs/Sync.lean say what must come out. New ones each time, or as many as HISTORIES
 * says in the environment. Lean comes with `nix develop`; without it this is skipped.
 */
class ModelTest {
    private val lean = System.getenv("PATH").split(File.pathSeparator).map { File(it, "lean") }.find { it.canExecute() }?.let {
        ProcessBuilder(it.path, "--run", "../proofs/Sync.lean").redirectError(ProcessBuilder.Redirect.INHERIT).start()
    }
    private val input = lean?.outputWriter()
    private val output = lean?.inputReader()

    @AfterTest
    fun stop() {
        input?.close()
        if (lean?.waitFor(5, TimeUnit.SECONDS) == false) lean.destroy()
    }

    private fun ask(log: String): List<String> {
        input!!.run { write(log + "\n"); flush() }
        return line().split(";")
    }

    private fun line() = output!!.readLine() ?: error("Lean ended")

    /** What the model makes of the events that [phone] knows is what the app has. */
    private fun check(phone: Phone) {
        val events = phone.knows
        val backup = phone.backup
        val stored = Stored(backup.settings)
        val slots = (events.filterIsInstance<Event.Answered>().map { it.answer.cardKey to it.answer.front } + events.filterIsInstance<Event.Old>().map { it.review.cardKey to it.review.front }).distinct()
        val cards = events.filterIsInstance<Event.Saved>().map { it.key }.distinct()
        val removable = events.filterIsInstance<Event.Moved>().map { it.key }.distinct()
        // The model knows numbers only. These keep the order that the app decides ties by.
        val reviews = events.filterIsInstance<Event.Old>().map { it.review }.distinct()
            .sortedWith(compareBy({ it.lastDay }, { it.dueDay }, { it.introducedDay }, { it.stability }, { it.difficulty }))
        val texts = events.filterIsInstance<Event.Saved>().mapNotNull { it.text }.distinct().sorted()
        val answer = ask(
            (listOf("${slots.size}", "${cards.size + removable.size}") + events.map {
                when (it) {
                    is Event.Answered -> it.answer.run { "answer $at ${slots.indexOf(cardKey to front)} $day ${if (knew) 1 else 0} $plays" }
                    is Event.Undone -> "undo ${it.at} ${slots.indexOf(it.key to it.front)}"
                    is Event.Old -> (listOf("base", slots.indexOf(it.review.cardKey to it.review.front), it.review.lastDay, reviews.indexOf(it.review)) + it.covers).joinToString(" ")
                    is Event.Saved -> "version ${cards.indexOf(it.key)} ${it.time}" + it.text?.let { text -> " ${texts.indexOf(text)}" }.orEmpty()
                    // Removing one of the deck works like changing a card.
                    is Event.Moved -> "version ${cards.size + removable.indexOf(it.key)} ${it.time} ${if (it.removed) 1 else 0}"
                }
            }).joinToString(";"),
        )
        val own = cards.zip(answer.drop(slots.size)).filter { it.second != "-" }.associate { (key, text) -> key to texts[text.toInt()] }
        assertEquals(own, backup.cards.associate { it.key to it.english })
        assertEquals(removable.zip(answer.drop(slots.size + cards.size)).filter { it.second == "1" }.map { it.first }.toSet(), stored.removed)
        val expected = slots.zip(answer).filter { (slot) -> !UserCard.isKey(slot.first) || slot.first in own }.mapNotNull { (slot, state) ->
            val parts = state.split(" ")
            parts.drop(1).map { it.split(",") }.fold(parts[0].toIntOrNull()?.let(reviews::get)) { old, (_, day, knew) ->
                Session.grade(slot.first, slot.second, old, day.toLong(), knew.toBooleanStrict())
            }
        }
        assertEquals(expected.toSet(), backup.reviews.toSet())
        // Nothing is lost on the way, nor there twice.
        assertEquals(events.filterIsInstance<Event.Answered>().map { it.answer }.sortedBy { "$it" }, backup.answers.map { it.copy(id = 0, undone = false) }.sortedBy { "$it" })
        assertEquals(events.filterIsInstance<Event.Undone>().toSet(), backup.answers.filter { it.undone }.map { Event.Undone(it.at, it.cardKey, it.front) }.toSet())
    }

    @Test
    fun theAppDoesWhatTheModelDoes() = runTest(timeout = 60.minutes) {
        assumeTrue("No Lean here", lean != null)
        while (line() != "ready") Unit
        checkAll(PropTestConfig(iterations = System.getenv("HISTORIES")?.toInt() ?: 200), histories) { it.play(::check) }
    }
}
