package dev.canto

import kotlin.random.Random

/** A sentence with the tone of one character left out. */
data class ToneQuestion(
    val card: Card,
    /** Which of the things that [Romanization.align] finds. */
    val at: Int,
    val character: String,
    /** The Jyutping, with the tone. */
    val reading: String,
    /** Takes tones that many speakers no longer tell apart for one. */
    val four: Boolean = false,
    /** Asks what tone this is, which is only heard. Null if the sentence shows. */
    val heard: Snippet? = null,
) {
    /**
     * Progress belongs to the character and its reading, so that it comes back in other sentences. Telling four tones apart has its own, as it
     * does not show that you know all six.
     */
    val key get() = if (heard != null) "${PREFIX}heard-${heard.clip.id}" else if (four) "${PREFIX}4-$character-$reading" else "$PREFIX$character-$reading"
    val tone get() = reading.last().digitToInt()

    /** What to choose from, each with its tones. */
    val choices get() = if (four) FOUR else SIX

    /** Whether choosing [tone] is right. */
    fun accepts(tone: Int) = choices.any { tone in it && this.tone in it }

    /** The reading with [tone] in place of its own. */
    fun option(tone: Int, yale: Boolean) = Romanization.show(reading.dropLast(1) + tone, yale)

    /** What to play for it. */
    val sound get() = heard?.sound ?: card

    /** What it says for one of the [choices]. The reading would tell which word it is, and you would remember that and not the tone. */
    fun options(tones: List<Int>, yale: Boolean) = tones.joinToString(" / ") { if (heard != null) "$it" else option(it, yale) }

    /** The reading with its tone left open. */
    fun open(yale: Boolean) = Romanization.toneless(reading, yale) + "?"

    /** What a question was about, as far as its [key] tells. */
    data class Asked(val tone: Int, val choices: List<List<Int>>, val heard: Boolean)

    companion object {
        private const val PREFIX = "tone-"
        private val SIX = (1..6).map(::listOf)
        private val FOUR = listOf(listOf(1), listOf(2, 5), listOf(3, 6), listOf(4))
        private val READING = Regex("[a-z]+[1-6]")

        /** Whether a [Review] or an [Answer] with this key is about a tone and not about a card. */
        fun isTone(key: String) = key.startsWith(PREFIX)

        /** For the [key] of a question. Null if it is none, or about a sound that is not in [heard] any more. */
        fun asked(key: String, heard: Map<String, ToneQuestion>): Asked? {
            heard[key]?.let { return Asked(it.tone, it.choices, true) }
            if (!isTone(key) || key.startsWith("${PREFIX}heard-")) return null
            return Asked(key.last().digitToIntOrNull() ?: return null, if (key.startsWith("${PREFIX}4-")) FOUR else SIX, false)
        }

        /** What [card] can ask for. A character that is there twice would give itself away. */
        fun of(card: Card, four: Boolean = false): List<ToneQuestion> {
            val syllables = Romanization.align(card.cantonese, card.jyutping, yale = false).orEmpty()
            return syllables.mapIndexedNotNull { i, (text, reading) ->
                val asks = Romanization.isHan(text[0]) && READING.matches(reading) && syllables.count { it.text == text } == 1
                if (asks) ToneQuestion(card, i, text, reading, four) else null
            }
        }
    }
}

/** How the pitch of a tone goes: the ends of a line in a box 40 wide and 22 high, seen from its top. */
data class Contour(val from: Int, val to: Int) {
    companion object {
        /** Of the tones 1 to 6. */
        val all = listOf(Contour(3, 3), Contour(15, 3), Contour(11, 11), Contour(13, 19), Contour(16, 9), Contour(17, 17))
    }
}

