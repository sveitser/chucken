package dev.canto

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryTest {
    private val dictionary = Dictionary(
        File("../app/src/main/assets/${Dictionary.ASSET}").readBytes(),
        File("../app/src/main/assets/frequency.tsv").useLines { Frequency.parse(it) },
    )
    /** tools/street/voices.py splits them on its own, as it needs to know before it cuts. */
    @Test
    fun soundsAreWholeWords() {
        val snippets = File("../app/src/main/assets/${Snippet.ASSET}").useLines { lines -> File("../app/src/main/assets/${ToneWord.ASSET}").useLines { Snippet.parse(lines, it) } }
        for (snippet in snippets) {
            val word = snippet.word ?: continue
            val all = dictionary.words(snippet.phrase)
            val i = all.indexOfFirst { snippet.at in it.from..<it.to }
            assertEquals(snippet.toString(), all[i].to - all[i].from > 1, word.meaning != null)
            val its = if (all[i].to - all[i].from > 1) all[i] else all[i].copy(from = all[i - 1].from)
            assertEquals(snippet.toString(), its.from to its.to, snippet.at - word.before to snippet.at + word.after + 1)
        }
    }

    private val deck = File("../app/src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }

    @Test
    fun splitsSentencesIntoWords() {
        fun split(id: String) = deck.single { it.key == "deck-$id" }.let { dictionary.words(it) }.joinToString(" ") { it.text }
        assertEquals("我哋 可以 開始 煮飯 哎呀 仆街 唔記得 煲飯", split("y4"))
        assertEquals("個 問題 就 係 你 根本 就 冇 咁 嘅 消費力 關 你 撚 事 咩 行開 啲 啦 唔該 你", split("y5"))
    }

    @Test
    fun everySyllableOfTheDeckBelongsToAWord() {
        val unknown = ArrayList<String>()
        for (card in deck) {
            val syllables = Romanization.align(card.cantonese, card.jyutping, yale = false)!!
            val words = dictionary.words(card)
            for (w in words) assertEquals(card.cantonese, w.text, syllables.subList(w.from, w.to).joinToString("") { it.text })
            assertEquals(card.cantonese, syllables.indices.filter { syllables[it].reading.isNotEmpty() && syllables[it].text[0] !in '0'..'9' }, words.flatMap { it.from..<it.to })
            unknown += words.filter { it.meanings.isEmpty() }.map { it.text }
        }
        assertEquals(emptyList<String>(), unknown.distinct())
    }

    @Test
    fun theReadingPicksTheMeaning() {
        assertEquals("damn, shit", dictionary.meanings("仆街", "puk1 gaai1").first())
        assertTrue(dictionary.meanings("咁", "gam3").first().startsWith("so, this much"))
        assertTrue(dictionary.meanings("咁", "gam2").first().startsWith("like this"))
        // A reading it does not list is no reason to say nothing.
        assertTrue(dictionary.meanings("電話", "din6 waa6").isNotEmpty())
    }

    @Test
    fun theFirstAndLastLinesAreFound() {
        val lines = File("../app/src/main/assets/${Dictionary.ASSET}").readLines()
        for (line in listOf(lines.first(), lines[1], lines[lines.size / 2], lines.last())) {
            val (word, reading, meanings) = line.split('\t')
            assertTrue(word, dictionary.meanings(word, reading).containsAll(meanings.split('/')))
        }
        assertEquals(emptyList<String>(), dictionary.meanings("沒有這個詞", ""))
    }
}
