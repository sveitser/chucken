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
) {
    /** What to play for only the syllable. */
    val sound get() = phrase.copy(key = "$SOUND${clip.id}")

    /** Like all questions it is about one of the tones, but only the four that are easy to hear. */
    val question: ToneQuestion get() {
        val (character, reading) = Romanization.align(phrase.cantonese, phrase.jyutping, yale = false)!![at]
        return ToneQuestion(phrase, at, character, reading, four = true, heard = this)
    }

    /** Only the syllable, from the recording of the phrase. What is around it is silent, but has to be there: a frame of an MP3 needs those before it. */
    fun cut(phrase: ByteArray): ByteArray {
        val frames = Mp3.frames(phrase)
        require(from in BEFORE..<to && to < frames.size) { "${clip.id} has only ${frames.size} frames" }
        val silent = List(frames.size) { i -> frames[i].copyOf().also { Mp3.louder(it, -255) } }
        // Players cut off the very start and end.
        val ends = List(ENDS) { silent[from - BEFORE] }
        return Mp3.join(ends + silent.subList(from - BEFORE, from) + frames.subList(from, to).onEach { Mp3.louder(it, steps) } + silent[to] + ends)
    }

    companion object {
        const val ASSET = "voices.tsv"
        private const val PHRASE = "voice-"
        private const val SOUND = "syllable-"
        private const val BEFORE = 3
        private const val ENDS = 8

        fun parse(lines: Sequence<String>): List<Snippet> = lines.filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            val phrase = Card("$PHRASE${f[0]}", english = "", simplified = "", traditional = "", pinyin = "", cantonese = f[2], jyutping = f[3])
            val clip = Clip(f[0], f[8], f[9].toLong(), f[10].toInt(), f[11].toInt(), f[12].toInt(), f[13].toInt())
            Snippet(f[1].toInt(), phrase, at = f[4].toInt(), clip, from = f[5].toInt(), to = f[6].toInt(), steps = f[7].toInt())
        }.toList()
    }
}

/** Everything there is a recording of, by the key of its card. */
class Sounds(deck: List<Clip>, val snippets: List<Snippet>) {
    /** What to fetch. */
    val clips: Map<String, Clip> = deck.associateBy { "deck-${it.id}" } + snippets.associate { it.phrase.key to it.clip }
    private val syllables = snippets.associateBy { it.sound.key }

    /** Whether [key] is only there as a recording, which a phone's voice cannot stand in for. */
    fun onlyRecorded(key: String) = !key.startsWith("deck-") && source(key) != null

    /** The key in [clips] of what [key] is, or is a part of. */
    fun source(key: String): String? = syllables[key]?.phrase?.key ?: key.takeIf { it in clips }

    /** What to play for [key], as loud as the others, from the recording that was [cut] for its [source]. */
    fun play(key: String, cut: ByteArray): ByteArray = syllables[key]?.let {
        try {
            it.cut(cut)
        } catch (_: IllegalArgumentException) {
            null
        }
    } ?: clips.getValue(key.takeIf { it in clips } ?: source(key)!!).level.apply(cut)
}
