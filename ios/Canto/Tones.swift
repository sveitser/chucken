import Foundation
import Observation

/// Questions about tones, on their own page or between the cards.
@MainActor @Observable final class Tones {
    /// Nil when there is no question.
    private(set) var practice: TonePractice?
    /// It came up while studying, which goes on after it.
    private(set) var mixed = false

    @ObservationIgnored private unowned let app: AppModel
    @ObservationIgnored private var shownAt = ContinuousClock.now
    @ObservationIgnored private var plays: Int32 = 0
    @ObservationIgnored private var ending: Task<Void, Never>?

    init(_ app: AppModel) { self.app = app }

    func start(mixed: Bool = false) {
        stop()
        let removed = app.stored.removed
        let new = TonePractice.companion.start(
            cards: app.cards.filter { !removed.contains($0.key) }, reviews: app.write { try $0.reviews() }, settings: app.settings, day: Day.today,
            random: KotlinRandom.Default.shared
        )
        // Without one, no card has anything to ask.
        self.mixed = mixed && new.question != nil
        show(new)
    }

    private func show(_ new: TonePractice) {
        guard let question = new.question else { return }
        practice = new
        shownAt = .now
        plays = 0
        if app.settings.autoSpeak { app.speak(question.card, .cantonese) }
    }

    /// Grades the chosen tone, shows the result for a moment, and goes on.
    func pick(_ tone: Int32) {
        guard let practice, practice.picked == nil else { return }
        let result = practice.pick(tone: tone)
        guard let review = result.review else { return }
        self.practice = result
        let at = Int64(Date.now.timeIntervalSince1970 * 1000)
        let millis = Int64(shownAt.duration(to: .now) / .milliseconds(1))
        let answer = Answer(
            id: at, at: at, day: review.lastDay, cardKey: review.cardKey, front: review.front, knew: result.knew,
            revealMillis: millis, totalMillis: millis, plays: plays, undone: false
        )
        app.write {
            try $0.put(review)
            try $0.log(answer)
        }
        ending = Task {
            try? await Task.sleep(for: .milliseconds(app.settings.toneMillis))
            guard !Task.isCancelled else { return }
            if mixed {
                stop()
                app.study.goOn()
            } else {
                show(result.next(random: KotlinRandom.Default.shared))
            }
        }
    }

    /// Someone tapped to hear it.
    func play(_ card: Card) {
        plays += 1
        app.speak(card, .cantonese)
    }

    /// The page with the question is left.
    func stop() {
        ending?.cancel()
        practice = nil
        mixed = false
    }
}
