package dev.canto

/** One written unit and its reading: a character, a digit, or a run of Latin letters. */
data class Syllable(val text: String, val reading: String)

object Romanization {
    private val TOKEN = Regex("""\p{IsHan}|\d|[A-Za-z][A-Za-z.' ]*[A-Za-z]|[A-Za-z]""")
    private val SYLLABLE = Regex("""([a-z]+)([1-6])""")
    private val PARTS = Regex("""(gw|kw|ng|[bpmfdtnlgkhwzcsj]?)(.*)""")

    /**
     * Pairs characters with readings. Latin letters are read as written, so they take no
     * reading. Returns null when the counts differ, as can happen in a card typed by hand.
     */
    fun align(text: String, jyutping: String, yale: Boolean): List<Syllable>? {
        val readings = jyutping.split(' ').filter { it.isNotBlank() }
        val tokens = TOKEN.findAll(text).map { it.value }.toList()
        val spoken = tokens.count { !it.isLatin() }
        if (tokens.isEmpty() || spoken != readings.size) return null
        val next = readings.iterator()
        return tokens.map { Syllable(it, if (it.isLatin()) "" else show(next.next(), yale)) }
    }

    fun show(jyutping: String, yale: Boolean) =
        if (yale) jyutping.split(' ').joinToString(" ", transform = ::toYale) else jyutping

    private fun String.isLatin() = first() in 'A'..'Z' || first() in 'a'..'z'

    /** Converts one Jyutping syllable to Yale with tone marks; anything else passes through. */
    fun toYale(syllable: String): String {
        val (letters, toneText) = SYLLABLE.matchEntire(syllable)?.destructured ?: return syllable
        val tone = toneText.toInt()
        val low = tone >= 4
        val mark = when (tone) {
            1 -> "\u0304"
            2, 5 -> "\u0301"
            4 -> "\u0300"
            else -> ""
        }
        fun String.compose() = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFC)
        if (letters == "m" || letters == "ng") {
            return (letters.take(1) + mark + letters.drop(1) + if (low) "h" else "").compose()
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
        return (initial + final.take(start + 1) + mark + final.substring(start + 1, end) +
            (if (low) "h" else "") + final.drop(end)).compose()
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
