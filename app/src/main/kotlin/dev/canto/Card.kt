package dev.canto

import android.content.Context

enum class Lang { Cantonese, Mandarin }
enum class Kind { Sentence, Word, Slang, Own }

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
    val kind: Kind = Kind.Own,
    /** Asset with the Cantonese spoken by the voice model, if it has said this card. */
    val model: String? = null,
    /** Asset with the Cantonese spoken by a real person, for the cards somebody was found saying. */
    val person: String? = null,
) {
    /** Made from a recording of somebody in Hong Kong talking, rather than written first and then spoken. */
    val overheard get() = person != null && model == null
}

/** The built-in deck, one card per line, most useful first within each kind. */
object Deck {
    const val ASSET = "deck.tsv"
    const val MODEL = "voice/model"
    const val PEOPLE = "voice/people"

    fun load(context: Context): List<Card> =
        context.assets.open(ASSET).bufferedReader().useLines {
            parse(it, context.assets.list(PEOPLE).orEmpty().toSet(), context.assets.list(MODEL).orEmpty().toSet())
        }

    /** [people] and [model] name the files in [PEOPLE] and [MODEL]. */
    fun parse(lines: Sequence<String>, people: Set<String> = emptySet(), model: Set<String> = emptySet()): List<Card> = lines.drop(1).filter { it.isNotBlank() }.map { line ->
        val f = line.split('\t')
        Card(
            key = "deck-${f[0]}",
            english = f[1],
            simplified = f[2],
            traditional = f[3],
            pinyin = f[4],
            cantonese = f[5],
            jyutping = f[6],
            kind = when (f[7]) {
                "sentence" -> Kind.Sentence
                "slang" -> Kind.Slang
                else -> Kind.Word
            },
            note = f[8],
            model = "${f[0]}.ogg".takeIf { it in model }?.let { "$MODEL/$it" },
            person = "${f[0]}.ogg".takeIf { it in people }?.let { "$PEOPLE/$it" },
        )
    }.toList()
}
