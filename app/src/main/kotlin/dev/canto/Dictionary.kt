package dev.canto

import android.content.Context
import kotlin.math.ln

/** A word of a sentence: its syllables from [from] up to [to], how the card says it, and what the dictionary knows. */
data class Word(val text: String, val reading: String, val from: Int, val to: Int, val meanings: List<String>)

/** Cantonese to English, from CC-Canto and CC-CEDICT. tools/dictionary.py makes the file: word, reading, meanings, sorted by the word's bytes. */
class Dictionary(private val file: ByteArray, private val frequency: Frequency) {
    /** Splits the sentence of a card into words. Letters and digits are left out, and a card whose readings do not fit has none. */
    fun words(card: Card): List<Word> {
        val syllables = Romanization.align(card.cantonese, card.jyutping, yale = false) ?: return emptyList()
        val words = ArrayList<Word>()
        // Runs of characters without punctuation or letters between them.
        var at = 0
        var run = 0
        var text = ""
        fun close(next: Int) {
            var i = run
            for (word in split(text)) {
                val reading = syllables.subList(i, i + word.length).joinToString(" ") { it.reading }
                words += Word(word, reading, i, i + word.length, meanings(word, reading))
                i += word.length
            }
            text = ""
            run = next
        }
        syllables.forEachIndexed { i, syllable ->
            val found = card.cantonese.indexOf(syllable.text, at)
            val character = syllable.text.length == 1 && Character.isIdeographic(syllable.text[0].code)
            if (found > at || !character) close(i)
            if (character) text += syllable.text else run = i + 1
            at = found + syllable.text.length
        }
        close(syllables.size)
        return words
    }

    /** The likeliest words, by how often each is said. */
    private fun split(text: String): List<String> {
        val best = DoubleArray(text.length + 1) { if (it == 0) 0.0 else Double.MAX_VALUE }
        val start = IntArray(text.length + 1)
        for (from in text.indices) for (to in from + 1..minOf(text.length, from + LONGEST)) {
            val word = text.substring(from, to)
            if (word.length > 1 && !isWord(word)) continue
            val cost = best[from] - ln(maxOf(frequency.share(word), if (word.length > 1) WORD else RARE))
            if (cost < best[to]) {
                best[to] = cost
                start[to] = from
            }
        }
        return generateSequence(text.length) { start[it] }.takeWhile { it > 0 }.map { text.substring(start[it], it) }.toList().asReversed()
    }

    /** The dictionary also has phrases like 係呀 and 你嘅, which hide the words in them. */
    private fun isWord(text: String) = (text.last() !in ENDINGS || text in EXCLAMATIONS) && entries(text).isNotEmpty()

    /** What [word] means when said like [reading], or in any way if that one is not listed. */
    fun meanings(word: String, reading: String): List<String> {
        val all = entries(word)
        return all.filter { it.first == reading }.ifEmpty { all }.flatMap { it.second }.distinct()
    }

    /** Readings and meanings of [word], found by halving the file. */
    private fun entries(word: String): List<Pair<String, List<String>>> {
        val key = word.toByteArray() + TAB
        var low = 0
        var high = file.size
        // The first line that does not come before the word starts at low.
        while (low < high) {
            val line = lineStart((low + high) / 2)
            if (compare(line, key) < 0) low = lineEnd(line) + 1 else high = line
        }
        val found = ArrayList<Pair<String, List<String>>>()
        while (low < file.size && compare(low, key) == 0) {
            val end = lineEnd(low)
            val (reading, meanings) = file.decodeToString(low + key.size, end).split('\t')
            found += reading to meanings.split('/')
            low = end + 1
        }
        return found
    }

    private fun lineStart(at: Int): Int {
        var i = at
        while (i > 0 && file[i - 1] != NEWLINE) i--
        return i
    }

    private fun lineEnd(at: Int): Int {
        var i = at
        while (i < file.size && file[i] != NEWLINE) i++
        return i
    }

    /** Compares the start of the line at [line] with [key], as unsigned bytes. */
    private fun compare(line: Int, key: ByteArray): Int {
        for (i in key.indices) {
            val a = if (line + i < file.size) file[line + i].toInt() and 0xFF else -1
            val b = key[i].toInt() and 0xFF
            if (a != b) return a - b
        }
        return 0
    }

    companion object {
        const val ASSET = "dictionary.tsv"
        private const val TAB = '\t'.code.toByte()
        private const val NEWLINE = '\n'.code.toByte()
        private const val LONGEST = 8
        /** The least share for a character of its own, and for a longer word, which is rarely there by chance. */
        private const val RARE = 1e-6
        private const val WORD = 2e-4
        private const val ENDINGS = "呀㗎喇啦嘅咗"
        private val EXCLAMATIONS = setOf("哎呀")

        fun load(context: Context, frequency: Frequency) = Dictionary(context.assets.open(ASSET).use { it.readBytes() }, frequency)
    }
}
