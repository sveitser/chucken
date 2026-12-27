package dev.canto

import kotlin.math.abs
import kotlinx.serialization.Serializable

// How progress of two devices becomes one, after the rules proven in proofs/. MergeTest compares this with them.

/** Progress on a card that its logged answers do not explain, as logging came later. [covers] are the times of the answers that are in it. */
@Serializable
internal data class Base(val review: Review, val covers: List<Long>)

/** A card in one direction. */
internal data class Slot(val key: String, val front: Lang)

internal val Review.slot get() = Slot(cardKey, front)
internal val Answer.slot get() = Slot(cardKey, front)

/** By time first. The rest only decides ties, but the same way on every device. */
internal val IN_ORDER = compareBy<Answer>(
    { it.at }, { it.cardKey }, { it.front }, { it.day }, { it.knew }, { it.revealMillis }, { it.totalMillis }, { it.plays },
)
private val LATER_BASE = compareBy<Base>(
    { it.review.lastDay }, { it.review.dueDay }, { it.review.introducedDay }, { it.review.stability }, { it.review.difficulty },
).thenComparator { a, b -> a.covers.zip(b.covers).firstOrNull { it.first != it.second }?.let { it.first.compareTo(it.second) } ?: a.covers.size.compareTo(b.covers.size) }

private val BY_SLOT = compareBy<Base>({ it.review.cardKey }, { it.review.front })

/** Works out the state of a card from its answers. */
private fun replay(base: Base?, answers: List<Answer>): Review? {
    val covered = base?.covers.orEmpty().toSet()
    return answers.filter { !it.undone && it.at !in covered }.sortedWith(IN_ORDER)
        .fold(base?.review) { old, answer -> Session.grade(answer.cardKey, answer.front, old, answer.day, answer.knew) }
}

/** Devices differ in the last digits of a logarithm. */
private infix fun Review?.isLike(other: Review) = this != null && lastDay == other.lastDay && dueDay == other.dueDay && introducedDay == other.introducedDay &&
    abs(stability - other.stability) <= 1e-6 * other.stability && abs(difficulty - other.difficulty) <= 1e-6 * other.difficulty

/** One state of something that can change on several devices: the latest wins. Of two at the same time, the last by [text], also the same on every device. */
private class Version<T>(val time: Long, val value: T, val text: String)

private fun <T> latest(versions: List<Version<T>>): T = versions.maxWith(compareBy({ it.time }, { it.text })).value

/** Up to 1.17 Android counted its cards from 1, as other devices do. Since then their ids are times, which are far higher. */
private const val COUNTED = 1L shl 28

/** An id that says the number and what is on the card, so that a card that is on two devices already stays one. Below any time, to keep the order. */
private fun UserCard.renumbered(): UserCard {
    // FNV-1a.
    val hash = listOf(english, simplified, traditional, pinyin, cantonese, jyutping).joinToString("\u0000").encodeToByteArray()
        .fold(0x811c9dc5u) { hash, byte -> (hash xor (byte.toUInt() and 0xffu)) * 16777619u }
    return copy(id = id * COUNTED + (hash shr 4).toLong())
}

/** Whether [upgraded] has been here, on what is stored on a phone. */
val Stored.isUpgraded get() = bases != null

/** With what merging needs to know, for a backup from before 1.18. Changes nothing else, nor anything the second time. */
fun Backup.upgraded(): Backup {
    val ids = cards.filter { it.id < COUNTED }.associate { it.key to it.renumbered() }
    fun new(key: String) = ids[key]?.key ?: key
    val reviews = reviews.map { it.copy(cardKey = new(it.cardKey)) }
    val answers = answers.map { it.copy(cardKey = new(it.cardKey)) }
    val stored = Stored(settings).renamed(::new)
    val logged = answers.filter { !it.undone }.groupBy { it.slot }
    val bases = stored.bases ?: reviews.mapNotNull { review ->
        val known = logged[review.slot].orEmpty()
        if (replay(null, known) isLike review) null else Base(review, known.map { it.at }.distinct().sorted())
    }
    return Backup(reviews, cards.map { ids[it.key] ?: it }, answers, stored.with(bases).values)
}

/**
 * Everything of both. Merging in another order, or the same again, gives the same: only the settings and reports stay this device's,
 * unless there is nothing here yet.
 */
fun Backup.merged(other: Backup) = with(other, takeSettings = reviews.isEmpty() && answers.isEmpty() && cards.isEmpty())

/** The same, but the settings and reports always stay this device's. */
fun Backup.synced(other: Backup) = with(other, takeSettings = false)

private fun Backup.with(other: Backup, takeSettings: Boolean) = listOf(this, other).together(if (takeSettings) 1 else 0)

