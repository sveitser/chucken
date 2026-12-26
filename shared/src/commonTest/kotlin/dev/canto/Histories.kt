package dev.canto

import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.orNull

// Random histories of three phones, as plain data, so that Kotest can cut a failing one down to what matters.

/** Numbers pick from what is there, whatever it is. */
sealed interface Move {
    data class Grade(val card: Int, val front: Lang, val knew: Boolean, val undone: Boolean) : Move
    /** [card] is null for a new one. */
    data class Save(val card: Int?, val text: Int) : Move
    data class Delete(val card: Int) : Move
    data class Remove(val card: Int, val removed: Boolean) : Move
    data object Export : Move
    data class Merge(val file: Int) : Move
}

data class Turn(val phone: Int, val wait: Long, val move: Move)

/** Progress from before 1.18, some of it from before answers were logged. Cards are numbered 1, 2, 3. */
data class Before(val texts: List<Int>, val grades: List<Move.Grade>, val logged: Int, val removed: Int?)

/** [starts] says which of [befores] a phone begins with, as several can come from one backup. The clocks are off by [skews]. */
data class History(val befores: List<Before>, val starts: List<Int>, val skews: List<Long>, val turns: List<Turn>)

private val pick = Arb.int(0..5)
private val phone = Arb.int(0..2)
private val grade = Arb.bind(pick, Arb.int(0..1).map { Lang.sides[it] }, Arb.boolean(), Arb.int(0..3).map { it == 3 }, Move::Grade)
/** On one phone. */
val moves: Arb<Move> = Arb.choose(
    3 to grade,
    1 to Arb.bind(pick.orNull(0.5), Arb.int(0..2), Move::Save),
    1 to pick.map(Move::Delete),
    1 to Arb.bind(pick, Arb.boolean(), Move::Remove),
)
private val move: Arb<Move> = Arb.choose(
    6 to moves,
    1 to Arb.int(0..0).map { Move.Export },
    2 to Arb.int(0..30).map(Move::Merge),
)
private val before = Arb.bind(Arb.list(Arb.int(0..1), 0..2), Arb.list(grade, 0..7), Arb.int(0..7), pick.orNull(0.5), ::Before)
val histories: Arb<History> = Arb.bind(
    Arb.list(before, 3..3), Arb.list(phone, 3..3), Arb.list(Arb.long(-40L..40L), 3..3), Arb.list(Arb.bind(phone, Arb.long(0L..2L), move, ::Turn), 0..60), ::History,
)

/** What happened, once, for good. The same as in proofs/Sync.lean, before anything is turned into numbers. */
sealed interface Event {
    data class Answered(val answer: Answer) : Event
    data class Undone(val at: Long, val key: String, val front: Lang) : Event
    data class Old(val review: Review, val covers: List<Long>) : Event
    /** No text: deleted. */
    data class Saved(val key: String, val time: Long, val text: String?) : Event
    data class Moved(val key: String, val time: Long, val removed: Boolean) : Event
}

/** [knows] is all that happened here or came with a file, noted apart from [backup], which is the app's. */
class Phone(var backup: Backup, var knows: Set<Event>)

val deckKeys = listOf("deck-a", "deck-b", "tone-好-hou2")

private fun <T> List<T>.pick(number: Int) = if (isEmpty()) null else get(number % size)

fun Before.backup(): Backup {
    val cards = texts.mapIndexed { i, text -> UserCard(i + 1L, "card $text") }
    val reviews = HashMap<Pair<String, Lang>, Review>()
    val answers = ArrayList<Answer>()
    grades.forEachIndexed { i, it ->
        val key = (deckKeys + cards.map { it.key }).pick(it.card)!!
        val slot = key to it.front
        reviews[slot] = Session.grade(key, it.front, reviews[slot], i / 2L, it.knew)
        if (i >= logged) answers += Answer(answers.size + 1L, 10L * i, i / 2L, key, it.front, it.knew, 1, 2, 0)
    }
    return Backup(reviews.values.toList(), cards, answers, removed?.let { mapOf("removed" to setOf(deckKeys.pick(it)!!)) }.orEmpty())
}

/** What a backup from the start of a history says. */
private fun Backup.events(): Set<Event> = Stored(settings).let { stored ->
    answers.map { Event.Answered(it.copy(id = 0)) }.toSet<Event>() + stored.bases!!.map { Event.Old(it.review, it.covers) } +
        cards.map { Event.Saved(it.key, 0, it.english) } + stored.removed.map { Event.Moved(it, 0, true) }
}

/** Plays it with the app's own code. [merged] sees a phone after each merge. */
fun History.play(merged: (Phone) -> Unit = {}): List<Phone> {
    val phones = starts.map { start -> befores[start].backup().upgraded().let { Phone(it, it.events()) } }
    val files = phones.map { it.backup to it.knows }.toMutableList()
    var clock = 100L
    turns.forEachIndexed { i, turn ->
        clock += turn.wait
        val phone = phones[turn.phone]
        phone.make(turn.move, clock + skews[turn.phone], number = i * 3 + turn.phone, files)
        if (turn.move is Move.Merge) merged(phone)
    }
    return phones
}

internal fun Phone.make(move: Move, now: Long, number: Int, files: MutableList<Pair<Backup, Set<Event>>>) {
    val stored = Stored(backup.settings)
    val own = backup.cards
    when (move) {
        is Move.Grade -> {
            val key = (deckKeys + own.map { it.key }).pick(move.card)!!
            val old = backup.reviews.find { it.cardKey == key && it.front == move.front }
            val answer = Answer(backup.answers.size + 1L, now, now / 10, key, move.front, move.knew, 1, 2, number % 4, undone = move.undone)
            val reviews = if (move.undone) backup.reviews else backup.reviews - setOfNotNull(old) + Session.grade(key, move.front, old, now / 10, move.knew)
            backup = backup.copy(reviews = reviews, answers = backup.answers + answer)
            knows += Event.Answered(answer.copy(id = 0, undone = false))
            if (move.undone) knows += Event.Undone(now, key, move.front)
        }
        is Move.Save -> {
            val card = UserCard(move.card?.let(own::pick)?.id ?: (1_000_000_000_000 + number), "card ${move.text}")
            val new = stored.touch(card.key, now)
            backup = backup.copy(cards = own.filter { it.id != card.id } + card, settings = new.values)
            knows += Event.Saved(card.key, new.cardTimes.getValue(card.key), card.english)
        }
        is Move.Delete -> own.pick(move.card)?.let { card ->
            val new = stored.touch(card.key, now)
            backup = backup.copy(cards = own - card, reviews = backup.reviews.filter { it.cardKey != card.key }, settings = new.values)
            knows += Event.Saved(card.key, new.cardTimes.getValue(card.key), null)
        }
        is Move.Remove -> {
            val key = deckKeys.pick(move.card)!!
            val new = stored.setRemoved(key, move.removed, now)
            backup = backup.copy(settings = new.values)
            knows += Event.Moved(key, new.removedTimes.getValue(key), move.removed)
        }
        Move.Export -> files += Backup.parse(backup.toJson()) to knows
        is Move.Merge -> {
            val (file, known) = files.pick(move.file)!!
            backup = backup.merged(file)
            knows += known
        }
    }
}
