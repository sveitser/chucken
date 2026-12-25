package dev.canto

import android.content.Context

enum class Lang { Cantonese, Mandarin }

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
    /** Asset with somebody saying the Cantonese. Cards you add have none. */
    val recording: String? = null,
) {
    /** What a phone's voice should say. */
    fun spoken(lang: Lang) = if (lang == Lang.Cantonese) Romanization.spoken(cantonese, jyutping) else simplified
}

/** The built-in deck: sentences overheard in Hong Kong videos, one per line, in teaching order. */
object Deck {
    const val ASSET = "deck.tsv"
    const val VOICE = "voice/people"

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
            recording = "$VOICE/${f[0]}.ogg",
        )
    }.toList()
}
