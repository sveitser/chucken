package dev.canto

import kotlin.random.Random

/** How much of the front there is to read. */
enum class Shows { Everything, Most, Little, Sound }

/** What a right answer leads to: less to read, or only the sound, or having learned the card. */
enum class Then { Less, Sound, Learned }

/** What of a card's Cantonese does not show, as places in [Romanization.align]. Text that cannot be divided is one place. */
data class Faded(
    val shows: Shows,
    /** The part of the way to the sound that is left, from 1 to 0. */
    val left: Float,
    val characters: Set<Int>,
    val readings: Set<Int>,
    /** Neither the colour nor the number or mark. */
    val tones: Set<Int>,
    /** Null if it changes nothing. */
    val then: Then?,
    /** Whether more shows after a wrong answer. */
    val helps: Boolean,
)

/**
 * Cards with Cantonese in front show less with every right answer, until only the sound is left. Follows proofs/Study.lean, which explains
 * the rules and proves what can be counted on. Change them there first.
 * How far a card is follows from its [answers], so nothing about it is stored, and devices that know the same answers agree.
 */
data class Fading(
    /** [Settings.soundAfter]. */
    private val after: Int,
    /** By card, only those that count. */
    private val answers: Map<String, List<Answer>> = emptyMap(),
) {
    constructor(after: Int, answers: List<Answer>) : this(after, answers.filter(::counts).groupBy { it.cardKey })

    operator fun plus(answer: Answer) = if (!counts(answer)) this else copy(answers = answers + (answer.cardKey to answers[answer.cardKey].orEmpty() + answer))

    /** Without the answer to this card at [at], which was taken back. */
    fun without(key: String, at: Long) = copy(answers = answers + (key to answers[key].orEmpty().filter { it.at != at }))

    private fun level(key: String) = answers[key].orEmpty().sortedWith(IN_ORDER).fold(0) { level, answer -> step(after, level, answer.knew) }

    /** The day it is due, which is earlier than FSRS says while a card fades. */
    fun due(review: Review): Long {
        if (after == Settings.NEVER || review.front != Lang.Cantonese) return review.dueDay
        return if (level(review.cardKey) in 1..after) minOf(review.dueDay, review.lastDay + LONGEST_WAIT) else review.dueDay
    }

    /** Null with "never". What is hidden is random, but the same for the same [seed]. */
    fun of(card: Card, seed: Int): Faded? {
        if (after == Settings.NEVER) return null
        val syllables = Romanization.align(card.cantonese, card.jyutping, yale = false)
        val all = syllables?.indices?.toList() ?: listOf(0)
        // Letters are read as written.
        val read = if (syllables == null) all else all.filter { syllables[it].reading.isNotEmpty() }
        val level = level(card.key)
        val random = Random(seed)
        fun hide(places: List<Int>) = places.shuffled(random).take(hidden(after, level, places.size)).toSet()
        fun count(level: Int) = hidden(after, level, all.size) + hidden(after, level, read.size)
        val next = step(after, level, true)
        return Faded(
            shows = when {
                level >= after -> Shows.Sound
                count(level) == 0 -> Shows.Everything
                level * 2 <= after -> Shows.Most
                else -> Shows.Little
            },
            left = if (level >= after) 0f else 1 - level.toFloat() / after,
            characters = hide(all), readings = hide(read), tones = hide(read),
            then = when {
                next > after -> Then.Learned
                next == after -> Then.Sound
                count(next) > count(level) -> Then.Less
                else -> null
            },
            helps = count(step(after, level, false)) < count(level),
        )
    }

    companion object {
        /** Cards fade since this day. What was answered before does not count, so cards studied already start with everything as well. */
        const val SINCE = 20_814L

        /** The most days between answers while a card fades. */
        const val LONGEST_WAIT = 4

        private fun counts(answer: Answer) = !answer.undone && answer.day >= SINCE && answer.front == Lang.Cantonese && !ToneQuestion.isTone(answer.cardKey)

        /** The day a new card is learned on, the first being 1, if you always know it. Null if it does not fade. */
        fun learnedOn(after: Int): Int? {
            if (after == Settings.NEVER) return null
            var review: Review? = null
            var fading = Fading(after)
            var day = SINCE
            repeat(after) {
                val next = Session.grade("", Lang.Cantonese, review, day, true)
                review = next
                fading += Answer(at = it.toLong(), day = day, cardKey = "", front = Lang.Cantonese, knew = true, revealMillis = 0, totalMillis = 0, plays = 0)
                day = fading.due(next)
            }
            return (day - SINCE).toInt() + 1
        }

        /** From 0 to [after] a level says how much is hidden, and one more that the card is learned. A wrong answer is one down from what was on screen. */
        fun step(after: Int, level: Int, knew: Boolean) = if (knew) minOf(after + 1, level + 1) else maxOf(0, minOf(level, after) - 1)

        /** How many of so many characters, readings or tones are hidden. In between always at least one, and never all. */
        fun hidden(after: Int, level: Int, length: Int) = when {
            level >= after -> length
            level == 0 -> 0
            else -> minOf(maxOf(0, length - 1), maxOf(1, (2 * level * length + after) / (2 * after)))
        }
    }
}
