package dev.canto

import kotlin.random.Random

/** The moment something happens. [at] is the clock and [ticks] only for how long things take, both in milliseconds. [day] is a [studyDay]. */
data class Now(val at: Long, val ticks: Long, val day: Long)

/** Something to store. */
sealed class Write {
    data class Graded(val review: Review, val answer: Answer) : Write()
    /** The answer to this card at [at] does not count. [previous] is the state before it, null if the card was new. */
    data class TakenBack(val key: String, val front: Lang, val at: Long, val previous: Review?) : Write()
    data class Removal(val key: String, val removed: Boolean) : Write()
    data class Allowed(val front: Lang, val day: Long, val total: Int) : Write()
}

/** Reads one side of a card aloud. */
data class Say(val card: Card, val lang: Lang)

/** What follows from an event. The app does the rest in this order. */
data class Outcome(
    val study: Study,
    val write: Write? = null,
    /** Stops what is being said. */
    val hush: Boolean = false,
    val say: Say? = null,
    /** Wants a [Study.practice] to [Study.ask] from. */
    val ask: Boolean = false,
    /** Wants [Study.next] after so many milliseconds, but not before what it says is over, and not if the page is left before. */
    val wait: Long? = null,
)

/**
 * Studying, the same in all three apps: cards, undoing, and tones on their own page or in between.
 * Immutable. Every event gives what it is afterwards and what the app has to do, which it does without knowing the rules.
 */
