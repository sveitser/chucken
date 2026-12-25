package dev.canto

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RoadState(
    /** Null when it is off. */
    val card: Card? = null,
    val playing: Boolean = false,
    val speaking: Lang? = null,
    /** It paused by itself, as nothing could be played. */
    val silent: Boolean = false,
)

/** Plays one card after another without a hand on the phone. [RoadService] keeps it going while the screen is off. */
class Road(
    private val scope: CoroutineScope,
    private val settings: suspend () -> Settings,
    /** Plays one side of a card to its end, and says whether anything was heard. */
    private val say: suspend (Card, Lang, Settings) -> Boolean,
    private val release: () -> Unit = {},
    /** Time to think between the languages, and between cards. */
    private val betweenLanguages: Long = 1_000,
    private val betweenCards: Long = 2_000,
) {
    private val _state = MutableStateFlow(RoadState())
    val state: StateFlow<RoadState> = _state.asStateFlow()

    private var cards = emptyList<Card>()
    private var at = 0
    private var job: Job? = null

    /** Goes through [cards] in this order, over and over. */
    fun start(cards: List<Card>) {
        if (cards.isEmpty()) return
        this.cards = cards
        at = 0
        play()
    }

    /** Plays the current card from its beginning. */
    fun play() {
        if (cards.isEmpty()) return
        job?.cancel()
        // Set at once, so that whoever asked sees it without waiting for the first sound.
        _state.value = RoadState(cards[at], playing = true)
        job = scope.launch { run() }
    }

    private suspend fun run() {
        var unheard = 0
        while (true) {
            val card = cards[at]
            _state.value = RoadState(card, playing = true)
            // Read for every card, so a change made on the way counts from the next one.
            val settings = settings()
            var heard = false
            settings.road.forEachIndexed { i, lang ->
                if (i > 0) delay(betweenLanguages)
                _state.value = RoadState(card, playing = true, speaking = lang)
                if (say(card, lang, settings)) heard = true
                _state.value = RoadState(card, playing = true)
            }
            unheard = if (heard) 0 else unheard + 1
            if (unheard == GIVE_UP_AFTER) {
                _state.value = RoadState(card, silent = true)
                return
            }
            delay(betweenCards)
            at = (at + 1) % cards.size
        }
    }

    fun pause() {
        job?.cancel()
        _state.value = RoadState(_state.value.card)
    }

    fun next() = go(1)
    fun previous() = go(-1)

    private fun go(by: Int) {
        if (cards.isEmpty()) return
        at = (at + by).mod(cards.size)
        if (_state.value.playing) play() else _state.value = RoadState(cards[at])
    }

    fun stop() {
        job?.cancel()
        cards = emptyList()
        _state.value = RoadState()
        release()
    }

    private companion object {
        /** One card without sound may be a card of your own with one side left empty. */
        const val GIVE_UP_AFTER = 3
    }
}
