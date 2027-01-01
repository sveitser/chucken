package dev.canto.web

import dev.canto.Backup
import dev.canto.Card
import dev.canto.Clip
import dev.canto.Deck
import dev.canto.Dictionary
import dev.canto.Drill
import dev.canto.Faded
import dev.canto.Frequency
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.Now
import dev.canto.Outcome
import dev.canto.Road
import dev.canto.Settings
import dev.canto.Snippet
import dev.canto.Sounds
import dev.canto.Problems
import dev.canto.Source
import dev.canto.Stats
import dev.canto.ToneQuestion
import dev.canto.fine
import dev.canto.flag
import dev.canto.isFlagged
import dev.canto.Stored
import dev.canto.SyncStore
import dev.canto.Study
import dev.canto.Topic
import dev.canto.Word
import dev.canto.changesTo
import dev.canto.strings
import dev.canto.studyDay
import dev.canto.synced
import dev.canto.upgraded
import dev.canto.with
import kotlin.js.Date
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything behind the pages. What is yours stays in this browser, in the format of the apps' backup file. */
class Model private constructor(
    private val scope: CoroutineScope,
    private val shelf: Shelf,
    found: String?,
    private val deck: List<Card>,
    private val sounds: Sounds,
    private val frequency: Frequency,
    private val onChange: () -> Unit,
    onSpeaking: (Lang?) -> Unit,
) {
    private var saved = Backup(emptyList(), emptyList(), emptyList(), emptyMap()).upgraded()

    /** Your own cards come first. They are made in the apps. */
    private val cards get() = saved.cards.sortedByDescending { it.id }.map { it.toCard() } + deck
    /** The rules. Only [act] changes it. */
    private var study = Study.empty()
    private var toneEnd: Job? = null
    private val tabs = js("new BroadcastChannel('chucken')")

    var settings = Settings()
        private set
    val strings get() = settings.language.strings
    val session get() = study.session!!
    val revealed get() = study.revealed
    val moreNew get() = study.moreNew
    val canUndo get() = study.canUndo
    val tones get() = study.tones
    val wait get() = study.wait ?: 0
    val nextReview get() = study.nextReview
    /** Null if everything shows. It has to where nothing can be heard. */
    val faded: Faded? get() = study.faded?.takeIf { sound.canSay(Lang.Cantonese, session.current!!, settings) }

    val sound = Sound(scope, sounds, onSpeaking)
    val road = Road(scope, { settings }, { card, lang, settings -> sound.say(card, lang, settings) }, sound::stop)

    init {
        val backup = found?.let { text ->
            runCatching { Backup.parse(text) }.onFailure {
                console.error("Cannot read what is saved: ${it.message}")
                shelf.put("$SAVED-unread", text)
            }.getOrNull()
        }
        saved = backup?.upgraded() ?: saved.copy(settings = Stored().with(Settings(language = browserLanguage())).values)
        val stored = Stored(saved.settings)
        settings = stored.settings
        study = study.load(cards, saved.reviews, saved.answers, stored, now()).study
        tabs.onmessage = { scope.launch { meet() } }
        scope.launch {
            road.state.collect { state ->
                // The next one is fetched while this one plays.
                state.card?.let(sound::prepare)
                onChange()
            }
        }
    }

    private fun browserLanguage(): Interface {
        val tag = window.navigator.language
        return when {
            !tag.startsWith("zh") -> Interface.English
            listOf("Hant", "HK", "TW", "MO").any { it in tag } -> Interface.Traditional
            else -> Interface.Simplified
        }
    }

    private fun keep(new: Backup) {
        saved = new
        shelf.put(SAVED, new.toJson()).then({ tabs.postMessage("") }, { failure ->
            console.error("Cannot save", failure)
            window.alert(strings.notSaved)
        })
        sync.changed()
    }

    private suspend fun take(old: Backup, new: Backup): Boolean {
        if (saved !== old) return false
        keep(new)
        act { it.load(cards, new.reviews, new.answers, Stored(new.settings), now()) }
        return true
    }

    val sync = WebSync(scope, object : SyncStore {
        override suspend fun read() = saved
        override suspend fun take(old: Backup, new: Backup) = this@Model.take(old, new)
    }, shelf, onChange)

    /** Another tab has saved something, which would be lost with the next thing saved here. */
    private suspend fun meet() {
        do {
            val old = saved
            val new = old.synced(Backup.parse(shelf.get(SAVED) ?: return))
        } while (!old.changesTo(new).isEmpty && !take(old, new))
    }

    private fun now() = Now(at = Date.now().toLong(), ticks = window.performance.now().toLong(), day = today())

    /** Lets something happen to [study], and does what follows from it. */
    private fun act(event: (Study) -> Outcome) {
        val outcome = event(study)
        study = outcome.study
        outcome.write?.let { keep(saved.with(it)) }
        if (outcome.hush) sound.stop()
        onChange()
        val saying = outcome.say?.let { say(it.card, it.lang) }
        if (outcome.ask) startTones()
        outcome.wait?.let { millis ->
            toneEnd = scope.launch {
                delay(millis)
                saying?.join()
                look { it.next(now()) }
            }
        }
    }

    /** With another card or question on screen, whose recordings are fetched before they are needed. */
    private fun look(event: (Study) -> Outcome) {
        act(event)
        study.soon.forEach(sound::prepare)
    }

    fun change(change: (Settings) -> Settings) {
        settings = change(settings)
        keep(saved.copy(settings = Stored(saved.settings).with(settings).values))
        act { it.withSettings(settings, now()) }
    }

    fun startStudy() = look { it.start(now()) }

    fun reveal() = act { it.reveal(now()) }

    fun grade(knew: Boolean) = look { it.grade(knew, now()) }

    fun undo() = look { it.undo(now()) }

    fun learnMore() = act { it.learnMore(now()) }

    fun startTones() {
        toneEnd?.cancel()
        look { it.ask(it.practice(now(), sounds.snippets.fine(problems)), now()) }
    }

    fun metVoice() = look { it.met(now()) }

    fun pickTone(tone: Int) = look { it.pickTone(tone, now()) }

    val canLookBack get() = study.canLookBack

    /** The tone answered before stays on screen until [lookOn]. */
    fun lookBack() {
        toneEnd?.cancel()
        act { it.lookBack(now()) }
    }

    fun lookOn() = look { it.lookOn(now()) }

    val problems get() = Stored(saved.settings).problems

    /** Reports [question] as wrong, or as fine after all. A sound does not come again then. */
    fun flag(question: ToneQuestion) {
        val source = if (question.heard != null || sound.isRecorded(question.card, settings)) Source.Person else Source.Phone
        val key = question.card.key
        keep(saved.copy(settings = Stored(saved.settings).report(key, question.flag(problems[key], source)).values))
        if (question.heard != null && question.isFlagged(problems)) act { it.leaveOut(question) } else onChange()
    }

    fun clearProblems() {
        keep(saved.copy(settings = Stored(saved.settings).clearProblems().values))
        onChange()
    }

    fun exportProblems() = Problems.export(problems, cards + sounds.snippets.map { it.phrase }, "web")

    fun stopTones() {
        toneEnd?.cancel()
        act { it.stopTones() }
    }

    private fun say(card: Card, lang: Lang) = scope.launch { sound.say(card, lang, settings) }

    /** Someone asked to hear it. */
    fun play(card: Card, lang: Lang) {
        act { it.played() }
        say(card, lang)
    }

    // On the road

    fun startRoad() = road.start(study.road())

    /** The topics with their number of cards, null being all. */
    val topics: Map<Topic?, Int> by lazy { mapOf<Topic?, Int>(null to deck.size) + Topic.count(deck) }

    // Words and stats

    private val dictionary: Deferred<Dictionary> by lazy {
        scope.async { Dictionary(window.fetch("dictionary.txt").await().arrayBuffer().await().bytes(), frequency) }
    }

    suspend fun words(card: Card): List<Word> = dictionary.await().words(card)

    /** Which way to practise the page about tones shows. Null until chosen there. */
    var toneStatsOf: Drill? = null
        private set

    fun showToneStats(drill: Drill) {
        toneStatsOf = drill
        onChange()
    }

    fun stats() = Stats.of(cards, saved.reviews, saved.answers, frequency, today(), settings.soundAfter, sounds.snippets)

    companion object {
        private const val SAVED = "chucken"

        private fun today() = studyDay((Date.now() / 1000).toLong() - Date().getTimezoneOffset() * 60)

        suspend fun load(scope: CoroutineScope, onChange: () -> Unit, onSpeaking: (Lang?) -> Unit): Model = coroutineScope {
            val (deck, clips, voices, words, frequency) = listOf("deck", "sources", "voices", "words", "frequency")
                .map { async { window.fetch("$it.txt").await().text().await().lineSequence() } }.map { it.await() }
            val shelf = Shelf.open()
            // Up to 1.18 it was in localStorage, where it stays as it was.
            val saved = shelf.get(SAVED) ?: localStorage.getItem(SAVED)
            Model(scope, shelf, saved, Deck.parse(deck), Sounds(Clip.parse(clips), Snippet.parse(voices, words)), Frequency.parse(frequency.filter { it.isNotEmpty() }), onChange, onSpeaking)
        }
    }
}
