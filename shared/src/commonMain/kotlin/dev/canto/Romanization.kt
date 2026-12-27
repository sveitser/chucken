package dev.canto

/** One written unit and its reading: a character, a digit, or a run of Latin letters. */
data class Syllable(val text: String, val reading: String, /** The reading without its tone. */ val toneless: String = "")

object Romanization {
    private val LATIN = Regex("""[A-Za-z][A-Za-z.' ]*[A-Za-z]|[A-Za-z]""")
    private val SYLLABLE = Regex("""([a-z]+)([1-6])""")
    private val PARTS = Regex("""(gw|kw|ng|[bpmfdtnlgkhwzcsj]?)(.*)""")
    private const val MARK = """[\u0300-\u030C]"""
    private const val VOWEL = "[aeiou]$MARK*"
    /** With the marks as characters of their own. A consonant belongs to the vowel after it; the last two are 嗯 and the end of 会儿 huìr. */
    private val PINYIN = Regex(
        """e$MARK*r(?!$VOWEL)|([zcs]h|[b-df-hj-np-tw-z])?($VOWEL)+(ng?(?!$VOWEL))?|h?[mn]$MARK*g?|r""",
    )
    /** The marks of the four tones, and the letters that Unicode has with each. The second u is ü, whose dots do not matter here. */
    private const val MARKS = "\u0304\u0301\u030C\u0300"
    private const val LETTERS = "aeiouunm"
    private val MARKED = listOf("āēīōūǖ", "áéíóúǘńḿ", "ǎěǐǒǔǚň", "àèìòùǜǹ")

    /**
     * Pairs characters with readings. Latin letters are read as written, so they take no
     * reading. Returns null when the counts differ, as can happen in a card typed by hand.
     */
    fun align(text: String, jyutping: String, yale: Boolean): List<Syllable>? {
        val readings = jyutping.split(' ').filter { it.isNotBlank() }
        val tokens = tokens(text).map(text::substring)
        val spoken = tokens.count { !it.isLatin() }
        if (tokens.isEmpty() || spoken != readings.size) return null
        val next = readings.iterator()
        return tokens.map { if (it.isLatin()) Syllable(it, "") else next.next().let { reading -> Syllable(it, show(reading, yale), toneless(reading, yale)) } }
    }

    /** Where the characters, digits and runs of letters are, without the punctuation. */
    fun tokens(text: String): List<IntRange> = buildList {
        var at = 0
        while (at < text.length) {
            // Rare characters take two places.
            val size = if (text[at].isHighSurrogate()) 2 else 1
            val token = LATIN.matchAt(text, at)?.value ?: text.substring(at).take(size)
            if (token.isLatin() || token[0] in '0'..'9' || isHan(token[0])) add(at..<at + token.length)
            at += token.length
        }
    }

    /** Regular expressions know \p{IsHan} on Android only. The last range starts the characters that take two places. */
    internal fun isHan(c: Char) = c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'\uFAFF' || c in "々〇" || c in '\uD840'..'\uD88D'

    /** The tone of each thing [align] finds, null for letters. */
    fun tones(text: String, jyutping: String) = align(text, jyutping, yale = false)?.map { it.reading.lastOrNull()?.digitToIntOrNull() }

    /** The same for Mandarin, 0 being the neutral tone. Letters and digits can stand in the pinyin as they are. */
    fun mandarinTones(text: String, pinyin: String): List<Int?>? {
        val reading = pinyin.lowercase().map(::separateMark).joinToString("")
        var at = 0
        fun skip() {
            while (at < reading.length && !reading[at].isLetterOrDigit()) at++
        }
        val tones = ArrayList<Int?>()
        for (token in tokens(text).map(text::substring)) {
            skip()
            if (reading.startsWith(token, at, ignoreCase = true)) {
                tones += null
                at += token.length
                continue
            }
            val syllable = PINYIN.matchAt(reading, at)?.value?.takeIf { !token.isLatin() } ?: return null
            tones += if (syllable == "r") tones.lastOrNull() else syllable.maxOf { MARKS.indexOf(it) } + 1
            at += syllable.length
        }
        skip()
        return tones.takeIf { at == reading.length }
    }

    private fun separateMark(c: Char): String {
        if (c == 'ü') return "u"
        val tone = MARKED.indexOfFirst { c in it }
        return if (tone < 0) "$c" else "${LETTERS[MARKED[tone].indexOf(c)]}${MARKS[tone]}"
    }

    fun show(jyutping: String, yale: Boolean) =
        if (yale) jyutping.split(' ').joinToString(" ", transform = ::toYale) else jyutping

    /** One syllable without its tone. In Yale those are the letters of the mid one. */
    fun toneless(syllable: String, yale: Boolean) = if (yale) toYale(syllable.dropLast(1) + 3) else syllable.trimEnd { it.isDigit() }

    private fun String.isLatin() = first() in 'A'..'Z' || first() in 'a'..'z'

    /** Converts one Jyutping syllable to Yale with tone marks; anything else passes through. */
    fun toYale(syllable: String): String {
        val (letters, toneText) = SYLLABLE.matchEntire(syllable)?.destructured ?: return syllable
        val tone = toneText.toInt()
        val low = tone >= 4
        val h = if (low) "h" else ""
        if (letters.none { it in "aeiou" }) {
            // m, ng, hm or hng.
            val at = letters.indexOfFirst { it in "mn" }
            return if (at < 0) syllable else letters.take(at) + accent(letters[at], tone) + letters.drop(at + 1) + h
        }

        var (initial, final) = PARTS.matchEntire(letters)!!.destructured
        initial = when (initial) {
            "z" -> "j"
            "c" -> "ch"
            "j" -> if (final.startsWith("yu")) "" else "y"
            else -> initial
        }
        final = when {
            final == "aa" -> "a"
            final.startsWith("oe") || final.startsWith("eo") -> "eu" + final.drop(2)
            else -> final
        }
        // In "yu" the y is part of the vowel but the mark sits on the u.
        val start = final.indexOfFirst { it in "aeiou" }
        val end = final.indexOfLast { it in "aeiou" } + 1
        return initial + final.take(start) + accent(final[start], tone) + final.substring(start + 1, end) + h + final.drop(end)
    }

    /** One character where Unicode has it, else the letter and a combining mark. */
    private fun accent(letter: Char, tone: Int): String {
        val mark = when (tone) {
            1 -> 0
            2, 5 -> 1
            4 -> 3
            else -> return "$letter"
        }
        return "${MARKED[mark].getOrNull(LETTERS.indexOf(letter)) ?: "$letter${MARKS[mark]}"}"
    }

    /**
     * What to send to a voice. Hong Kong writes both gam2 (like that) and gam3 (so much) as 咁, and voices
     * read that as gam3, so gam2 is sent in its careful spelling, 噉.
     */
    fun spoken(cantonese: String, jyutping: String): String {
        val readings = align(cantonese, jyutping, yale = false).orEmpty().filter { it.text == "咁" }.iterator()
        return cantonese.map { if (it == '咁' && readings.hasNext() && readings.next().reading == "gam2") '噉' else it }
            .joinToString("")
    }
}
