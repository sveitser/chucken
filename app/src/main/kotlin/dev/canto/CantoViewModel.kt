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
import kotlinx.coroutines.flow.filterNotNull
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
    /** A question about a tone comes before the next card. */
    val asking: Boolean = false,
)

class CantoViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as CantoApp).database.dao()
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

    /** Prepares the next question, or waits for its time. */
    private var toneJob: Job? = null

    private val frequency by lazy { Frequency.load(app) }
    private val _stats = MutableStateFlow<Stats?>(null)
    /** As of the last [refreshStats]. */
    val stats: StateFlow<Stats?> = _stats

    val backupFile: StateFlow<BackupFile?> = store.backupFile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** What the backup file holds, to skip writing the same again. */
    private var backedUp: String? = null

    private val writes = Mutex()

    init {
        viewModelScope.launch {
            // Before there are cards to answer.
            if (!store.isUpgraded()) replace { it.upgraded() }
            deck.value = withContext(Dispatchers.IO) { Deck.load(app) }
        }
        viewModelScope.launch {
            store.settings.map { it.engine }.distinctUntilChanged().collect(speaker::start)
        }
        viewModelScope.launch { allCards.collect { if (it.isNotEmpty()) load(it) } }
        viewModelScope.launch { store.settings.distinctUntilChanged().collect { settings -> act { it.withSettings(settings, now()) } } }
    }

    private fun now() = Now(System.currentTimeMillis(), SystemClock.elapsedRealtime(), studyDay())

    /** Lets something happen to [studying], and does what follows from it. */
    private fun act(event: (Study) -> Outcome) {
        val outcome = event(studying)
        studying = outcome.study
        _study.value = studying.run { StudyState(session, revealed, canUndo, moreNew, asking) }
        _tones.value = studying.tones
        outcome.write?.let { write { keep(it) } }
        if (outcome.hush) speaker.stop()
        outcome.say?.let { speak(it.card, it.lang) }
        if (outcome.ask) startTones()
        outcome.wait?.let { millis ->
            toneJob = viewModelScope.launch {
                delay(millis)
                act { it.next(now()) }
            }
        }
    }

    private suspend fun keep(write: Write) = when (write) {
        is Write.Graded -> {
            dao.save(write.review)
            dao.log(write.answer)
        }
        is Write.TakenBack -> {
            val previous = write.previous
            if (previous != null) dao.save(previous) else dao.forget(write.key, write.front)
            dao.undoLast(write.key, write.front)
        }
        is Write.Removal -> store.setRemoved(write.key, write.removed)
        is Write.Allowed -> store.allow(write.front, write.day, write.total)
    }

    /** What is stored is read only once, as [studying] knows of every change since. */
    private suspend fun load(cards: List<Card>) {
        val reviews = if (studying.session == null) writes.withLock { dao.reviews() } else emptyList()
        val stored = store.stored.first()
        act { if (it.session == null) it.load(cards, reviews, stored, now()) else it.withCards(cards, now()) }
    }

    /** Picks up a new day and newly installed voices. */
    fun onResume() {
        speaker.refreshVoices()
        act { it.resume(now()) }
    }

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
            val practice = withContext(Dispatchers.Default) { study.practice(now()) }
            act { it.ask(practice, now()) }
        }
    }

    fun pickTone(tone: Int) = act { it.pickTone(tone, now()) }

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

    /** Keeps writes in the order they were made. */
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { writes.withLock { block() } }
    }

    fun speak(card: Card, lang: Lang) {
        val settings = settings.value ?: Settings()
        if (lang == Lang.Cantonese) heard = card.key to source(card, settings)
        speaker.speak(
            card.spoken(lang),
            lang,
            settings,
            recording = if (lang == Lang.Cantonese) recordings.file(card) else null,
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
        (getApplication<Application>() as CantoApp).scope.launch { backUp() }
    }

    private suspend fun backUp() {
        val file = store.backupFile.first() ?: return
        val json = writes.withLock { everything() }.toJson()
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

    private suspend fun everything() = Backup(dao.reviews(), dao.allUserCards(), dao.answers(), store.export())

    /** Cut short, it can be done again: until the last step, nothing says that it was done. */
    private suspend fun replace(change: (Backup) -> Backup): Backup = writes.withLock {
        val old = everything()
        val new = withContext(Dispatchers.Default) { change(old) }
        dao.replaceAll(new)
        store.change(old.settings, new.settings)
        new
    }

    /** Adds [backup] to what is here. */
    suspend fun merge(backup: Backup) {
        speaker.stop()
        act { it.forget() }
        val all = replace { it.merged(backup) }
        load(all.cards.sortedByDescending { it.id }.map { it.toCard() } + deck.filterNotNull().first())
    }

    suspend fun refreshStats() = withContext(Dispatchers.Default) {
        val (reviews, answers) = writes.withLock { dao.reviews() to dao.answers() }
        val cards = allCards.first { it.isNotEmpty() }
        _stats.value = Stats.of(cards, reviews, answers, frequency, studyDay())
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
        return Problems.export(problems.value, allCards.value, version)
    }

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.update(change) }
    }

    fun chooseVoice(lang: Lang, voice: VoiceOption) {
        update { it.withVoice(lang, voice.name) }
        speaker.speak(Speaker.sample(lang), lang, (settings.value ?: Settings()).withVoice(lang, voice.name))
    }

    fun save(card: UserCard) {
        // The time is a number that no card had before, here or on another device.
        val numbered = if (card.id == 0L) card.copy(id = System.currentTimeMillis()) else card
        write {
            store.touch(numbered.key)
            dao.save(numbered)
        }
    }

    fun delete(card: UserCard) = write {
        store.touch(card.key)
        dao.delete(card)
        dao.forget(card.key)
    }

    override fun onCleared() = speaker.shutdown()
}
