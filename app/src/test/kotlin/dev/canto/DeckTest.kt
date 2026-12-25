package dev.canto

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckTest {
    private fun files(folder: String) = File("src/main/assets/$folder").list().orEmpty().toSet()
    private val cards = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it, files(Deck.PEOPLE), files(Deck.MODEL)) }

    @Test
    fun everyCardIsComplete() {
        assertTrue(cards.size > 800)
        for (card in cards) {
            val fields = listOf(card.english, card.simplified, card.traditional, card.pinyin, card.cantonese)
            assertTrue(card.toString(), fields.all { it.isNotBlank() && it == it.trim() })
            assertTrue(card.toString(), card.jyutping.split(' ').all { Regex("[a-z]+[1-6]").matches(it) })
            assertNotNull(card.toString(), Romanization.align(card.cantonese, card.jyutping, yale = false))
        }
    }

    @Test
    fun cardsAreDistinct() {
        for (field in listOf(Card::key, Card::cantonese, Card::simplified, Card::english)) {
            assertEquals(field.name, emptyMap<String, Int>(), cards.groupingBy(field).eachCount().filterValues { it > 1 })
        }
    }

    @Test
    fun recordingsBelongToCards() {
        val wanted = cards.map { it.key.removePrefix("deck-") + ".ogg" }.toSet()
        assertEquals("recordings without a card", emptySet<String>(), files(Deck.MODEL) + files(Deck.PEOPLE) - wanted)
        // A card without one falls back to the phone's voice, which should stay rare.
        val silent = cards.filter { it.person == null && it.model == null }
        assertTrue("no recording: $silent", silent.size <= 1)
    }

    @Test
    fun overheardCardsComeFirst() {
        val overheard = cards.filter { it.overheard }
        assertTrue("${overheard.size}", overheard.size >= 90)
        assertTrue(overheard.all { it.key.startsWith("deck-y") && it.kind == Kind.Sentence })
        assertEquals(overheard, Session.newOrder(cards).take(overheard.size))
    }

    @Test
    fun commonWordsComeFirst() {
        fun rank(text: String) = cards.filter { it.kind == cards.single { c -> c.cantonese == text }.kind }.indexOfFirst { it.cantonese == text }
        assertTrue(rank("我") < 20)
        assertTrue(rank("屋企") < rank("雪櫃"))
        assertTrue(rank("食") < rank("士多啤梨"))
        assertTrue(cards.count { it.kind == Kind.Slang } > 30)
        assertTrue(cards.count { it.kind == Kind.Sentence } > 300)
        assertTrue(rank("唔緊要") < rank("我對花生敏感"))
    }
}