@ConsistentCopyVisibility
data class Study internal constructor(
    private val random: Random,
    private val cards: List<Card> = emptyList(),
    internal val reviews: Map<Slot, Review> = emptyMap(),
    /** Only for the removed cards and how many are allowed today. */
    private val stored: Stored = Stored(),
    private val settings: Settings = stored.settings,
    /** Null until [load]. */
    val session: Session? = null,
    val revealed: Boolean = false,
    /** New cards still unseen, so "learn more" makes sense. */
    val moreNew: Boolean = false,
    /** A question about a tone comes before the next card. */
    val asking: Boolean = false,
    /** The question on screen, on its own page or while [asking]. */
    val tones: TonePractice? = null,
    /** The question after it, chosen while the result shows. */
    private val following: TonePractice? = null,
    /** The last results on the page with tones, to look [back] at, so many steps. [aside] is what waits meanwhile. */
    private val told: List<TonePractice> = emptyList(),
    private val back: Int = 0,
    private val aside: TonePractice? = null,
    /** Another with every card shown, also when the same one comes again. */
    val turn: Int = 0,
    private val fading: Fading = Fading(settings.soundAfter),
    /** Decides what is hidden on the card on screen, anew with every [turn]. */
    private val seed: Int = 0,
    private val history: List<Step> = emptyList(),
    /** Cards graded since the last question. */
    private val sinceTone: Int = 0,
    /** When the card on screen came up, or the app came back. */
    private val shownAt: Long = 0,
    private val revealedAt: Long = 0,
    private val plays: Int = 0,
) {
    /** What [undo] takes back: the answer given at [at], or if null the current card's removal from the deck. */
    internal data class Step(val session: Session, val revealed: Boolean, val seed: Int, val at: Long?)

    /** There is an earlier tone to look at. While a result shows, it is that one, which then stays. */
    val canLookBack get() = tones != null && !asking && told.size > back

    val canUndo get() = history.isNotEmpty() && !asking

    /** What of the card on screen does not show. Null if everything does, whatever is answered. */
    val faded: Faded? get() = session?.takeIf { it.front == Lang.Cantonese }?.current?.let { fading.of(it, seed) }

    /** In how many days the card on screen comes back if you know it. */
    val wait: Int? get() {
        val session = session?.takeIf { it.current != null } ?: return null
        val review = session.grade(true)
        val fading = fading + Answer(at = Long.MAX_VALUE, day = session.day, cardKey = review.cardKey, front = review.front, knew = true, revealMillis = 0, totalMillis = 0, plays = 0)
        return (fading.due(review) - session.day).toInt()
    }

    /** In how many days there is something to review again. */
    val nextReview: Int? get() = session?.run { reviews.values.map(fading::due).filter { it > day }.minOrNull()?.let { (it - day).toInt() } }

    /** The cards that may be heard next, to fetch their recordings before. */
    val soon: List<Card> get() {
        val tones = aside ?: tones
        val question = if (tones?.picked == null) tones?.question else following?.question
        return if (question == null) session?.queue.orEmpty().take(2) else listOfNotNull(tones?.hello?.card, question.sound(settings), question.card.takeIf { question.heard != null })
    }

    // What there is to study

    /** What is stored: at first, or because another device's came to it. The card on screen stays, unless there is no need for it any more. */
    fun load(cards: List<Card>, reviews: List<Review>, answers: List<Answer>, stored: Stored, now: Now) = stored.settings.let { settings ->
        Outcome(copy(cards = cards, reviews = reviews.associateBy { it.slot }, stored = stored, settings = settings, fading = Fading(settings.soundAfter, answers)).rebuilt(now))
    }

    /** Before something else is loaded, so that nothing is kept. */
    fun forget() = Outcome(copy(session = null, revealed = false, asking = false, tones = null, following = null, told = emptyList(), back = 0, aside = null, history = emptyList()))

    /** Cards of your own came, went or changed. */
    fun withCards(cards: List<Card>, now: Now): Outcome {
        val own = cards.mapTo(HashSet()) { it.key }
        return Outcome(copy(cards = cards, reviews = reviews.filterKeys { !UserCard.isKey(it.key) || it.key in own }).rebuilt(now))
    }

    fun withSettings(settings: Settings, now: Now): Outcome {
        val same = settings.front == this.settings.front && settings.newPerDay == this.settings.newPerDay && settings.topic == this.settings.topic &&
            settings.soundAfter == this.settings.soundAfter
        // The page with tones is open and starts again.
        val again = settings.drill != this.settings.drill && tones != null && !asking
        // To hear the difference.
        val replay = tones?.question?.takeIf { it.drill == Drill.Words && tones.picked == null && settings.wholeWord != this.settings.wholeWord && !again }
        return copy(settings = settings, fading = fading.copy(after = settings.soundAfter)).let {
            Outcome(if (same) it else it.rebuilt(now), hush = replay != null, say = replay?.let { question -> Say(question.sound(settings), Lang.Cantonese) }, ask = again)
        }
    }

    /** Takes any card out of the deck, or puts it back. */
    fun setRemoved(key: String, removed: Boolean, now: Now) =
        Outcome(copy(stored = stored.setRemoved(key, removed, now.at)).rebuilt(now), Write.Removal(key, removed))

    fun learnMore(now: Now): Outcome {
        val session = session ?: return Outcome(this)
        val total = Session.introduced(session.reviews.values, now.day) + MORE
        return Outcome(copy(stored = stored.allow(session.front, now.day, total)).rebuilt(now), Write.Allowed(session.front, now.day, total))
    }

    private val wanted get() = stored.removed.let { removed -> cards.filter { it.key !in removed } }

    private fun rebuilt(now: Now): Study {
        if (cards.isEmpty()) return this
        val cards = wanted
        val new = Session.build(cards, reviews.values.filter { it.front == settings.front }, settings, now.day, stored.allowed(settings.front, now.day), random, fading::due)
        // Adding a card or changing the daily amount should not swap the card on screen.
        val old = session?.takeIf { it.front == new.front && it.day == new.day }
        val kept = old?.current?.key?.let { key -> new.queue.find { it.key == key } }
        val queued = new.queue.mapTo(HashSet()) { it.key }
        val study = copy(
            session = new.copy(queue = if (kept == null) new.queue else listOf(kept) + (new.queue - kept), done = old?.done ?: 0),
            moreNew = cards.any { settings.studies(it) && it.key !in new.reviews && it.key !in queued },
            history = emptyList(),
        )
        return if (kept == null) study.turned(now) else study
    }

    // The card on screen

    private fun turned(now: Now, revealed: Boolean = false) = copy(turn = turn + 1, seed = random.nextInt(), revealed = revealed).looked(now)

    private fun looked(now: Now) = copy(shownAt = now.ticks, revealedAt = now.ticks, plays = 0)

    /** The card on screen speaks by itself, if wanted. */
    private fun auto(lang: Lang) = session?.current?.takeIf { !asking && settings.autoSpeak && settings.speaks(lang) }?.let { Say(it, lang) }

    /** The app may sit in memory for days. */
    fun resume(now: Now) = Outcome((if (session != null && session.day != now.day) rebuilt(now) else this).looked(now))

    /** The study screen opens, perhaps back on a card left earlier. */
    fun start(now: Now) = resume(now).study.let { Outcome(it, say = if (it.revealed || it.session == null) null else it.auto(it.session.front)) }

    fun reveal(now: Now): Outcome {
        if (session?.current == null || revealed || asking) return Outcome(this)
        return Outcome(copy(revealed = true, revealedAt = now.ticks), say = auto(if (session.front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese))
    }

    /** Someone tapped to hear it, as opposed to the card speaking by itself. */
    fun played() = Outcome(copy(plays = plays + 1))

    fun grade(knew: Boolean, now: Now): Outcome {
        if (session?.current == null || !revealed || asking) return Outcome(this)
        val review = session.grade(knew)
        val answer = answer(review, session.day, knew, revealedAt, now)
        val since = if (settings.mixTones) sinceTone + 1 else sinceTone
        val asking = since >= TonePractice.EVERY
        val next = copy(
            session = session.after(review, knew), reviews = reviews + (review.slot to review), history = history + Step(session, revealed, seed, now.at), fading = fading + answer,
            asking = asking, sinceTone = if (asking) 0 else since,
        ).turned(now)
        return Outcome(next, Write.Graded(review, answer), hush = true, say = next.auto(session.front), ask = asking)
    }

    private fun answer(review: Review, day: Long, knew: Boolean, revealedAt: Long, now: Now) = Answer(
        at = now.at, day = day, cardKey = review.cardKey, front = review.front, knew = knew,
        revealMillis = (revealedAt - shownAt).coerceAtLeast(0), totalMillis = (now.ticks - shownAt).coerceAtLeast(0), plays = plays,
    )

    /** Takes the card on screen out of the deck for good. Its progress is kept, in case it is put back. */
    fun remove(now: Now): Outcome {
        val card = session?.current?.takeIf { !asking } ?: return Outcome(this)
        val next = copy(
            session = session.removed(), stored = stored.setRemoved(card.key, true, now.at), history = history + Step(session, revealed, seed, at = null),
        ).turned(now)
        return Outcome(next, Write.Removal(card.key, true), hush = true, say = next.auto(session.front))
    }

    fun undo(now: Now): Outcome {
        if (!canUndo) return Outcome(this)
        val step = history.last()
        val slot = Slot(step.session.queue.first().key, step.session.front)
        val back = copy(session = step.session, history = history.dropLast(1)).turned(now, step.revealed).copy(seed = step.seed)
        if (step.at == null) return Outcome(back.copy(stored = stored.setRemoved(slot.key, false, now.at)), Write.Removal(slot.key, false), hush = true)
        val previous = step.session.reviews[slot.key]
        return Outcome(
            back.copy(reviews = if (previous == null) reviews - slot else reviews + (slot to previous), fading = fading.without(slot.key, step.at)), Write.TakenBack(slot.key, slot.front, step.at, previous), hush = true,
        )
    }

    // Tones

    /** To [ask] from. Going through all cards takes a moment. [snippets] are those that can be played. */
    fun practice(now: Now, snippets: List<Snippet> = emptyList()) =
        if (settings.drill != Drill.Sentences && !asking) TonePractice.listen(snippets, settings.drill, reviews.values, now.day, random) else TonePractice.start(wanted, reviews.values, settings, now.day, random)

    fun ask(practice: TonePractice, now: Now): Outcome {
        val question = practice.question
        // No card has anything to ask, so studying goes on.
        if (question == null && asking) return goOn(now)
        // Without the sound there would be nothing to ask.
        val says = (practice.hello?.card ?: question?.sound(settings))?.takeIf { settings.autoSpeak || question?.heard != null }
        return Outcome(copy(tones = practice, following = null, back = 0, aside = null).looked(now), hush = true, say = says?.let { Say(it, Lang.Cantonese) })
    }

    /** You know the voice now, so the first question comes. */
    fun met(now: Now): Outcome = if (tones?.hello == null) Outcome(this) else ask(tones.copy(hello = null), now)

    /** Grades the chosen tone and shows the result for a moment. Only the first one counts, and none that cannot be chosen. */
    fun pickTone(tone: Int, now: Now): Outcome {
        val result = tones?.takeIf { it.picked == null }?.pick(tone)?.takeIf { it.picked != null } ?: return Outcome(this)
        val review = result.review!!
        return Outcome(
            copy(tones = result, following = if (asking) null else result.next(random), told = if (asking) told else (told + result).takeLast(LOOKS), reviews = reviews + (review.slot to review)),
            Write.Graded(review, answer(review, review.lastDay, result.knew, now.ticks, now).copy(revealMillis = -tone.toLong())), wait = settings.toneMillis,
            // Now that you know what it is, with what is said around it.
            say = result.question?.takeIf { it.heard != null }?.let { Say(it.card, Lang.Cantonese) },
        )
    }

    /** The result was there long enough: another question, or back to the cards. */
    fun next(now: Now): Outcome {
        if (tones?.picked == null || back > 0) return Outcome(this)
        return if (following == null) goOn(now) else ask(following, now)
    }

    /** Shows the tone answered before this one, with its result, until [lookOn]. The apps then no longer [wait][Outcome.wait]. */
    fun lookBack(now: Now): Outcome {
        val waits = aside ?: tones
        if (!canLookBack || waits == null) return Outcome(this)
        val result = told[told.lastIndex - back].copy(right = waits.right, total = waits.total, back = true)
        val heard = result.question?.takeIf { it.heard != null }
        return Outcome(copy(tones = result, aside = waits, back = back + 1).looked(now), hush = true, say = heard?.let { Say(it.sound(settings), Lang.Cantonese) })
    }

    /** Back to the question that was left for it, or the next one if that has its answer. */
    fun lookOn(now: Now): Outcome {
        val practice = copy(tones = aside ?: return Outcome(this), aside = null, back = 0)
        return if (aside.picked == null) practice.ask(aside, now) else practice.next(now)
    }

    /** The sound is no good, so it does not come again. */
    fun leaveOut(question: ToneQuestion) = Outcome(copy(tones = tones?.without(question), following = following?.without(question), aside = aside?.without(question)))

    private fun goOn(now: Now): Outcome {
        val study = copy(tones = null, following = null, asking = false).looked(now)
        return Outcome(study, hush = true, say = if (asking) study.session?.let { study.auto(it.front) } else null)
    }

    /** The page with the question is left. */
    fun stopTones() = Outcome(copy(tones = null, following = null, told = emptyList(), back = 0, aside = null, asking = false), hush = tones != null)

    /** What to play on the road. */
    fun road() = roadOrder(wanted.filter(settings::studies), reviews.keys.mapTo(HashSet()) { it.key }, random)

    companion object {
        /** So many results stay to look back at. */
        private const val LOOKS = 20

        /** So many new ones "learn more" gives. */
        const val MORE = 10

        /** Before anything is loaded. */
        fun empty(random: Random = Random.Default) = Study(random)
    }
}

/** Does it to what is stored. */
fun Backup.with(write: Write): Backup = when (write) {
    is Write.Graded -> copy(
        reviews = reviews.filter { it.slot != write.review.slot } + write.review, answers = answers + write.answer.copy(id = (answers.lastOrNull()?.id ?: 0) + 1),
    )
    is Write.TakenBack -> {
        val slot = Slot(write.key, write.front)
        copy(reviews = reviews.filter { it.slot != slot } + listOfNotNull(write.previous), answers = answers.map { if (it.slot == slot && it.at == write.at) it.copy(undone = true) else it })
    }
    is Write.Removal -> copy(settings = Stored(settings).setRemoved(write.key, write.removed).values)
    is Write.Allowed -> copy(settings = Stored(settings).allow(write.front, write.day, write.total).values)
}
