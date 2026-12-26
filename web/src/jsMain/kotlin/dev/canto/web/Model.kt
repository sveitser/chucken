package dev.canto.web

import dev.canto.Backup
import dev.canto.Card
import dev.canto.Clip
import dev.canto.Deck
import dev.canto.Dictionary
import dev.canto.Frequency
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.Now
import dev.canto.Outcome
import dev.canto.Road
import dev.canto.Settings
import dev.canto.Stats
import dev.canto.Stored
import dev.canto.Study
import dev.canto.Topic
import dev.canto.Word
import dev.canto.strings
import dev.canto.studyDay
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
    private val deck: List<Card>,
    clips: List<Clip>,
    private val frequency: Frequency,
    private val onChange: () -> Unit,
    onSpeaking: (Lang?) -> Unit,
) {
    private var saved = Backup(emptyList(), emptyList(), emptyList(), emptyMap())
    /** The rules. Only [act] changes it. */
    private var study = Study.empty()
    private var toneEnd: Job? = null

    var settings = Settings()
        private set
    val strings get() = settings.language.strings
    val session get() = study.session!!
    val revealed get() = study.revealed
    val moreNew get() = study.moreNew
    val canUndo get() = study.canUndo
    val tones get() = study.tones

    val sound = Sound(scope, clips, onSpeaking)
    val road = Road(scope, { settings }, { card, lang, settings -> sound.say(card, lang, settings) }, sound::stop)

    init {
        val found = localStorage.getItem(SAVED)?.let { text ->
            runCatching { Backup.parse(text) }.onFailure {
                console.error("Cannot read what is saved: ${it.message}")
                localStorage.setItem("$SAVED-unread", text)
            }.getOrNull()
        }
        saved = found ?: saved.copy(settings = Stored().with(Settings(language = browserLanguage())).values)
        val stored = Stored(saved.settings)
        settings = stored.settings
        study = study.load(deck, saved.reviews, stored, now()).study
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
        localStorage.setItem(SAVED, new.toJson())
    }

    private fun now() = Now(at = Date.now().toLong(), ticks = window.performance.now().toLong(), day = today())

    /** Lets something happen to [study], and does what follows from it. */
    private fun act(event: (Study) -> Outcome) {
        val outcome = event(study)
        study = outcome.study
        outcome.write?.let { keep(saved.with(it)) }
        if (outcome.hush) sound.stop()
        onChange()
        outcome.say?.let { say(it.card, it.lang) }
        if (outcome.ask) startTones()
        outcome.wait?.let { millis ->
            toneEnd = scope.launch {
                delay(millis)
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

    fun startTones() = look { it.ask(it.practice(now()), now()) }

    fun pickTone(tone: Int) = look { it.pickTone(tone, now()) }

    fun stopTones() {
        toneEnd?.cancel()
        act { it.stopTones() }
    }

    private fun say(card: Card, lang: Lang) {
        scope.launch { sound.say(card, lang, settings) }
    }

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

    fun stats() = Stats.of(deck, saved.reviews, saved.answers, frequency, today())

    companion object {
        private const val SAVED = "chucken"

        private fun today() = studyDay((Date.now() / 1000).toLong() - Date().getTimezoneOffset() * 60)

        suspend fun load(scope: CoroutineScope, onChange: () -> Unit, onSpeaking: (Lang?) -> Unit): Model = coroutineScope {
            val (deck, clips, frequency) = listOf("deck", "sources", "frequency")
                .map { async { window.fetch("$it.txt").await().text().await().lineSequence() } }.map { it.await() }
            Model(scope, Deck.parse(deck), Clip.parse(clips), Frequency.parse(frequency.filter { it.isNotEmpty() }), onChange, onSpeaking)
        }
    }
}
