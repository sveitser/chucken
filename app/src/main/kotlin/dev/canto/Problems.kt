package dev.canto

/** What plays a card's Cantonese. */
enum class Source { Person, Model, Phone }

/** The cards reported as wrong, as text to send to whoever fixes the deck. */
object Problems {
    /** [reported] maps card keys to what was last heard. Cards that are gone since are listed by key alone. */
    fun export(reported: Map<String, Source>, cards: List<Card>, version: String): String {
        val byKey = cards.associateBy { it.key }
        val lines = reported.map { (key, source) ->
            val voice = source.name.lowercase()
            val card = byKey[key] ?: return@map "$key\t$voice"
            listOf(key, voice, card.cantonese, card.jyutping, card.simplified, card.english).joinToString("\t")
        }
        return (listOf("Canto $version problems: ${reported.size}", "card\tvoice\tcantonese\tjyutping\tmandarin\tenglish") + lines)
            .joinToString("\n")
    }
}
