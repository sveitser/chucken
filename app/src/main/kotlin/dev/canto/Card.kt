package dev.canto

import android.content.Context

enum class Lang {
    Cantonese, Mandarin,
    /** Only ever spoken, on the road. On a card it stands with the Mandarin, as its meaning. */
    English;

    /** The side of a card it is on. */
    val side get() = if (this == Cantonese) Cantonese else Mandarin

    companion object {
        /** Those a card can start with. */
        val sides = listOf(Cantonese, Mandarin)
    }
}

data class Card(
    /** Stable across releases: review history hangs off it. */
    val key: String,
    val english: String,
    val simplified: String,
    val traditional: String,
    val pinyin: String,
    val cantonese: String,
    val jyutping: String,
    val note: String = "",
) {
    /** The Mandarin in the chosen characters, or nothing if it is not wanted. A card without English shows it anyway. */
    fun mandarin(settings: Settings) = when {
        !settings.mandarin && english.isNotBlank() -> ""
        settings.traditionalMandarin && traditional.isNotBlank() -> traditional
        else -> simplified
    }

    fun english(settings: Settings) = if (settings.english || simplified.isBlank()) english else ""

    /** The notes are in English. */
    fun note(settings: Settings) = if (settings.english) note else ""

    /** What a phone's voice should say. */
    fun spoken(lang: Lang) = when (lang) {
        Lang.Cantonese -> Romanization.spoken(cantonese, jyutping)
        Lang.Mandarin -> simplified
        Lang.English -> english
    }
}

/** The built-in deck: sentences overheard in Hong Kong videos, one per line, in teaching order. */
object Deck {
    const val ASSET = "deck.tsv"

    fun load(context: Context): List<Card> =
        context.assets.open(ASSET).bufferedReader().useLines { parse(it) }

    fun parse(lines: Sequence<String>): List<Card> = lines.drop(1).filter { it.isNotBlank() }.map { line ->
        val f = line.split('\t')
        Card(
            key = "deck-${f[0]}",
            english = f[1],
            simplified = f[2],
            traditional = f[3],
            pinyin = f[4],
            cantonese = f[5],
            jyutping = f[6],
            note = f[7],
        )
    }.toList()
}
