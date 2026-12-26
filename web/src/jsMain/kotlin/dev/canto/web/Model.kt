package dev.canto.web

import dev.canto.Answer
import dev.canto.Backup
import dev.canto.Card
import dev.canto.Clip
import dev.canto.Deck
import dev.canto.Dictionary
import dev.canto.Frequency
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.Review
import dev.canto.Road
import dev.canto.Session
import dev.canto.Settings
import dev.canto.Stats
import dev.canto.Stored
import dev.canto.TonePractice
import dev.canto.Topic
import dev.canto.Word
import dev.canto.roadOrder
import dev.canto.strings
import dev.canto.studyDay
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
    private var stored = Stored()
    private val reviews = HashMap<Pair<String, Lang>, Review>()
    private val answers = ArrayList<Answer>()

    val settings get() = stored.settings
    val strings get() = settings.language.strings

    lateinit var session: Session
        private set
    var revealed = false
        private set
    /** New cards still unseen, so "learn more" makes sense. */
    var moreNew = false
        private set
    val canUndo get() = history.isNotEmpty()

    private class Step(val session: Session, val key: String, val previous: Review?)

    private val history = ArrayDeque<Step>()
    private var shownAt = Date.now()
    private var revealedAt = shownAt
    private var plays = 0

    val sound = Sound(scope, clips, onSpeaking)
    val road = Road(scope, { settings }, { card, lang, settings -> sound.say(card, lang, settings) }, sound::stop)

    init {
        val saved = localStorage.getItem(SAVED)?.let { text ->
            runCatching { Backup.parse(text) }.onFailure {
                console.error("Cannot read what is saved: ${it.message}")
                localStorage.setItem("$SAVED-unread", text)
            }.getOrNull()
        }
        if (saved != null) {
            saved.reviews.associateByTo(reviews) { it.cardKey to it.front }
            answers += saved.answers
            stored = Stored(saved.settings)
        } else {
            stored = stored.with(Settings(language = browserLanguage()))
        }
        rebuild()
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

    private fun save() = localStorage.setItem(SAVED, Backup(reviews.values.toList(), emptyList(), answers, stored.values).toJson())

    private fun rebuild() {
        val day = today()
        val front = settings.front
        session = Session.build(deck, reviews.values.filter { it.front == front }, settings, day, stored.allowed(front, day))
        val queued = session.queue.mapTo(HashSet()) { it.key }
        moreNew = deck.any { settings.studies(it) && it.key !in session.reviews && it.key !in queued }
        revealed = false
        history.clear()
    }

    fun change(change: (Settings) -> Settings) {
        val old = settings
        stored = stored.with(change(old))
        save()
        if (settings.front != old.front || settings.newPerDay != old.newPerDay || settings.topic != old.topic) rebuild()
        onChange()
    }

    // Study

    private fun startLook() {
        shownAt = Date.now()
        revealedAt = shownAt
        plays = 0
        session.queue.take(2).forEach(sound::prepare)
    }

    /** The page opens, perhaps back on a card left earlier, or on a new day. */
    fun startStudy() {
        if (session.day != today()) rebuild()
        startLook()
        if (!revealed) autoSpeak(session.front)
    }

    fun reveal() {
        if (revealed || tones != null || session.current == null) return
        revealed = true
        revealedAt = Date.now()
        onChange()
        autoSpeak(if (session.front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese)
    }

    fun grade(knew: Boolean) {
        if (!revealed) return
        val review = session.grade(knew)
        val key = review.cardKey to review.front
        history.addLast(Step(session, review.cardKey, reviews[key]))
        reviews[key] = review
        answers += Answer(
            id = answers.size + 1L, at = Date.now().toLong(), day = session.day, cardKey = review.cardKey, front = review.front, knew = knew,
            revealMillis = (revealedAt - shownAt).toLong(), totalMillis = (Date.now() - shownAt).toLong(), plays = plays,
        )
        save()
        session = session.after(review, knew)
        revealed = false
        sound.stop()
        if (settings.mixTones && ++sinceTone >= TonePractice.EVERY) return startTones(mixed = true)
        startLook()
        onChange()
        autoSpeak(session.front)
    }

    fun undo() {
        if (tones != null) return
        val step = history.removeLastOrNull() ?: return
        val key = step.key to step.session.front
        if (step.previous == null) reviews.remove(key) else reviews[key] = step.previous
        val last = answers.indexOfLast { it.cardKey == step.key && it.front == step.session.front && !it.undone }
        answers[last] = answers[last].copy(undone = true)
        save()
        session = step.session
        revealed = true
        sound.stop()
        startLook()
        onChange()
    }

    fun learnMore() {
        val day = today()
        val front = settings.front
        stored = stored.allow(front, day, Session.introduced(reviews.values.filter { it.front == front }, day) + MORE)
        save()
        rebuild()
        onChange()
    }

    private fun autoSpeak(lang: Lang) {
        val card = session.current ?: return
        if (settings.autoSpeak && settings.speaks(lang)) say(card, lang)
    }

    private fun say(card: Card, lang: Lang) {
        scope.launch { sound.say(card, lang, settings) }
    }

    /** Someone asked to hear it, as opposed to the card speaking by itself. */
    fun play(card: Card, lang: Lang) {
        plays++
        say(card, lang)
    }

    // Tones

    /** The question on screen, on its own page or while studying. Null when there is none. */
    var tones: TonePractice? = null
        private set
    /** It came up while studying, which goes on after it. */
    private var mixed = false
    private var toneEnd: Job? = null
    /** Cards graded since the last question. */
    private var sinceTone = 0

    fun startTones(mixed: Boolean = false) {
        this.mixed = mixed
        sinceTone = 0
        showTone(TonePractice.start(deck, reviews.values, settings, today()))
    }

    private fun showTone(practice: TonePractice) {
        val question = practice.question
        // No card has anything to ask, so studying goes on.
        if (question == null) return if (mixed) endMixed() else onChange()
        tones = practice
        startLook()
        onChange()
        if (settings.autoSpeak) say(question.card, Lang.Cantonese)
    }

    /** Grades the chosen tone, shows the result for a moment, and goes on. */
    fun pickTone(tone: Int) {
        val practice = tones?.takeIf { it.picked == null } ?: return
        val result = practice.pick(tone)
        val review = result.review ?: return
        tones = result
        reviews[review.cardKey to review.front] = review
        val millis = (Date.now() - shownAt).toLong()
        answers += Answer(
            id = answers.size + 1L, at = Date.now().toLong(), day = review.lastDay, cardKey = review.cardKey, front = review.front, knew = result.knew,
            revealMillis = millis, totalMillis = millis, plays = plays,
        )
        save()
        onChange()
        // Its recording is fetched while the result shows.
        val next = if (mixed) null else result.next().also { next -> next.question?.let { sound.prepare(it.card) } }
        toneEnd = scope.launch {
            delay(settings.toneMillis)
            if (next == null) endMixed() else showTone(next)
        }
    }

    private fun endMixed() {
        tones = null
        sound.stop()
        startLook()
        onChange()
        autoSpeak(session.front)
    }

    /** The page with the question is left. */
    fun stopTones() {
        toneEnd?.cancel()
        tones = null
    }

    // On the road

    fun startRoad() {
        val met = reviews.keys.mapTo(HashSet()) { it.first }
        road.start(roadOrder(deck.filter(settings::studies), met))
    }

    /** The topics with their number of cards, null being all. */
    val topics: Map<Topic?, Int> by lazy { mapOf<Topic?, Int>(null to deck.size) + Topic.count(deck) }

    // Words and stats

    private val dictionary: Deferred<Dictionary> by lazy {
        scope.async { Dictionary(window.fetch("dictionary.txt").await().arrayBuffer().await().bytes(), frequency) }
    }

    suspend fun words(card: Card): List<Word> = dictionary.await().words(card)

    fun stats() = Stats.of(deck, reviews.values.toList(), answers, frequency, today())

    companion object {
        const val MORE = 10
        private const val SAVED = "chucken"

        private fun today() = studyDay((Date.now() / 1000).toLong() - Date().getTimezoneOffset() * 60)

        suspend fun load(scope: CoroutineScope, onChange: () -> Unit, onSpeaking: (Lang?) -> Unit): Model = coroutineScope {
            val (deck, clips, frequency) = listOf("deck", "sources", "frequency")
                .map { async { window.fetch("$it.txt").await().text().await().lineSequence() } }.map { it.await() }
            Model(scope, Deck.parse(deck), Clip.parse(clips), Frequency.parse(frequency.filter { it.isNotEmpty() }), onChange, onSpeaking)
        }
    }
}
