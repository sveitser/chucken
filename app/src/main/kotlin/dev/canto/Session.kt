package dev.canto

import java.time.LocalDateTime
import kotlin.random.Random

/** Late-night reviews count towards the evening they belong to: the day turns over at 4 am. */
fun studyDay(now: LocalDateTime = LocalDateTime.now()): Long = now.minusHours(4).toLocalDate().toEpochDay()

/**
 * Today's cards. Immutable, so undo is just going back to the previous value.
 * [queue] starts with the card on screen.
 */
data class Session(
    val day: Long,
    val front: Lang,
    val queue: List<Card>,
    val reviews: Map<String, Review>,
    val done: Int = 0,
) {
    val current: Card? get() = queue.firstOrNull()

    /** What grading the current card would store. */
    fun grade(knew: Boolean): Review {
        val key = queue.first().key
        val old = reviews[key]
        val memory = Fsrs.review(old?.memory, day - (old?.lastDay ?: day), knew)
        return Review(
            cardKey = key,
            front = front,
            stability = memory.stability,
            difficulty = memory.difficulty,
            lastDay = day,
            dueDay = if (knew) day + Fsrs.intervalDays(memory) else day,
            introducedDay = old?.introducedDay ?: day,
        )
    }

    fun after(review: Review, knew: Boolean): Session {
        val rest = queue.drop(1)
        return copy(
            reviews = reviews + (review.cardKey to review),
            done = if (knew) done + 1 else done,
            queue = if (knew) rest else {
                val at = minOf(REPEAT_AFTER, rest.size)
                rest.take(at) + queue.first() + rest.drop(at)
            },
        )
    }

    /** Without the current card, which was taken out of the deck. */
    fun removed(): Session = copy(queue = queue.drop(1))

    companion object {
        /** How many cards were new on [day]. */
        fun introduced(reviews: Collection<Review>, day: Long) = reviews.count { it.introducedDay == day }

        /** A missed card comes back after this many others. */
        private const val REPEAT_AFTER = 5

        /** Next to other cards, every fourth new one is slang. */
        private const val SLANG_EVERY = 4

        fun build(
            cards: List<Card>,
            reviews: List<Review>,
            settings: Settings,
            day: Long,
            /** Total new cards for the day, when more than the daily amount was asked for. */
            allowed: Int = 0,
            random: Random = Random.Default,
        ): Session {
            val byKey = reviews.associateBy { it.cardKey }
            val studied = studied(cards, settings.kinds)
            val due = studied.filter { card -> byKey[card.key]?.let { it.dueDay <= day } == true }.shuffled(random)
            val room = (maxOf(settings.newPerDay, allowed) - introduced(reviews, day)).coerceAtLeast(0)
            val fresh = newOrder(studied.filter { it.key !in byKey }).take(room)
            return Session(day, settings.front, due + fresh, byKey)
        }

        fun studied(cards: List<Card>, kinds: Set<Kind>) = cards.filter { it.kind == Kind.Own || it.kind in kinds }

        /** Your own cards first, then the overheard ones, then sentences and words taking turns, with slang in between. */
        fun newOrder(cards: List<Card>): List<Card> {
            val (overheard, others) = cards.partition { it.overheard }
            val of = others.groupBy { it.kind }.withDefault { emptyList() }
            val plain = alternate(of.getValue(Kind.Sentence), of.getValue(Kind.Word), every = 2)
            return of.getValue(Kind.Own) + overheard + alternate(plain, of.getValue(Kind.Slang), SLANG_EVERY)
        }

        /** Puts one of [guests] at every [every]th place, until either list runs out. */
        private fun alternate(hosts: List<Card>, guests: List<Card>, every: Int): List<Card> = buildList {
            val host = hosts.iterator()
            val guest = guests.iterator()
            while (host.hasNext() || guest.hasNext()) {
                val guestTurn = size % every == every - 1
                add(if (guest.hasNext() && (guestTurn || !host.hasNext())) guest.next() else host.next())
            }
        }
    }
}
