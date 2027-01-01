package dev.canto

/** What plays a card's Cantonese. [Model] is only in reports from when the deck also had a voice model. */
enum class Source { Person, Model, Phone }

/** Something on a card that can be wrong. */
enum class Field { Cantonese, Jyutping, Mandarin, Pinyin, English, Note, Voice }

/** A [field], or only the syllable [at] this place in it, counted as in [Romanization.align]. */
data class Part(val field: Field, val at: Int? = null) {
    override fun toString() = if (at == null) field.name else "${field.name}:$at"

    companion object {
        fun parse(text: String) = Part(Field.valueOf(text.substringBefore(':')), text.substringAfter(':', "").toIntOrNull())
    }
}

/** A report: what was heard last, and the parts tapped as wrong, if any. */
data class Problem(val source: Source, val parts: Set<Part> = emptySet()) {
    override fun toString() = (listOf(source.name) + parts).joinToString(" ")

    /** With [part] marked as wrong, or as fine after all. The voice that is wrong is the one just [heard], not the one from when the card was reported. */
    fun mark(part: Part, heard: Source) = when {
        part in parts -> copy(parts = parts - part)
        part.field == Field.Voice -> Problem(heard, parts + part)
        else -> copy(parts = parts + part)
    }

    companion object {
        fun parse(text: String): Problem {
            val words = text.split(' ')
            return Problem(Source.valueOf(words[0]), words.drop(1).map(Part::parse).toSet())
        }
    }
}

/** What a report on a tone is about: the sound itself, or which tone the character has. */
private val ToneQuestion.part get() = Part(if (heard != null) Field.Voice else Field.Jyutping, at)

/** Whether it is reported that this tone is not what it says. */
fun ToneQuestion.isFlagged(problems: Map<String, Problem>) = problems[card.key]?.let { part in it.parts } == true

/** The report on the card of this with the tone marked as wrong, or as fine after all. [old] is what it was, null being none. */
fun ToneQuestion.flag(old: Problem?, source: Source): Problem? =
    if (old == null || part !in old.parts) (old ?: Problem(source)).let { it.copy(parts = it.parts + part) } else old.copy(parts = old.parts - part).takeIf { it.parts.isNotEmpty() }

/** Those that are not reported as wrong. */
fun List<Snippet>.fine(problems: Map<String, Problem>) = filter { snippet -> snippet.questions.none { it.isFlagged(problems) } }

/** The cards reported as wrong, as text to send to whoever fixes the deck. */
object Problems {
    /** [reported] is by card key. Cards that are gone since are listed by key alone. */
    fun export(reported: Map<String, Problem>, cards: List<Card>, version: String): String {
        val byKey = cards.associateBy { it.key }
        val lines = reported.map { (key, problem) ->
            val voice = problem.source.name.lowercase()
            val card = byKey[key] ?: return@map "$key\t$voice"
            listOf(key, voice, wrong(problem.parts, card), card.cantonese, card.jyutping, card.simplified, card.pinyin, card.english).joinToString("\t")
        }
        return (listOf("Chucken $version problems: ${reported.size}", "card\tvoice\twrong\tcantonese\tjyutping\tmandarin\tpinyin\tenglish") + lines)
            .joinToString("\n")
    }

    /** As in "cantonese 3 嚟, english": which syllable, as the same one can come twice. */
    private fun wrong(parts: Set<Part>, card: Card): String {
        val syllables = Romanization.align(card.cantonese, card.jyutping, yale = false).orEmpty()
        return parts.sortedWith(compareBy({ it.field }, { it.at })).joinToString(", ") { (field, at) ->
            val syllable = at?.let(syllables::getOrNull)
            val name = field.name.lowercase()
            if (syllable == null) name else "$name ${at + 1} ${if (field == Field.Jyutping) syllable.reading else syllable.text}"
        }
    }
}
