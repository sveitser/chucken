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

    companion object {
        /** A missed card comes back after this many others. */
        private const val REPEAT_AFTER = 5

        /** In a mix, every fourth new card is slang. */
        private const val SLANG_EVERY = 4

        fun build(
            cards: List<Card>,
            reviews: List<Review>,
            settings: Settings,
            day: Long,
            extraNew: Int = 0,
            random: Random = Random.Default,
        ): Session {
            val byKey = reviews.associateBy { it.cardKey }
            val due = cards.filter { card -> byKey[card.key]?.let { it.dueDay <= day } == true }.shuffled(random)
            val introduced = reviews.count { it.introducedDay == day }
            val room = (settings.newPerDay + extraNew - introduced).coerceAtLeast(0)
            val fresh = newOrder(cards.filter { it.key !in byKey }, settings.newCards).take(room)
            return Session(day, settings.front, due + fresh, byKey)
        }

        fun newOrder(cards: List<Card>, source: NewCards): List<Card> {
            val (slang, everyday) = cards.partition { it.slang }
            return when (source) {
                NewCards.Everyday -> everyday
                NewCards.Slang -> slang
                NewCards.Mix -> buildList {
                    val s = slang.iterator()
                    val e = everyday.iterator()
                    while (s.hasNext() || e.hasNext()) {
                        val wantSlang = size % SLANG_EVERY == SLANG_EVERY - 1
                        add(if (s.hasNext() && (wantSlang || !e.hasNext())) s.next() else e.next())
                    }
                }
            }
        }
    }
}
