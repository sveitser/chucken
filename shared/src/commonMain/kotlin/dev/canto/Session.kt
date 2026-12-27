package dev.canto

import kotlin.random.Random

/** Late-night reviews count towards the evening they belong to: the day turns over at 4 am. [now] is in seconds, by the clock on the wall. */
fun studyDay(now: Long): Long = (now - 4 * 3600).floorDiv(86_400L)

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
    fun grade(knew: Boolean): Review = queue.first().key.let { grade(it, front, reviews[it], day, knew) }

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
        /** The state of a card after an answer on [day], given the one before it. */
        fun grade(key: String, front: Lang, old: Review?, day: Long, knew: Boolean): Review {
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

        /** How many cards were new on [day]. */
        fun introduced(reviews: Collection<Review>, day: Long) = reviews.count { it.introducedDay == day && !ToneQuestion.isTone(it.cardKey) }

        /** A missed card comes back after this many others. */
        private const val REPEAT_AFTER = 5

        /** New cards come in the order of [cards]. Only those of the chosen topic count, but the daily amount is one for all topics. */
        fun build(
            cards: List<Card>,
            reviews: List<Review>,
            settings: Settings,
            day: Long,
            /** Total new cards for the day, when more than the daily amount was asked for. */
            allowed: Int = 0,
            random: Random = Random.Default,
            /** The day a review is due. */
            due: (Review) -> Long = Review::dueDay,
        ): Session {
            val byKey = reviews.filterNot { ToneQuestion.isTone(it.cardKey) }.associateBy { it.cardKey }
            val wanted = cards.filter(settings::studies)
            val again = wanted.filter { card -> byKey[card.key]?.let { due(it) <= day } == true }.shuffled(random)
            val room = (maxOf(settings.newPerDay, allowed) - introduced(reviews, day)).coerceAtLeast(0)
            val fresh = wanted.filter { it.key !in byKey }.take(room)
            return Session(day, settings.front, again + fresh, byKey)
        }
    }
}
