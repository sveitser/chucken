package dev.canto

/**
 * A syllable out of what somebody says, to learn how the tones sound before reading them. Many are of the same [voice], as the tones
 * only make sense once you know how high somebody speaks. tools/street/voices.py chooses them.
 */
data class Snippet(
    /** From 1, in the order to learn them. */
    val voice: Int,
    /** What is said around it. */
    val phrase: Card,
    /** Which of the things that [Romanization.align] finds in the [phrase]. */
    val at: Int,
    val clip: Clip,
    /** Its frames in the recording of the [phrase], the last one not included. */
    val from: Int,
    val to: Int,
    /** Steps of 1.5 dB to make it louder by than the phrase. */
    val steps: Int,
    /** Its pitch alone shows its tone, so it is for [Drill.Sounds]. */
    val clear: Boolean = true,
    /** The word it is in, if that can be heard too. */
    val word: Stretch? = null,
    /** What it may be for [Drill.Words], one for each tone that the syllable has. Empty if it is not for that. */
    val words: List<ToneWord> = emptyList(),
) {
    /** What to play for only the syllable. */
    val sound get() = phrase.copy(key = "$SOUND${clip.id}")

    /** What to play for its whole [word]. */
    val whole get() = phrase.copy(key = "$WHOLE${clip.id}")

    /** What it asks, for each [Drill] it is good for. */
    val questions: List<ToneQuestion> get() {
        val (character, reading) = said(phrase, at)
        val question = ToneQuestion(phrase, at, character, reading, heard = this)
        return listOfNotNull(question.takeIf { clear }, question.copy(words = words).takeIf { words.isNotEmpty() })
    }

    /** Null if it is not good for [drill]. */
    fun question(drill: Drill) = questions.find { it.drill == drill }

    /** Only the syllable, or other frames, from the recording of the phrase. What is around is silent, but has to be there: a frame of an MP3 needs those before it. */
    fun cut(phrase: ByteArray, from: Int = this.from, to: Int = this.to): ByteArray {
        val frames = Mp3.frames(phrase)
        require(from in BEFORE..<to && to < frames.size) { "${clip.id} has only ${frames.size} frames" }
        val silent = List(frames.size) { i -> frames[i].copyOf().also { Mp3.louder(it, -255) } }
        // Players cut off the very start and end.
        val ends = List(ENDS) { silent[from - BEFORE] }
        return Mp3.join(ends + silent.subList(from - BEFORE, from) + frames.subList(from, to).onEach { Mp3.louder(it, steps) } + silent[to] + ends)
    }

    /** Some frames, as for a syllable, and how many syllables they have before and after it. */
    data class Stretch(
        val from: Int, val to: Int, val before: Int, val after: Int,
        /** Of the word, in English. Null if the syllable is a word of its own, when the stretch is that and the word before. */
        val meaning: String? = null,
    )

    companion object {
        const val ASSET = "voices.tsv"
        private const val PHRASE = "voice-"
        private const val SOUND = "syllable-"
        private const val WHOLE = "word-"
        private const val BEFORE = 3
        private const val ENDS = 8

        private fun said(phrase: Card, at: Int) = Romanization.align(phrase.cantonese, phrase.jyutping, yale = false)!![at]

        /** [words] are those of [ToneWord.ASSET]. */
        fun parse(lines: Sequence<String>, words: Sequence<String>): List<Snippet> = ToneWord.parse(words).let { all -> lines.filter { it.isNotBlank() }.map { line -> parse(line, all) }.toList() }

        private fun parse(line: String, words: Map<String, List<ToneWord>>): Snippet {
            val f = line.split('\t')
            val phrase = Card("$PHRASE${f[0]}", english = "", simplified = "", traditional = "", pinyin = "", cantonese = f[2], jyutping = f[3])
            val clip = Clip(f[0], f[8], f[9].toLong(), f[10].toInt(), f[11].toInt(), f[12].toInt(), f[13].toInt())
            val at = f[4].toInt()
            val word = if (f[15].isEmpty()) null else f.subList(15, 19).map { it.toInt() }.let { (from, to, before, after) -> Stretch(from, to, before, after, f[19].ifEmpty { null }) }
            val choices = if (word == null) emptyList() else said(phrase, at).let { (character, reading) -> ToneWord.choices(words, reading, character, f[10].toInt()) }
            return Snippet(f[1].toInt(), phrase, at, clip, from = f[5].toInt(), to = f[6].toInt(), steps = f[7].toInt(), clear = f[14] == "1", word, choices)
        }
    }
}

/** One of the words that a syllable can be with one of its tones. */
data class ToneWord(
    /** The Jyutping, with the tone. */
    val reading: String,
    val character: String,
    /** In English. */
    val meaning: String,
) {
    val tone get() = reading.last().digitToInt()

    companion object {
        /** Syllables with all tones they have in speech, each with some common words. */
        const val ASSET = "words.tsv"

        /** By their reading without the tone. */
        fun parse(lines: Sequence<String>): Map<String, List<ToneWord>> =
            lines.filter { it.isNotBlank() }.map { line -> line.split('\t').let { (reading, character, meaning) -> ToneWord(reading, character, meaning) } }.groupBy { it.reading.dropLast(1) }

        /** One for each tone, in order: what is [said], and for the others any, which [seed] decides. Always the same ones would give away what is not. Empty if [said] is not there. */
        fun choices(words: Map<String, List<ToneWord>>, reading: String, said: String, seed: Int): List<ToneWord> {
            val all = words[reading.dropLast(1)].orEmpty()
            val right = all.find { it.reading == reading && it.character == said } ?: return emptyList()
            return all.groupBy { it.tone }.entries.sortedBy { it.key }.map { (tone, some) -> if (tone == right.tone) right else some[(seed shr tone) % some.size] }
        }
    }
}

/** Everything there is a recording of, by the key of its card. */
class Sounds(deck: List<Clip>, val snippets: List<Snippet>) {
    /** What to fetch. */
    val clips: Map<String, Clip> = deck.associateBy { "deck-${it.id}" } + snippets.associate { it.phrase.key to it.clip }
    private val syllables = snippets.associateBy { it.sound.key } + snippets.filter { it.word != null }.associateBy { it.whole.key }

    /** Whether [key] is only there as a recording, which a phone's voice cannot stand in for. */
    fun onlyRecorded(key: String) = !key.startsWith("deck-") && source(key) != null

    /** The key in [clips] of what [key] is, or is a part of. */
    fun source(key: String): String? = syllables[key]?.phrase?.key ?: key.takeIf { it in clips }

    /** What to play for [key], as loud as the others, from the recording that was [cut] for its [source]. */
    fun play(key: String, cut: ByteArray): ByteArray = syllables[key]?.let {
        try {
            if (key == it.whole.key) it.cut(cut, it.word!!.from, it.word.to) else it.cut(cut)
        } catch (_: IllegalArgumentException) {
            null
        }
    } ?: clips.getValue(key.takeIf { it in clips } ?: source(key)!!).level.apply(cut)
}