/** Any number of them at once, with the settings and reports of the one at [settings]. */
internal fun List<Backup>.together(settings: Int = 0): Backup {
    val both = map { it.upgraded() }
    val stores = both.map { Stored(it.settings) }
    fun ident(it: Answer) = Triple(it.at, it.cardKey, it.front)
    val undone = both.flatMap { it.answers }.filter { it.undone }.mapTo(HashSet(), ::ident)
    val answers = both.flatMap { it.answers }.map { it.copy(id = 0, undone = false) }.distinct().sortedWith(IN_ORDER)
        .mapIndexed { i, it -> it.copy(id = i + 1L, undone = ident(it) in undone) }
    val bases = stores.flatMap { it.bases.orEmpty() }.groupBy { it.review.slot }.mapValues { it.value.maxWith(LATER_BASE) }

    // A card that has a time but is not there was deleted.
    val cardTimes = stores.flatMap { it.cardTimes.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.max() }
    val byKey = both.map { backup -> backup.cards.associateBy { it.key } }
    val cards = (both.flatMap { it.cards }.map { it.key } + cardTimes.keys).distinct().mapNotNull { key ->
        latest(byKey.zip(stores).mapNotNull { (cards, stored) ->
            val card = cards[key]
            val time = stored.cardTimes[key]
            if (card == null && time == null) null else Version(time ?: 0, card, card?.toString().orEmpty())
        })
    }.sortedBy { it.id }

    val removedTimes = stores.flatMap { it.removedTimes.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.max() }
    val removed = (stores.flatMap { it.removed } + removedTimes.keys).distinct().filter { key ->
        latest(stores.mapNotNull { stored ->
            val isRemoved = key in stored.removed
            val time = stored.removedTimes[key]
            if (!isRemoved && time == null) null else Version(time ?: 0, isRemoved, "$isRemoved")
        })
    }

    val own = cards.mapTo(HashSet()) { it.key }
    val logged = answers.groupBy { it.slot }
    val reviews = (logged.keys + bases.keys).filter { !UserCard.isKey(it.key) || it.key in own }.mapNotNull { replay(bases[it], logged[it].orEmpty()) }
    val stored = stores[settings]
    return Backup(
        reviews.sortedWith(compareBy({ it.cardKey }, { it.front })), cards, answers,
        stored.with(bases.values.sortedWith(BY_SLOT)).with(removed.toSet(), removedTimes, cardTimes).values,
    )
}

/** All but answers that merging needs, without the settings and what follows from the rest. In one order, to compare it. Only of the cards that are [chosen]. */
internal fun Backup.rest(chosen: (String) -> Boolean = { true }): Backup = Stored(settings).let { stored ->
    fun Map<String, Long>.chosen() = filterKeys(chosen)
    val kept = Stored().with(stored.bases.orEmpty().filter { chosen(it.review.cardKey) }.sortedWith(BY_SLOT))
        .with(stored.removed.filterTo(HashSet(), chosen), stored.removedTimes.chosen(), stored.cardTimes.chosen())
    Backup(emptyList(), cards.filter { chosen(it.key) }.sortedBy { it.id }, emptyList(), kept.values)
}

/** What to store so that one backup becomes another. The settings are not in it, only whether [rest] differs. */
class Changes(
    val reviews: List<Review>, val noReviews: List<Review>, val cards: List<UserCard>, val noCards: List<UserCard>, val answers: List<Answer>,
    /** With the ids that they have. */
    val undone: List<Answer>,
    private val rest: Boolean,
) {
    val isEmpty get() = !rest && listOf(reviews, noReviews, cards, noCards, answers, undone).all { it.isEmpty() }
}

/** To [new], in which nothing is missing but reviews and cards. */
fun Backup.changesTo(new: Backup): Changes {
    fun ident(it: Answer) = it.copy(id = 0, undone = false)
    val answers = answers.mapTo(HashSet(), ::ident)
    val undone = new.answers.filter { it.undone }.mapTo(HashSet(), ::ident)
    val slots = new.reviews.mapTo(HashSet()) { it.slot }
    val cards = new.cards.mapTo(HashSet()) { it.id }
    val old = reviews.associateBy { it.slot }
    return Changes(
        // The same worked out on another device may differ in the last digit.
        new.reviews.filter { !(old[it.slot] isLike it) }, reviews.filter { it.slot !in slots },
        new.cards - this.cards.toSet(), this.cards.filter { it.id !in cards },
        new.answers.filter { ident(it) !in answers }.map { it.copy(id = 0) }, this.answers.filter { !it.undone && ident(it) in undone },
        rest() != new.rest(),
    )
}
