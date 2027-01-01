import Foundation
import Observation

/// Cards and tones, one at a time. The rules are shared with the other apps; this does what follows from them.
@MainActor @Observable final class Study {
    /// Only ``act(_:)`` changes it.
    private var rules = Shared.Study.companion.empty(random: KotlinRandom.Default.shared)
    @ObservationIgnored private unowned let app: AppModel
    @ObservationIgnored private var waiting: Task<Void, Never>?
    @ObservationIgnored private let began = ContinuousClock.now

    static let more = Shared.Study.companion.MORE

    init(_ app: AppModel) { self.app = app }

    var session: Session? { rules.session }
    var card: Card? { session?.current }
    var revealed: Bool { rules.revealed }
    var canUndo: Bool { rules.canUndo }
    var moreNew: Bool { rules.moreNew }
    /// In how many days the card comes back if you know it.
    var wait: Int { rules.wait?.intValue ?? 1 }
    /// In how many days there is something to review again.
    var nextReview: Int? { rules.nextReview?.intValue }
    /// What of the card does not show. Nil if everything does, which it has to if it cannot be heard.
    var faded: Faded? {
        guard let card, app.canHear(card) else { return nil }
        return rules.faded
    }
    /// Changes with every card shown, also when the same one comes again.
    var turn: Int32 { rules.turn }
    /// The question on screen, on its own page or while ``asking``.
    var tones: TonePractice? { rules.tones }
    /// There is an earlier tone to look at.
    var canLookBack: Bool { rules.canLookBack }
    /// It came up while studying, which goes on after it.
    var asking: Bool { rules.asking }

    private var now: Now {
        Now(at: Int64(Date.now.timeIntervalSince1970 * 1000), ticks: Int64(began.duration(to: .now) / .milliseconds(1)), day: Day.today)
    }

    private func act(_ event: (Shared.Study) -> Outcome) {
        let outcome = event(rules)
        rules = outcome.study
        if let write = outcome.write { app.keep(write) }
        if outcome.hush { app.speaker.stop() }
        let saying = outcome.say.map { app.speak($0.card, $0.lang) }
        if outcome.ask { startTones() }
        if let millis = outcome.wait?.int64Value {
            waiting = Task {
                try? await Task.sleep(for: .milliseconds(millis))
                _ = await saying?.value
                guard !Task.isCancelled else { return }
                act { $0.next(now: now) }
            }
        }
    }

    // MARK: What there is to study

    /// Your own cards came, went or changed. What is stored is read only once, as the rules know of every change since.
    func show(_ cards: [Card]) {
        if session == nil {
            let (reviews, answers) = app.write { try ($0.reviews(), $0.answers()) }
            act { $0.load(cards: cards, reviews: reviews, answers: answers, stored: app.stored, now: now) }
        } else {
            act { $0.withCards(cards: cards, now: now) }
        }
    }

    /// Something came from another device. The card on screen stays, unless there is no need for it any more.
    func reload(_ cards: [Card], _ reviews: [Review], _ answers: [Answer]) { act { $0.load(cards: cards, reviews: reviews, answers: answers, stored: app.stored, now: now) } }

    /// Before a restored backup, so that nothing is kept.
    func forget() { act { $0.forget() } }

    func change(_ settings: Settings) { act { $0.withSettings(settings: settings, now: now) } }

    func setRemoved(_ card: Card, _ removed: Bool) { act { $0.setRemoved(key: card.key, removed: removed, now: now) } }

    func learnMore() { act { $0.learnMore(now: now) } }

    /// What to play on the road.
    func road() -> [Card] { rules.road() }

    // MARK: Cards

    func resume() { act { $0.resume(now: now) } }

    /// The study screen opens, perhaps back on a card left earlier.
    func start() { act { $0.start(now: now) } }

    func reveal() { act { $0.reveal(now: now) } }

    func grade(_ knew: Bool) { act { $0.grade(knew: knew, now: now) } }

    func undo() { act { $0.undo(now: now) } }

    /// Takes the card on screen out of the deck for good.
    func remove() { act { $0.remove(now: now) } }

    /// Someone tapped to hear it.
    func play(_ card: Card, _ lang: Lang) {
        act { $0.played() }
        app.speak(card, lang)
    }

    // MARK: Tones

    func startTones() {
        waiting?.cancel()
        act { $0.ask(practice: $0.practice(now: now, snippets: ProblemsKt.fine(app.recordings.snippets, problems: app.stored.problems)), now: now) }
    }

    /// You know the voice now.
    func met() { act { $0.met(now: now) } }

    func pick(_ tone: Int32) { act { $0.pickTone(tone: tone, now: now) } }

    /// The tone answered before stays on screen until ``lookOn()``.
    func lookBack() {
        waiting?.cancel()
        act { $0.lookBack(now: now) }
    }

    func lookOn() { act { $0.lookOn(now: now) } }

    /// The sound is no good, so it does not come again.
    func leaveOut(_ question: ToneQuestion) { act { $0.leaveOut(question: question) } }

    /// The page with the question is left.
    func stopTones() {
        waiting?.cancel()
        act { $0.stopTones() }
    }
}
