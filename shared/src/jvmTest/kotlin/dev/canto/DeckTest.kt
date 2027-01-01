package dev.canto

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckTest {
    private val cards = File("../app/src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }

    @Test
    fun everyCardIsComplete() {
        assertTrue(cards.size >= 100)
        for (card in cards) {
            val fields = listOf(card.english, card.simplified, card.traditional, card.pinyin, card.cantonese)
            assertTrue(card.toString(), fields.all { it.isNotBlank() && it == it.trim() })
            assertTrue(card.toString(), card.jyutping.split(' ').all { Regex("[a-z]+[1-6]").matches(it) })
            assertNotNull(card.toString(), Romanization.align(card.cantonese, card.jyutping, yale = false))
            for (text in listOf(card.simplified, card.traditional)) assertNotNull(card.toString(), Romanization.mandarinTones(text, card.pinyin))
        }
    }

    @Test
    fun everySyllableCanBeAsked() {
        val snippets = File("../app/src/main/assets/${Snippet.ASSET}").useLines { lines -> File("../app/src/main/assets/${ToneWord.ASSET}").useLines { Snippet.parse(lines, it) } }
        assertEquals(snippets.size, snippets.distinctBy { it.clip.id }.size)
        assertEquals(snippets.map { it.voice }.sorted(), snippets.map { it.voice })
        for (snippet in snippets) {
            assertNotNull(snippet.toString(), Romanization.align(snippet.phrase.cantonese, snippet.phrase.jyutping, yale = false))
            for ((from, to) in listOfNotNull(snippet.from to snippet.to, snippet.word?.run { from to to })) assertTrue(snippet.toString(), from in 3..<to && to < snippet.clip.last - snippet.clip.first)
            assertTrue(snippet.toString(), snippet.questions.isNotEmpty() && (snippet.word == null) == snippet.words.isEmpty())
            snippet.word?.let { assertTrue(snippet.toString(), it.meaning?.isBlank() != true && it.before + it.after > 0 && (it.from < snippet.from) == (it.before > 0) && (it.to > snippet.to) == (it.after > 0)) }
            assertTrue(snippet.toString(), snippet.questions.all { it.accepts(it.tone) })
        }
        // Each voice says all of them, or some would never be right.
        for ((voice, its) in snippets.mapNotNull { it.question(Drill.Sounds) }.groupBy { it.voice }) {
            val tones = its.groupingBy { it.tone }.eachCount()
            assertTrue("$voice: $tones", tones.keys == setOf(1, 2, 4) && tones.values.min() >= 3)
        }
        // Syllables that are only there with one tone could be told without listening.
        val words = snippets.mapNotNull { it.question(Drill.Words) }.groupBy { it.base }
        assertTrue("${words.size}", words.size >= 20 && words.values.all { its -> its.distinctBy { it.tone }.size > 1 })
    }

    @Test
    fun everyCardHasTonesThatPeopleSay() {
        for (card in cards) for (reading in card.jyutping.split(' ')) assertTrue(card.toString(), reading.last().digitToInt() in Heard.tones(reading.dropLast(1)))
    }

    @Test
    fun everyWordSaysWhatItMeans() {
        val words = File("../app/src/main/assets/${ToneWord.ASSET}").useLines { ToneWord.parse(it) }
        for ((base, its) in words) {
            assertTrue(base, its.distinctBy { it.tone }.size > 1 && its.distinct().size == its.size)
            assertTrue(base, its.all { Regex("[a-z]+[1-6]").matches(it.reading) && it.character.length == 1 && it.meaning.isNotBlank() })
        }
    }

    @Test
    fun cardsAreDistinct() {
        for (field in listOf(Card::key, Card::cantonese, Card::simplified, Card::english)) {
            assertEquals(field.name, emptyMap<String, Int>(), cards.groupingBy(field).eachCount().filterValues { it > 1 })
        }
    }

    @Test
    fun topicsAreKnownAndWorthStudying() {
        val written = File("../app/src/main/assets/${Deck.ASSET}").readLines().drop(1).map { it.split('\t')[8] }
        assertEquals(written, cards.map { card -> card.topics.joinToString(" ") { it.name } })
        val counts = Topic.count(cards)
        for (topic in Topic.entries) assertTrue("$topic: ${counts[topic]}", (counts[topic] ?: 0) >= 20)
        assertTrue(cards.any { it.topics.size > 1 })
        assertEquals(setOf(Topic.Food, Topic.Cooking, Topic.Swearing), cards.single { it.key == "deck-y4" }.topics)
    }

    @Test
    fun everyCardHasItsRecording() {
        val clips = File("../app/src/main/assets/${Clip.ASSET}").useLines { Clip.parse(it) }
        assertEquals(cards.map { it.key }, clips.map { "deck-${it.id}" })
        assertTrue(clips.all { it.size in 5_000..200_000 && it.first in 0..<it.last && it.steps in -9..9 })
        assertTrue(clips.all { it.level.boost in -2..6 && it.level.dips.all { (at, depth) -> at in 0..<it.last - it.first && depth in 1..7 } })
    }
}
