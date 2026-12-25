package dev.canto

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadTest {
    private val cards = listOf("a", "b", "c").map { Card(it, it, it, it, it, it, "") }
    private var settings = Settings()

    /** Every side waits in here until the test has listened to it. */
    private val sides = Channel<String>()
    private suspend fun hear(count: Int) = List(count) { withTimeout(5_000) { sides.receive() } }.joinToString(" ")

    private fun drive(heard: Boolean = true, test: suspend (Road) -> Unit) = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        test(Road(scope, { settings }, { card, lang, _ -> sides.send("${card.key}${lang.name[0]}"); heard }, betweenLanguages = 0, betweenCards = 0))
        scope.cancel()
    }

    @Test
    fun playsBothSidesCantoneseFirstAndStartsOver() = drive { road ->
        road.start(cards)
        assertEquals("aC aM bC bM cC cM aC", hear(7))
    }

    @Test
    fun playsWhatIsChosenInTheChosenOrder() = drive { road ->
        settings = Settings(roadFirst = Lang.Mandarin)
        road.start(cards)
        assertEquals("aM aC bM", hear(3))
        // The other side of this card still comes, then the change counts.
        settings = Settings(roadPlays = setOf(Lang.Mandarin))
        assertEquals("bC cM aM", hear(3))
        settings = Settings(roadPlays = setOf(Lang.Cantonese), roadFirst = Lang.Mandarin)
        assertEquals("bC cC aC", hear(3))
    }

    @Test
    fun skipsPausesAndGoesBack() = drive { road ->
        road.start(cards)
        assertEquals("aC", hear(1))
        road.next()
        assertEquals("bC", hear(1))
        road.pause()
        assertFalse(road.state.value.playing)
        road.next()
        assertEquals(RoadState(cards[2]), road.state.value)
        road.next()
        road.previous()
        road.play()
        assertEquals("cC cM", hear(2))
        road.stop()
        assertEquals(RoadState(), road.state.value)
        road.play()
        assertEquals(RoadState(), road.state.value)
    }

    @Test
    fun givesUpWhenNothingCanBeHeard() = drive(heard = false) { road ->
        road.start(cards)
        hear(6)
        val end = withTimeout(5_000) { road.state.first { !it.playing } }
        assertTrue(end.silent)
        assertEquals(cards[2], end.card)
    }
}
