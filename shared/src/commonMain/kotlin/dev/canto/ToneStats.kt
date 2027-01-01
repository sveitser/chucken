package dev.canto

import kotlin.math.roundToInt

/** How many percent of the last answers were right, over time. */
data class Trend(
    /** Day and percent, today last. Empty as long as there are too few answers to tell. */
    val points: List<Pair<Long, Int>> = emptyList(),
    /** How many answers the last point is about. */
    val count: Int = 0,
) {
    /** Null if there are too few answers to tell. */
    val now: Int? get() = points.lastOrNull()?.second
}

/** How often one of [tones], which are one button, was chosen. */
data class Picked(val tones: List<Int>, val percent: Int, val right: Boolean)

/** How well tones are told apart in one [Drill]. */
data class Hearing(
    val all: Trend = Trend(),
    /** Of the tones 1 to 6. */
    val tones: List<Trend> = List(6) { Trend() },
    /** Percent that would be right by chance. */
    val guess: Int = 0,
    /** For each of the tones 1 to 6 what was chosen: the right one, then the others, most often first. Empty until there is something. */
    val picked: List<List<Picked>> = List(6) { emptyList() },
)

data class ToneStats(val sounds: Hearing = Hearing(), val words: Hearing = Hearing(), val sentences: Hearing = Hearing()) {
    fun of(drill: Drill) = when (drill) {
        Drill.Sounds -> sounds
        Drill.Words -> words
        Drill.Sentences -> sentences
    }

    companion object {
        /** The answers that count, for all tones together and for one. Fewer show progress sooner, more are steadier. */
        private const val LAST = 100
        private const val LAST_OF_TONE = 30
        /** With fewer, a percentage says nothing. */
        private const val ENOUGH = 5
        /** The most points on a graph. */
        private const val POINTS = 14

        fun of(answers: List<Answer>, snippets: List<Snippet>, today: Long): ToneStats {
            val heard = snippets.flatMap { it.questions }.associateBy { it.key }
            val asked = answers.filter { !it.undone && it.day <= today }.sortedBy { it.at }.mapNotNull { a -> ToneQuestion.asked(a.cardKey, heard)?.let { it to a } }
            val (sounds, words, sentences) = Drill.entries.map { drill -> hearing(asked.filter { it.first.drill == drill }, today) }
            return ToneStats(sounds, words, sentences)
        }

        private fun hearing(asked: List<Pair<ToneQuestion.Asked, Answer>>, today: Long): Hearing {
            if (asked.isEmpty()) return Hearing()
            val first = asked.minOf { it.second.day }
            val byTone = (1..6).map { tone -> asked.filter { it.first.tone == tone } }
            return Hearing(
                trend(asked, LAST, first, today),
                byTone.map { trend(it, LAST_OF_TONE, first, today) },
                asked.takeLast(LAST).map { 100.0 / it.first.choices.size }.average().roundToInt(),
                byTone.map(::picked),
            )
        }

        private fun trend(asked: List<Pair<ToneQuestion.Asked, Answer>>, last: Int, first: Long, today: Long): Trend {
            val step = ((today - first + POINTS - 1) / POINTS).coerceAtLeast(1)
            // Counted back from today, so that the steps are even.
            val points = (first..today).filter { (today - it) % step == 0L }.mapNotNull { day ->
                val until = asked.filter { it.second.day <= day }
                if (until.size < ENOUGH) null else day to until.takeLast(last).let { some -> percent(some.count { it.second.knew }, some.size) }
            }
            return Trend(points, minOf(asked.size, last))
        }

        /** Only of answers with as many buttons as the last one had. Words have them as they come, so there it is of all. */
        private fun picked(asked: List<Pair<ToneQuestion.Asked, Answer>>): List<Picked> {
            // Up to 1.24 single sounds had a button for the level tones.
            val known = asked.filter { (question, answer) -> question.choices.any { answer.picked in it } }
            val (tone, offered, drill) = known.lastOrNull()?.first ?: return emptyList()
            val choices = if (drill == Drill.Words) ToneQuestion.SIX else offered
            val some = known.filter { drill == Drill.Words || it.first.choices == offered }.takeLast(LAST)
            return choices.map { tones -> Picked(tones, percent(some.count { it.second.picked in tones }, some.size), tone in tones) }
                .filter { it.right || it.percent > 0 }.sortedWith(compareBy({ !it.right }, { -it.percent }))
        }

        private fun percent(part: Int, all: Int) = (100.0 * part / all).roundToInt()
    }
}