/** One question after another, for as long as you like. Immutable, like [Session]. */
data class TonePractice(
    private val questions: List<ToneQuestion>,
    private val day: Long,
    private val reviews: Map<String, Review>,
    /** The last few questions, which are not asked again yet. */
    private val recent: List<ToneQuestion> = emptyList(),
    /** Null if no card has anything to ask. */
    val question: ToneQuestion? = null,
    /** The tone chosen, null until then. */
    val picked: Int? = null,
    val right: Int = 0,
    val total: Int = 0,
    /** Something else by the voice of the [question], to get to know it first. */
    val hello: ToneQuestion? = null,
    /** An earlier one is on screen again, with its result, for as long as you like. */
    val back: Boolean = false,
) {
    val knew get() = picked != null && question?.accepts(picked) == true

    /** What to store, once a tone is chosen. */
    val review: Review? get() = question?.takeIf { picked != null }?.let { reviews[it.key] }

    /** Grades by itself. Only the first [tone] chosen counts. */
    fun pick(tone: Int): TonePractice {
        if (question == null || picked != null || hello != null) return this
        val knew = question.accepts(tone)
        val review = Session.grade(question.key, Lang.Cantonese, reviews[question.key], day, knew)
        return copy(picked = tone, reviews = reviews + (question.key to review), right = if (knew) right + 1 else right, total = total + 1)
    }

    /** Never asks [question] again. */
    fun without(question: ToneQuestion) = copy(questions = questions.filter { it.key != question.key })

    /** What is due comes first, a missed one after a few others. Then new ones, mostly from cards you have met. */
    fun next(random: Random = Random.Default): TonePractice {
        val recent = (recent + listOfNotNull(question)).takeLast(APART)
        // One voice after another.
        val voice = questions.find { new -> reviews[new.key].let { it == null || it.dueDay <= day } } ?: questions.randomOrNull(random)
        val questions = questions.filter { it.heard?.voice == voice?.heard?.voice }
        val fresh = questions.filter { new -> recent.none { it.key == new.key || it.card.key == new.card.key } }.ifEmpty { questions }
        val due = fresh.filter { new -> reviews[new.key]?.let { it.dueDay <= day } == true }.groupBy { it.key }.values
        val some = due.randomOrNull(random)?.take(SENTENCES)
            ?: fresh.asSequence().filter { it.key !in reviews }.distinctBy { it.key }.take(NEW).toList().ifEmpty { fresh }
        val next = some.randomOrNull(random)
        val hello = questions.filter { it.heard != null && it.card.cantonese != next?.card?.cantonese }.randomOrNull(random).takeIf { question?.heard?.voice != next?.heard?.voice }
        return copy(recent = recent, question = next, picked = null, hello = hello)
    }

    companion object {
        private const val APART = 5
        /** The new ones to choose from. More than one sentence has, for some change. */
        private const val NEW = 30
        /** The sentences to choose from for one that is due, the ones you have met being first. */
        private const val SENTENCES = 5
        /** While studying, a question comes after this many cards, if wanted. */
        const val EVERY = 3

        /** Asks the first question, about [cards] of the chosen topic. */
        fun start(cards: List<Card>, reviews: Collection<Review>, settings: Settings, day: Long, random: Random = Random.Default): TonePractice {
            val order = roadOrder(cards.filter(settings::studies), reviews.mapTo(HashSet()) { it.cardKey }, random)
            val known = reviews.filter { ToneQuestion.isTone(it.cardKey) }.associateBy { it.cardKey }
            return TonePractice(order.flatMap { ToneQuestion.of(it, settings.fourTones) }, day, known).next(random)
        }

        /** Asks what is heard in [snippets]. */
        fun listen(snippets: List<Snippet>, reviews: Collection<Review>, day: Long, random: Random = Random.Default): TonePractice {
            val known = reviews.filter { ToneQuestion.isTone(it.cardKey) }.associateBy { it.cardKey }
            return TonePractice(snippets.shuffled(random).sortedBy { it.voice }.map { it.question }, day, known).next(random)
        }
    }
}
