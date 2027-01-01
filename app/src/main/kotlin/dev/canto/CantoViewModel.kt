package dev.canto

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class StudyState(
    val session: Session? = null,
    val revealed: Boolean = false,
    val canUndo: Boolean = false,
    /** New cards still unseen, so "learn more" makes sense. */
    val moreNew: Boolean = false,
    /** A question about a tone comes before the next card. */
    val asking: Boolean = false,
    /** What of the card does not show, null if everything does. */
    val faded: Faded? = null,
    /** In how many days the card comes back if you know it. */
    val wait: Int = 1,
    /** In how many days there is something to review again. */
    val nextReview: Int? = null,
)

class CantoViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as CantoApp).database.dao()
    private val progress = (app as CantoApp).progress
    val sync = (app as CantoApp).sync
    private val store = SettingsStore(app)
    private val speaker = Speaker(app)
    val recordings = (app as CantoApp).recordings

    /** Null until the stored settings have been read, so nothing flashes in the wrong theme. */
    val settings: StateFlow<Settings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val speech = speaker.state

    val problems: StateFlow<Map<String, Problem>> = store.problems.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Cards taken out of the deck. They stay in [allCards], so that they can be put back. */
    val removed: StateFlow<Set<String>> = store.removed.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** The card and voice last played, to say in a report which of a card's voices was wrong. */
    private var heard: Pair<String, Source>? = null

    private val deck = MutableStateFlow<List<Card>?>(null)
    val userCards: StateFlow<List<UserCard>> =
        dao.userCards().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Your own cards come first: you added them because you want them now. */
    val allCards: StateFlow<List<Card>> =
        combine(deck, dao.userCards()) { deck, own -> if (deck == null) emptyList() else own.map { it.toCard() } + deck }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The rules. Only [act] changes it. */
    private var studying = Study.empty()
    private val _study = MutableStateFlow(StudyState())
    val study: StateFlow<StudyState> = _study

    /** The question on screen, on its own page or while studying. Null when there is none. */
    private val _tones = MutableStateFlow<TonePractice?>(null)
    val tones: StateFlow<TonePractice?> = _tones
    private val _canLookBack = MutableStateFlow(false)
    val canLookBack: StateFlow<Boolean> = _canLookBack

    /** Prepares the next question, or waits for its time. */
    private var toneJob: Job? = null

    private val frequency by lazy { Frequency.load(app) }
    private val _stats = MutableStateFlow<Stats?>(null)
    /** As of the last [refreshStats]. */
    val stats: StateFlow<Stats?> = _stats

    val backupFile: StateFlow<BackupFile?> = store.backupFile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** What the backup file holds, to skip writing the same again. */
    private var backedUp: String? = null

    init {
        viewModelScope.launch { deck.value = withContext(Dispatchers.IO) { Deck.load(app) } }
        progress.onMerged = { all -> show(all.cards.asReversed(), all.reviews, all.answers, Stored(all.settings)) }
        viewModelScope.launch {
            store.settings.map { it.engine }.distinctUntilChanged().collect(speaker::start)
        }
        viewModelScope.launch { allCards.collect { if (it.isNotEmpty()) load() } }
        viewModelScope.launch { store.settings.distinctUntilChanged().collect { settings -> act { it.withSettings(settings, now()) } } }
    }

    private fun now() = Now(System.currentTimeMillis(), SystemClock.elapsedRealtime(), studyDay())

    /** Lets something happen to [studying], and does what follows from it. */
    private fun act(event: (Study) -> Outcome) {
        val outcome = event(studying)
        studying = outcome.study
        _study.value = studying.run { StudyState(session, revealed, canUndo, moreNew, asking, faded, wait ?: 1, nextReview) }
        _tones.value = studying.tones
        _canLookBack.value = studying.canLookBack
        outcome.write?.let(progress::keep)
        if (outcome.hush) speaker.stop()
        outcome.say?.let { speak(it.card, it.lang) }
        if (outcome.ask) startTones()
        outcome.wait?.let { millis ->
            toneJob = viewModelScope.launch {
                delay(millis)
                // In case the end of it never comes.
                if (outcome.say != null) withTimeoutOrNull(LONGEST) { speech.first { it.speaking == null } }
                act { it.next(now()) }
            }
        }
    }

    private fun show(own: List<UserCard>, reviews: List<Review>, answers: List<Answer>, stored: Stored) {
        val deck = deck.value ?: return
        act { it.load(own.map(UserCard::toCard) + deck, reviews, answers, stored, now()) }
    }

    /** At the start, and when your own cards changed. */
    private suspend fun load() {
        while (true) {
            val at = progress.changes
            val (own, reviews, answers) = Triple(progress.cards(), progress.reviews(), progress.answers())
            val stored = store.stored.first()
            // [studying] knows of every change since the start, so what it gets has to have them all too.
            if (progress.changes == at) return show(own.asReversed(), reviews, answers, stored)
        }
    }

    /** Picks up a new day and newly installed voices. */
    fun onResume() {
        speaker.refreshVoices()
        act { it.resume(now()) }
    }

    fun onStart() = sync.onStart()

    fun onPause() = speaker.stop()

    fun startStudy() = act { it.start(now()) }

    fun reveal() = act { it.reveal(now()) }

    fun grade(knew: Boolean) = act { it.grade(knew, now()) }

    fun undo() = act { it.undo(now()) }

    fun remove() = act { it.remove(now()) }

    fun putBack(card: Card) = act { it.setRemoved(card.key, false, now()) }

    fun learnMore() {
        act { it.learnMore(now()) }
        startStudy()
    }

    fun startTones() {
        toneJob?.cancel()
        toneJob = viewModelScope.launch {
            val study = loaded()
            val practice = withContext(Dispatchers.Default) { study.practice(now(), recordings.snippets.fine(store.problems.first())) }
            act { it.ask(practice, now()) }
        }
    }

    fun metVoice() = act { it.met(now()) }

    fun pickTone(tone: Int) = act { it.pickTone(tone, now()) }

    /** The tone answered before stays on screen until [lookOn]. */
    fun lookBack() {
        toneJob?.cancel()
        act { it.lookBack(now()) }
    }

    fun lookOn() = act { it.lookOn(now()) }

    /** Reports [question] as wrong, or as fine after all. A sound does not come again then. */
    fun flag(question: ToneQuestion) {
        val source = if (question.heard != null) Source.Person else heardOn(question.card)
        viewModelScope.launch { store.report(question.card.key) { question.flag(it, source) } }
        if (question.heard != null && !question.isFlagged(problems.value)) act { it.leaveOut(question) }
    }

    fun stopTones() {
        toneJob?.cancel()
        act { it.stopTones() }
    }

    private suspend fun loaded(): Study {
        _study.first { it.session != null }
        return studying
    }

    val road = (app as CantoApp).road
    private var roadStart: Job? = null

    fun stopRoad() {
        roadStart?.cancel()
        road.stop()
    }

    fun startRoad() {
        speaker.stop()
        roadStart = viewModelScope.launch {
            road.start(loaded().road())
            if (road.state.value.card != null) getApplication<Application>().run { startForegroundService(Intent(this, RoadService::class.java)) }
        }
    }

    fun speak(card: Card, lang: Lang) {
        val settings = recordings.settings(card, settings.value ?: Settings())
        if (lang == Lang.Cantonese) heard = card.key to source(card, settings)
        speaker.speak(
            card.spoken(lang),
            lang,
            settings,
            recording = if (lang == Lang.Cantonese) recordings.sound(card) else null,
        )
    }

    private val dictionary by lazy { Dictionary.load(app, frequency) }

    suspend fun words(card: Card): List<Word> = withContext(Dispatchers.Default) { dictionary.words(card) }

    fun say(word: Word) = speaker.speak(Romanization.spoken(word.text, word.reading), Lang.Cantonese, settings.value ?: Settings())

    /** Someone tapped to hear it. */
    fun play(card: Card, lang: Lang) {
        act { it.played() }
        speak(card, lang)
    }

    private fun source(card: Card, settings: Settings) =
        if (settings.recordings && recordings.file(card) != null) Source.Person else Source.Phone

    /** Keeps [uri] up to date from now on. */
    fun chooseBackupFile(uri: Uri) {
        viewModelScope.launch {
            val both = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            // Without this the permission ends with the app's process. Not every provider offers it.
            runCatching { getApplication<Application>().contentResolver.takePersistableUriPermission(uri, both) }
            store.setBackupFile(BackupFile(uri.toString(), 0, failed = false))
            backedUp = null
            backUp()
        }
    }

    fun stopBackup() {
        viewModelScope.launch { store.setBackupFile(null) }
    }

    /** Runs when the app is left. It outlives the screen, so that closing the app does not cut the file short. */
    fun onStop() {
        sync.onStop()
        (getApplication<Application>() as CantoApp).scope.launch { backUp() }
    }

    private suspend fun backUp() {
        val file = store.backupFile.first() ?: return
        val json = progress.read().toJson()
        if (json == backedUp && !file.failed) return
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(Uri.parse(file.uri), "wt")!!.use { it.write(json.toByteArray()) }
            }.onFailure { Log.w("Canto", "Backup failed", it) }.isSuccess
        }
        if (saved) backedUp = json
        store.setBackupFile(if (saved) BackupFile(file.uri, System.currentTimeMillis(), false) else file.copy(failed = true))
    }

    /** The backup in [uri], or null if it is not one. */
    suspend fun readBackup(uri: Uri): Backup? = withContext(Dispatchers.IO) {
        runCatching { Backup.parse(getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }) }
            .onFailure { Log.w("Canto", "Cannot read backup", it) }.getOrNull()
    }

    /** Adds [backup] to what is here. */
    suspend fun merge(backup: Backup) = progress.merge(backup)

    suspend fun refreshStats() = withContext(Dispatchers.Default) {
        val (reviews, answers) = progress.reviews() to progress.answers()
        val cards = allCards.first { it.isNotEmpty() }
        _stats.value = Stats.of(cards, reviews, answers, frequency, studyDay(), (settings.value ?: Settings()).soundAfter, recordings.allSnippets)
    }

    private fun heardOn(card: Card) =
        heard?.takeIf { it.first == card.key }?.second ?: source(card, settings.value ?: Settings())

    /** Reports [card], keeping what an earlier report says. */
    fun report(card: Card) {
        val source = heardOn(card)
        viewModelScope.launch { store.report(card.key) { it ?: Problem(source) } }
    }

    /** Marks a part of a reported card as wrong, or as fine after all. */
    fun mark(card: Card, part: Part) {
        val source = heardOn(card)
        viewModelScope.launch {
            store.report(card.key) { (it ?: Problem(source)).mark(part, source) }
        }
    }

    fun takeBackReport(card: Card) {
        viewModelScope.launch { store.report(card.key) { null } }
    }

    fun clearProblems() {
        viewModelScope.launch { store.clearProblems() }
    }

    fun exportProblems(): String {
        val app = getApplication<Application>()
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
        return Problems.export(problems.value, allCards.value + recordings.allSnippets.map { it.phrase }, version)
    }

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.update(change) }
    }

    fun chooseVoice(lang: Lang, voice: VoiceOption) {
        update { it.withVoice(lang, voice.name) }
        speaker.speak(Speaker.sample(lang), lang, (settings.value ?: Settings()).withVoice(lang, voice.name))
    }

    fun save(card: UserCard) = progress.save(card)

    fun delete(card: UserCard) = progress.delete(card)

    override fun onCleared() {
        progress.onMerged = {}
        speaker.shutdown()
    }

    private companion object {
        /** So many milliseconds a phrase takes at most, at the lowest speed. */
        const val LONGEST = 10_000L
    }
}
