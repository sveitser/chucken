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

    private val _study = MutableStateFlow(StudyState())
    val study: StateFlow<StudyState> = _study

    private val frequency by lazy { Frequency.load(app) }
    private val _stats = MutableStateFlow<Stats?>(null)
    /** As of the last [refreshStats]. */
    val stats: StateFlow<Stats?> = _stats

    val backupFile: StateFlow<BackupFile?> = store.backupFile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** What the backup file holds, to skip writing the same again. */
    private var backedUp: String? = null

    /** What [undo] takes back: a grade, or the card's [removal] from the deck. */
    private data class Step(val session: Session, val key: String, val previous: Review?, val revealed: Boolean = true, val removal: Boolean = false)

    private val history = ArrayDeque<Step>()
    private val writes = Mutex()
    /** When the card on screen came up, or the app came back. */
    private var shownAt = SystemClock.elapsedRealtime()
    private var revealedAt = shownAt
    private var plays = 0

    private fun startLook() {
        shownAt = SystemClock.elapsedRealtime()
        revealedAt = shownAt
        plays = 0
    }

    init {
        viewModelScope.launch {
            // Before there are cards to answer.
            if (!store.isUpgraded()) replace { it.upgraded() }
            deck.value = withContext(Dispatchers.IO) { Deck.load(app) }
        }
        viewModelScope.launch {
            store.settings.map { it.engine }.distinctUntilChanged().collect(speaker::start)
        }
        viewModelScope.launch {
            combine(allCards, store.settings.map { Triple(it.front, it.newPerDay, it.topic) }.distinctUntilChanged(), ::Pair)
                .collect { (cards, _) -> if (cards.isNotEmpty()) rebuild(cards) }
        }
    }

    private suspend fun rebuild(cards: List<Card> = allCards.value) {
        val settings = store.settings.first()
        val (reviews, removed) = writes.withLock { dao.reviews(settings.front) to store.removed.first() }
        val day = studyDay()
        val session = Session.build(cards.filter { it.key !in removed }, reviews, settings, day, store.allowed(settings.front, day))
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
            moreNew = hasMoreNew(session, settings, removed),
        )
    }

    private fun hasMoreNew(session: Session, settings: Settings, removed: Set<String>): Boolean {
        val queued = session.queue.mapTo(HashSet()) { it.key }
        return allCards.value.any { settings.studies(it) && it.key !in session.reviews && it.key !in queued && it.key !in removed }
    }

    /** The app may sit in memory for days: pick up a new day and newly installed voices. */
    fun onResume() {
        startLook()
        speaker.refreshVoices()
        if (_study.value.session?.let { it.day != studyDay() } == true) viewModelScope.launch { rebuild() }
    }

    fun onPause() = speaker.stop()

    /** The study screen opens, perhaps back on a card left earlier. */
    fun startStudy() {
        startLook()
        val state = _study.value
        if (!state.revealed && !state.asking) state.session?.let { autoSpeak(it.front) }
    }

    fun reveal() {
        val state = _study.value
        val session = state.session ?: return
        if (state.revealed || session.current == null) return
        _study.value = state.copy(revealed = true)
        revealedAt = SystemClock.elapsedRealtime()
        autoSpeak(if (session.front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese)
    }

    fun grade(knew: Boolean) {
        val state = _study.value
        val session = state.session ?: return
        if (!state.revealed || state.asking || session.current == null) return
        val review = session.grade(knew)
        history.addLast(Step(session, review.cardKey, session.reviews[review.cardKey]))
        val next = session.after(review, knew)
        val asking = settings.value?.mixTones == true && ++sinceTone >= TonePractice.EVERY
        _study.value = state.copy(session = next, revealed = false, canUndo = true, asking = asking)
        val answer = Answer(
            at = System.currentTimeMillis(), day = session.day, cardKey = review.cardKey, front = session.front, knew = knew,
            revealMillis = (revealedAt - shownAt).coerceAtLeast(0), totalMillis = SystemClock.elapsedRealtime() - shownAt, plays = plays,
        )
        startLook()
        write {
            dao.save(review)
            dao.log(answer)
        }
        if (asking) startTones() else if (next.current == null) speaker.stop() else autoSpeak(next.front)
    }

    fun undo() {
        if (_study.value.asking) return
        val step = history.removeLastOrNull() ?: return
        _study.value = _study.value.copy(session = step.session, revealed = step.revealed, canUndo = history.isNotEmpty())
        speaker.stop()
        startLook()
        write {
            if (step.removal) {
                store.setRemoved(step.key, false)
                return@write
            }
            if (step.previous != null) dao.save(step.previous) else dao.forget(step.key, step.session.front)
            dao.undoLast(step.key, step.session.front)
        }
    }

    /** Takes the card on screen out of the deck for good. Its progress is kept, in case it is put back. */
    fun remove() {
        val state = _study.value
        val session = state.session ?: return
        val card = session.current ?: return
        history.addLast(Step(session, card.key, session.reviews[card.key], state.revealed, removal = true))
        val next = session.removed()
        _study.value = state.copy(session = next, revealed = false, canUndo = true)
        speaker.stop()
        startLook()
        write { store.setRemoved(card.key, true) }
        if (next.current != null) autoSpeak(next.front)
    }

    /** The question on screen, on its own page or while studying. Null when there is none. */
    private val _tones = MutableStateFlow<TonePractice?>(null)
    val tones: StateFlow<TonePractice?> = _tones
    private var toneJob: Job? = null
    /** Cards graded since the last question. */
    private var sinceTone = 0

    fun startTones() {
        speaker.stop()
        sinceTone = 0
        toneJob?.cancel()
        toneJob = viewModelScope.launch {
            val reviews = writes.withLock { dao.reviews() }
            val settings = store.settings.first()
            val cards = allCards.first { it.isNotEmpty() }.filter { it.key !in removed.value }
            showTone(withContext(Dispatchers.Default) { TonePractice.start(cards, reviews, settings, studyDay()) })
        }
    }

    private fun showTone(practice: TonePractice) {
        val question = practice.question
        // No card has anything to ask, so studying goes on.
        if (question == null) return endAsking()
        _tones.value = practice
        startLook()
        if (settings.value?.autoSpeak == true) speak(question.card, Lang.Cantonese)
    }

    /** Grades the chosen tone, shows the result for a moment, and goes on. */
    fun pickTone(tone: Int) {
        val practice = _tones.value ?: return
        if (practice.picked != null) return
        val result = practice.pick(tone)
        val review = result.review ?: return
        _tones.value = result
        val millis = SystemClock.elapsedRealtime() - shownAt
        val answer = Answer(
            at = System.currentTimeMillis(), day = review.lastDay, cardKey = review.cardKey, front = review.front, knew = result.knew,
            revealMillis = millis, totalMillis = millis, plays = plays,
        )
        write {
            dao.save(review)
            dao.log(answer)
        }
        toneJob = viewModelScope.launch {
            delay((settings.value ?: Settings()).toneMillis)
            if (_study.value.asking) endAsking() else showTone(result.next())
        }
    }

    private fun endAsking() {
        if (!_study.value.asking) return
        _tones.value = null
        _study.value = _study.value.copy(asking = false)
        startLook()
        val session = _study.value.session
        if (session?.current == null) speaker.stop() else autoSpeak(session.front)
    }

    /** The page with the question is left. */
    fun stopTones() {
        toneJob?.cancel()
        if (_tones.value != null) speaker.stop()
        _tones.value = null
        _study.value = _study.value.copy(asking = false)
    }

    val road = (app as CantoApp).road
    private var roadStart: Job? = null

    fun stopRoad() {
        roadStart?.cancel()
        road.stop()
    }

    /** Cards you have met come first, mixed, then the new ones in their order. */
    fun startRoad() {
        speaker.stop()
        roadStart = viewModelScope.launch {
            val met = writes.withLock { dao.reviews() }.mapTo(HashSet()) { it.cardKey }
            val settings = store.settings.first()
            road.start(roadOrder(allCards.first { it.isNotEmpty() }.filter { settings.studies(it) && it.key !in removed.value }, met))
            if (road.state.value.card != null) getApplication<Application>().run { startForegroundService(Intent(this, RoadService::class.java)) }
        }
    }

    fun putBack(card: Card) {
        viewModelScope.launch {
            writes.withLock { store.setRemoved(card.key, false) }
            rebuild()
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
        val settings = settings.value ?: return
        if (settings.autoSpeak && settings.speaks(lang)) speak(card, lang)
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

    /** Someone tapped to hear it, as opposed to the card speaking by itself. */
    fun play(card: Card, lang: Lang) {
        plays++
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
        val all = replace { it.merged(backup) }
        _study.value = StudyState()
        rebuild(all.cards.sortedByDescending { it.id }.map { it.toCard() } + deck.filterNotNull().first())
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
            store.report(card.key) { old ->
                val problem = old ?: Problem(source)
                when {
                    part in problem.parts -> problem.copy(parts = problem.parts - part)
                    // The voice that is wrong is the one just heard, not the one from when the card was reported.
                    part.field == Field.Voice -> Problem(source, problem.parts + part)
                    else -> problem.copy(parts = problem.parts + part)
                }
            }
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

    companion object {
        const val MORE = 10
    }
}
