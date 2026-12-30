package dev.canto

/** How often everyday Hong Kong speech uses each word: counts from HKCanCor's recorded conversations. */
class Frequency(private val counts: Map<String, Int>, private val total: Int) {
    private val longest = counts.keys.maxOfOrNull { it.length } ?: 0

    fun share(word: String) = (counts[word] ?: 0).toDouble() / total

    /** The words in [text], taking the longest that fits each time. */
    fun words(text: String): Set<String> = buildSet {
        val plain = text.map { SAME[it] ?: it }.joinToString("")
        var i = 0
        while (i < plain.length) {
            val word = (minOf(longest, plain.length - i) downTo 1).map { plain.substring(i, i + it) }.find { it in counts }
            if (word != null) add(word)
            i += word?.length ?: 1
        }
    }

    companion object {
        /** Spellings of one word, folded the way the asset is. */
        private val SAME = mapOf('噉' to '咁', '啊' to '呀', '吖' to '呀', '架' to '㗎', '喀' to '㗎', '畀' to '俾')

        const val ASSET = "frequency.tsv"

        fun parse(lines: Sequence<String>): Frequency {
            val rows = lines.map { it.split('\t') }.map { it[0] to it[1].toInt() }.toList()
            return Frequency(rows.drop(1).toMap(), rows.first().second)
        }
    }
}

data class DayStats(val day: Long, val reviews: Int, val millis: Long)

data class Stats(
    /** Expected number of different words recognised today, from the cards studied. */
    val words: Int,
    /** The part of everyday speech those words make up. */
    val speech: Double,
    val studied: Int,
    /** Cards in the deck, your own included. */
    val cards: Int,
    /** Cards that should still be there in three weeks. */
    val solid: Int,
    val dueTomorrow: Int,
    val streak: Int,
    val millis: Long,
    val reviews: Int,
    val ticks: Int,
    /** The last two weeks, oldest first, today last. */
    val days: List<DayStats>,
    /** Day and [words] since the first answer, today last. Long times are thinned out. */
    val growth: List<Pair<Long, Int>> = emptyList(),
    val tones: ToneStats = ToneStats(),
) {
    companion object {
        private const val SOLID_DAYS = 21.0
        const val DAYS = 14

        /** The most points on the graph of [growth]. */
        private const val POINTS = 60

        /** Longer than this on one card is time away from it. */
        const val LONGEST_LOOK = 60_000L

        fun of(
            cards: List<Card>, reviews: List<Review>, answers: List<Answer>, frequency: Frequency, today: Long, soundAfter: Int = Settings.NEVER, snippets: List<Snippet> = emptyList(),
        ): Stats {
            val fading = Fading(soundAfter, answers)
            // Reviews of cards that have left the deck are kept, but only count as time and answers.
            val keys = cards.mapTo(HashSet()) { it.key }
            val current = reviews.filter { it.cardKey in keys }
            // A card learned in both directions counts once, at its better one.
            val recall = current.groupBy { it.cardKey }.mapValues { (_, both) -> both.maxOf { recall(it, today) } }
            // A word on its own card counts even if the corpus never uses it.
            val words = cards.filter { it.key in recall }.associate { it.key to frequency.words(it.cantonese).ifEmpty { setOf(it.cantonese) } }
            val known = known(recall, words)
            val kept = answers.filter { !it.undone }
            // Time on an answer taken back was still spent.
            val millis = answers.groupBy { it.day }.mapValues { (_, all) -> all.sumOf { minOf(it.totalMillis, LONGEST_LOOK) } }
            val counts = kept.groupingBy { it.day }.eachCount()
            val active = counts.keys + reviews.flatMap { listOf(it.introducedDay, it.lastDay) }
            // Not having studied yet today does not break a streak.
            val last = if (today in active) today else today - 1
            val count = known.values.sum().toInt()
            return Stats(
                words = count,
                speech = known.entries.sumOf { (word, chance) -> frequency.share(word) * chance },
                studied = recall.size,
                cards = cards.size,
                solid = current.filter { it.dueDay > it.lastDay && it.stability >= SOLID_DAYS }.distinctBy { it.cardKey }.size,
                dueTomorrow = current.count { fading.due(it) <= today + 1 },
                streak = generateSequence(last) { it - 1 }.takeWhile { it in active }.count(),
                millis = millis.values.sum(),
                reviews = kept.size,
                ticks = kept.count { it.knew },
                days = (today - DAYS + 1..today).map { DayStats(it, counts[it] ?: 0, millis[it] ?: 0) },
                growth = growth(kept.filter { it.cardKey in words }, words, today) + (today to count),
                tones = ToneStats.of(answers, snippets, today),
            )
        }

        /** Every word with the chance that it is known, which is that of the best card it is on. */
        private fun known(recall: Map<String, Double>, words: Map<String, Set<String>>): Map<String, Double> {
            val known = HashMap<String, Double>()
            for ((card, chance) in recall) words[card]?.forEach { known[it] = maxOf(chance, known[it] ?: 0.0) }
            return known
        }

        /** The vocabulary before today, by grading the cards again as the log says. */
        private fun growth(answers: List<Answer>, words: Map<String, Set<String>>, today: Long): List<Pair<Long, Int>> {
            val byDay = answers.filter { it.day < today }.sortedBy { it.at }.groupBy { it.day }
            val first = byDay.keys.minOrNull() ?: return emptyList()
            val step = (today - first + POINTS - 1) / POINTS
            val memories = HashMap<Pair<String, Lang>, Review>()
            return (first..<today).mapNotNull { day ->
                for (a in byDay[day].orEmpty()) {
                    val card = a.cardKey to a.front
                    memories[card] = Session.grade(a.cardKey, a.front, memories[card], day, a.knew)
                }
                // Counted back from today, so that the steps are even.
                if ((today - day) % step != 0L) return@mapNotNull null
                val recall = memories.values.groupBy { it.cardKey }.mapValues { (_, both) -> both.maxOf { recall(it, day) } }
                day to known(recall, words).values.sum().toInt()
            }
        }

        /** Zero for a card just missed: it comes back the same day. */
        private fun recall(review: Review, today: Long) =
            if (review.dueDay <= review.lastDay) 0.0
            else Fsrs.retrievability(review.stability, (today - review.lastDay).coerceAtLeast(0))
    }
}
