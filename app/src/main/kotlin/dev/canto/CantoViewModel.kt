package dev.canto

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class StudyState(
    val session: Session? = null,
    val revealed: Boolean = false,
    val canUndo: Boolean = false,
    /** New cards still unseen, so "learn more" makes sense. */
    val moreNew: Boolean = false,
)

class CantoViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as CantoApp).database.dao()
    private val store = SettingsStore(app)
    private val speaker = Speaker(app)

    /** Null until the stored settings have been read, so nothing flashes in the wrong theme. */
    val settings: StateFlow<Settings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val speech = speaker.state

    private val deck = MutableStateFlow<List<Card>?>(null)
    val userCards: StateFlow<List<UserCard>> =
        dao.userCards().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Your own cards come first: you added them because you want them now. */
    val allCards: StateFlow<List<Card>> =
        combine(deck, dao.userCards()) { deck, own -> if (deck == null) emptyList() else own.map { it.toCard() } + deck }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _study = MutableStateFlow(StudyState())
    val study: StateFlow<StudyState> = _study

    private data class Step(val session: Session, val key: String, val previous: Review?)

    private val history = ArrayDeque<Step>()
    private val writes = Mutex()
    private var started = false

    init {
        viewModelScope.launch {
            deck.value = withContext(Dispatchers.IO) { Deck.load(app) }
        }
        viewModelScope.launch {
            store.settings.map { it.engine }.distinctUntilChanged().collect(speaker::start)
        }
        viewModelScope.launch {
            combine(allCards, store.settings.map { Triple(it.front, it.newPerDay, it.kinds) }.distinctUntilChanged(), ::Pair)
                .collect { (cards, _) -> if (cards.isNotEmpty()) rebuild(cards) }
        }
    }

    private suspend fun rebuild(cards: List<Card> = allCards.value) {
        val settings = store.settings.first()
        val reviews = writes.withLock { dao.reviews(settings.front) }
        val day = studyDay()
        val session = Session.build(cards, reviews, settings, day, store.allowed(settings.front, day))
        // Adding a card or changing the daily amount should not swap the card on screen.
        val old = _study.value
        val current = old.session?.takeIf { it.front == session.front && it.day == session.day }?.current
        val kept = session.queue.find { it.key == current?.key }
        history.clear()
        _study.value = StudyState(
            session = session.copy(
                queue = if (kept == null) session.queue else listOf(kept) + (session.queue - kept),
                done = old.session?.takeIf { it.day == session.day && it.front == session.front }?.done ?: 0,
            ),
            revealed = kept != null && old.revealed,
            moreNew = hasMoreNew(session, settings),
        )
        if (!started) {
            started = true
            autoSpeak(session.front)
        }
    }

    private fun hasMoreNew(session: Session, settings: Settings): Boolean {
        val queued = session.queue.mapTo(HashSet()) { it.key }
        return Session.studied(allCards.value, settings.kinds).any { it.key !in session.reviews && it.key !in queued }
    }

    /** The app may sit in memory for days: pick up a new day and newly installed voices. */
    fun onResume() {
        speaker.refreshVoices()
        if (_study.value.session?.let { it.day != studyDay() } == true) viewModelScope.launch { rebuild() }
    }

    fun onPause() = speaker.stop()

    fun reveal() {
        val state = _study.value
        val session = state.session ?: return
        if (state.revealed || session.current == null) return
        _study.value = state.copy(revealed = true)
        autoSpeak(if (session.front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese)
    }

    fun grade(knew: Boolean) {
        val state = _study.value
        val session = state.session ?: return
        if (!state.revealed || session.current == null) return
        val review = session.grade(knew)
        history.addLast(Step(session, review.cardKey, session.reviews[review.cardKey]))
        val next = session.after(review, knew)
        _study.value = state.copy(session = next, revealed = false, canUndo = true)
        write { dao.save(review) }
        if (next.current == null) speaker.stop() else autoSpeak(next.front)
    }

    fun undo() {
        val step = history.removeLastOrNull() ?: return
        _study.value = _study.value.copy(session = step.session, revealed = true, canUndo = history.isNotEmpty())
        speaker.stop()
        write {
            if (step.previous != null) dao.save(step.previous) else dao.forget(step.key, step.session.front)
        }
    }

    fun learnMore() {
        viewModelScope.launch {
            val front = store.settings.first().front
            val day = studyDay()
            val met = Session.introduced(writes.withLock { dao.reviews(front) }, day)
            store.allow(front, day, met + MORE)
            rebuild()
            _study.value.session?.let { if (it.current != null) autoSpeak(it.front) }
        }
    }

    /** Keeps writes in the order they were made. */
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { writes.withLock { block() } }
    }

    private fun autoSpeak(lang: Lang) {
        val card = _study.value.session?.current ?: return
        if (settings.value?.autoSpeak == true) speak(card, lang)
    }

    /** A real person if there is one, unless [model] asks for the voice model. */
    fun speak(card: Card, lang: Lang, model: Boolean = false) = speaker.speak(
        if (lang == Lang.Cantonese) Romanization.spoken(card.cantonese, card.jyutping) else card.simplified,
        lang,
        settings.value ?: Settings(),
        recording = (card.person.takeUnless { model } ?: card.model).takeIf { lang == Lang.Cantonese },
    )

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.update(change) }
    }

    fun chooseVoice(lang: Lang, voice: VoiceOption) {
        update { it.withVoice(lang, voice.name) }
        speaker.speak(Speaker.sample(lang), lang, (settings.value ?: Settings()).withVoice(lang, voice.name))
    }

    fun save(card: UserCard) {
        viewModelScope.launch { dao.save(card) }
    }

    fun delete(card: UserCard) {
        viewModelScope.launch {
            dao.delete(card)
            writes.withLock { dao.forget(card.key) }
        }
    }

    override fun onCleared() = speaker.shutdown()

    companion object {
        const val MORE = 10
    }
}
