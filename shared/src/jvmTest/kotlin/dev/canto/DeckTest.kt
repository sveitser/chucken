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
    fun cardsAreDistinct() {
        for (field in listOf(Card::key, Card::cantonese, Card::simplified, Card::english)) {
            assertEquals(field.name, emptyMap<String, Int>(), cards.groupingBy(field).eachCount().filterValues { it > 1 })
        }
    }

    @Test
    fun everyCardHasItsRecording() {
        val clips = File("../app/src/main/assets/${Clip.ASSET}").useLines { Clip.parse(it) }
        assertEquals(cards.map { it.key }, clips.map { "deck-${it.id}" })
        assertTrue(clips.all { it.size in 5_000..200_000 && it.first in 0..<it.last && it.steps in -9..9 })
    }
}
