import Foundation
import Observation

/// Today's cards, one at a time.
@MainActor @Observable final class Study {
    private(set) var session: Session?
    private(set) var revealed = false
    /// Changes with every card shown, also when the same one comes again.
    private(set) var turn = 0

    /// What ``undo()`` takes back: a grade, or the card's removal from the deck.
    private struct Step {
        let session: Session
        let revealed: Bool
        let removal: Bool
    }

    private var history: [Step] = []
    @ObservationIgnored private unowned let app: AppModel
    /// When the card on screen came up, or the app came back.
    @ObservationIgnored private var shownAt = ContinuousClock.now
    @ObservationIgnored private var revealedAt = ContinuousClock.now
    @ObservationIgnored private var plays: Int32 = 0

    /// Cards graded since the last question about a tone.
    @ObservationIgnored private var sinceTone: Int32 = 0

    static let more: Int32 = 10

    init(_ app: AppModel) { self.app = app }

    var card: Card? { session?.current }
    var canUndo: Bool { !history.isEmpty && !app.tones.mixed }

    /// New cards still unseen, so "learn more" makes sense.
    var moreNew: Bool {
        guard let session else { return false }
        let known = Set(session.reviews.keys).union(session.queue.map(\.key)).union(app.stored.removed)
        return app.cards.contains { app.settings.studies(card: $0) && !known.contains($0.key) }
    }

    func rebuild() {
        let (day, settings, removed) = (Day.today, app.settings, app.stored.removed)
        let reviews = app.write { try $0.reviews() }.filter { $0.front == settings.front }
        let new = Session.companion.build(
            cards: app.cards.filter { !removed.contains($0.key) }, reviews: reviews, settings: settings, day: day,
            allowed: app.stored.allowed(front: settings.front, day: day), random: KotlinRandom.Default.shared
        )
        // Adding a card or changing the daily amount should not swap the card on screen.
        let old = session.flatMap { $0.front == new.front && $0.day == new.day ? $0 : nil }
        let kept = new.queue.filter { $0.key == old?.current?.key }
        session = new.doCopy(
            day: new.day, front: new.front, queue: kept + new.queue.filter { $0.key != kept.first?.key }, reviews: new.reviews, done: old?.done ?? 0
        )
        history = []
        if kept.isEmpty { startTurn() }
    }

    /// Before a restored backup, so that nothing is kept.
    func forget() { session = nil }

    private func startTurn() {
        turn += 1
        revealed = false
        startLook()
    }

    private func startLook() {
        shownAt = .now
        revealedAt = shownAt
        plays = 0
    }

    func resume() {
        startLook()
        if session?.day != Day.today { rebuild() }
    }

    /// The study screen opens, perhaps back on a card left earlier.
    func start() {
        startLook()
        if !revealed { autoSpeak(app.settings.front) }
    }

    func reveal() {
        guard card != nil, !revealed, !app.tones.mixed else { return }
        revealed = true
        revealedAt = .now
        autoSpeak(app.settings.front.other)
    }

    func grade(_ knew: Bool) {
        guard let session, session.current != nil, revealed else { return }
        let review = session.grade(knew: knew)
        let at = Int64(Date.now.timeIntervalSince1970 * 1000)
        let answer = Answer(
            // The time is as good a number as any, and higher than all before it.
            id: at, at: at, day: session.day, cardKey: review.cardKey, front: session.front, knew: knew,
            revealMillis: millis(until: revealedAt), totalMillis: millis(until: .now), plays: plays, undone: false
        )
        app.write {
            try $0.put(review)
            try $0.log(answer)
        }
        move(to: session.after(review: review, knew: knew), removal: false)
    }

    private func millis(until end: ContinuousClock.Instant) -> Int64 { Int64(shownAt.duration(to: end) / .milliseconds(1)) }

    /// Takes the card on screen out of the deck for good. Its progress is kept, in case it is put back.
    func remove() {
        guard let session, let card else { return }
        app.stored = app.stored.setRemoved(key: card.key, removed: true)
        move(to: session.removed(), removal: true)
    }

    private func move(to next: Session, removal: Bool) {
        history.append(Step(session: session!, revealed: revealed, removal: removal))
        session = next
        startTurn()
        app.speaker.stop()
        if !removal, app.settings.mixTones {
            sinceTone += 1
            if sinceTone >= TonePractice.companion.EVERY {
                sinceTone = 0
                app.tones.start(mixed: true)
                if app.tones.mixed { return }
            }
        }
        autoSpeak(next.front)
    }

    /// After a question about a tone.
    func goOn() {
        app.speaker.stop()
        startLook()
        if let session { autoSpeak(session.front) }
    }

    func undo() {
        guard canUndo, let step = history.popLast(), let key = step.session.current?.key else { return }
        app.speaker.stop()
        session = step.session
        startTurn()
        revealed = step.revealed
        if step.removal {
            app.stored = app.stored.setRemoved(key: key, removed: false)
        } else {
            app.write {
                if let old = step.session.reviews[key] { try $0.put(old) } else { try $0.forget(key, step.session.front) }
                try $0.undoLast(key, step.session.front)
            }
        }
    }

    func learnMore() {
        guard let session else { return }
        let met = Session.companion.introduced(reviews: Array(session.reviews.values), day: session.day)
        app.stored = app.stored.allow(front: session.front, day: session.day, total: met + Self.more)
        rebuild()
    }

    /// Someone tapped to hear it.
    func play(_ card: Card, _ lang: Lang) {
        plays += 1
        app.speak(card, lang)
    }

    private func autoSpeak(_ lang: Lang) {
        guard let card, app.settings.autoSpeak, app.settings.speaks(lang: lang) else { return }
        app.speak(card, lang)
    }
}
