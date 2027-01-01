import Foundation
import Observation
import SwiftData

/// What the screens share: the cards, what is stored about them, and what can be heard.
@MainActor @Observable final class AppModel {
    private let database: ModelContainer
    private let defaults: UserDefaults
    let speaker = Speaker()
    let recordings: Recordings
    @ObservationIgnored private(set) var study: Study!
    @ObservationIgnored private(set) var road: Road!
    @ObservationIgnored private(set) var sync: PhoneSync!
    /// Goes up with every change to what is stored.
    @ObservationIgnored private var changes = 0
    /// What the syncing read last, and ``changes`` then.
    @ObservationIgnored private var last: (backup: Backup, at: Int)?

    private let deck = Asset.deck()
    private(set) var own: [UserCard] = []
    /// Your own cards come first: you added them because you want them now.
    private(set) var cards: [Card] = []
    /// As of the last ``refreshStats()``.
    private(set) var stats: Stats?

    /// Settings, reports and removed cards. The shared code reads and changes them.
    var stored: Stored {
        didSet {
            defaults.set(stored.toJson(), forKey: "stored")
            changes += 1
        }
    }

    @ObservationIgnored private lazy var frequency = Asset.frequency()
    @ObservationIgnored private lazy var dictionary: Task<Shared.Dictionary, Never> = {
        let frequency = frequency
        return Task.detached { Asset.dictionary(frequency) }
    }()
    /// The card and voice last played, to say in a report which of a card's voices was wrong.
    @ObservationIgnored private var heard: (key: String, source: Source)?

    init(inMemory: Bool = false, defaults: UserDefaults = .standard) {
        self.defaults = defaults
        let schema = Schema([ReviewRow.self, AnswerRow.self, CardRow.self])
        database = try! ModelContainer(for: schema, configurations: ModelConfiguration(isStoredInMemoryOnly: inMemory))
        recordings = Recordings(Sounds(deck: Asset.clips(), snippets: Asset.snippets()))
        stored = (try? defaults.string(forKey: "stored").map(Stored.companion.parse)) ?? Stored(values: [:])
        study = Study(self)
        road = Road(self)
        if !stored.isUpgraded { replace(with: backup().upgraded()) } else { reloadCards() }
        sync = PhoneSync(Store(self), enabled: !inMemory && defaults === UserDefaults.standard)
    }

    /// The phone has no room, or the database is broken. Better to stop than to lose answers without a word.
    func write<Result>(_ body: (ModelContext) throws -> Result) -> Result {
        do { return try body(database.mainContext) } catch { fatalError("Database: \(error)") }
    }

    /// Stores what ``study`` asks for.
    func keep(_ change: Write) {
        defer { changed() }
        switch change {
        case let it as Write.Graded:
            write {
                try $0.put(it.review)
                try $0.log(it.answer)
            }
        case let it as Write.TakenBack:
            write {
                if let old = it.previous { try $0.put(old) } else { try $0.forget(it.key, it.front) }
                try $0.undo(it.key, it.front, at: it.at)
            }
        case let it as Write.Removal: stored = stored.setRemoved(key: it.key, removed: it.removed)
        case let it as Write.Allowed: stored = stored.allow(front: it.front, day: it.day, total: it.total)
        default: fatalError("Cannot store \(change)")
        }
    }

    // MARK: Settings

    var settings: Settings { stored.settings }

    func change(_ new: Settings) {
        let old = settings
        stored = stored.with(settings: new)
        study.change(new)
        if new.topic != old.topic { road.forget() }
    }

    // MARK: Cards

    private func reloadCards() {
        own = write { try $0.cards() }.reversed()
        cards = own.map { $0.toCard() } + deck
        study.show(cards)
    }

    func save(_ card: UserCard) {
        stored = stored.touch(key: card.key)
        write { try $0.put(card) }
        reloadCards()
        changed()
    }

    func delete(_ card: UserCard) {
        stored = stored.touch(key: card.key)
        write { try $0.delete(card) }
        reloadCards()
        changed()
    }

    // MARK: Sound

    /// Someone asked for it, or the card speaks by itself.
    @discardableResult func speak(_ card: Card, _ lang: Lang) -> Task<Bool, Never> {
        leaveRoad()
        if lang == .cantonese { heard = (card.key, source(card)) }
        return Task { await say(card, lang) }
    }

    /// Returns once it has been said, and whether there was anything to hear.
    @discardableResult func say(_ card: Card, _ lang: Lang) async -> Bool {
        let settings = recordings.sounds.onlyRecorded(key: card.key) ? settings.with(recordings: true) : settings
        let recording = lang == .cantonese && settings.recordings ? recordings.sound(card) : nil
        return await speaker.say(card.spoken(lang: lang), lang, settings, recording: recording)
    }

    func speak(_ text: String, _ lang: Lang) {
        leaveRoad()
        Task { await speaker.say(text, lang, settings) }
    }

    private func leaveRoad() {
        road.pause()
        speaker.use(alone: false)
    }

    // MARK: Words

    func words(_ card: Card) async -> [Word] { await dictionary.value.words(card: card) }

    // MARK: Problems

    func canHear(_ card: Card) -> Bool { source(card) == .person || speaker.voice(.cantonese, settings) != nil }

    private func source(_ card: Card) -> Source { settings.recordings && recordings.file(card) != nil ? .person : .phone }

    private func heardOn(_ card: Card) -> Source { heard?.key == card.key ? heard!.source : source(card) }

    /// Reports the card, keeping what an earlier report says.
    func report(_ card: Card) {
        if stored.problems[card.key] == nil { stored = stored.report(key: card.key, problem: Problem(source: heardOn(card), parts: [])) }
    }

    /// Marks a part of a reported card as wrong, or as fine after all.
    func mark(_ card: Card, _ part: Part) {
        guard let old = stored.problems[card.key] else { return }
        stored = stored.report(key: card.key, problem: old.mark(part: part, heard: heardOn(card)))
    }

    /// Reports a tone as wrong, or as fine after all. A sound does not come again then.
    func flag(_ question: ToneQuestion) {
        let key = question.card.key
        stored = stored.report(key: key, problem: question.flag(old: stored.problems[key], source: question.heard != nil ? .person : heardOn(question.card)))
        if question.heard != nil, question.isFlagged(problems: stored.problems) { study.leaveOut(question) }
    }

    var problemsText: String {
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as! String
        return Problems.shared.export(reported: stored.problems, cards: cards + recordings.sounds.snippets.map(\.phrase), version: version)
    }

    // MARK: Stats

    func refreshStats() async {
        stats = await Self.stats(database, cards, frequency, Day.today, settings.soundAfter, recordings.sounds.snippets)
    }

    /// Away from the screen, as years of answers take a moment.
    @concurrent private nonisolated static func stats(_ container: ModelContainer, _ cards: [Card], _ frequency: Frequency, _ today: Int64, _ soundAfter: Int32, _ snippets: [Snippet]) async -> Stats? {
        let database = ModelContext(container)
        guard let reviews = try? database.reviews(), let answers = try? database.answers() else { return nil }
        return Stats.companion.of(cards: cards, reviews: reviews, answers: answers, frequency: frequency, today: today, soundAfter: soundAfter, snippets: snippets)
    }

    // MARK: Backup

    func backup() -> Backup {
        write { try Backup(reviews: $0.reviews(), cards: $0.cards(), answers: $0.answers(), settings: stored.values) }
    }

    /// Adds it to what is here.
    func merge(_ other: Backup) {
        speaker.stop()
        let old = backup()
        take(old, old.merged(other: other))
        sync.changed()
    }

    private func changed() {
        changes += 1
        sync.changed()
    }

    private func take(_ old: Backup, _ new: Backup) {
        write { try $0.change(old.changesTo(new: new)) }
        stored = Stored(values: new.settings)
        own = new.cards.sorted { $0.id > $1.id }
        cards = own.map { $0.toCard() } + deck
        study.reload(cards, new.reviews, new.answers)
    }

    /// Between the syncing, which works in the background, and what is here.
    private final class Store: NSObject, SyncStore, @unchecked Sendable {
        private weak let app: AppModel?

        init(_ app: AppModel) { self.app = app }

        func read() async throws -> Backup {
            await MainActor.run { () -> Backup in
                guard let app else { return Backup(reviews: [], cards: [], answers: [], settings: [:]) }
                let backup = app.backup()
                app.last = (backup, app.changes)
                return backup
            }
        }

        func take(old: Backup, new: Backup) async throws -> KotlinBoolean {
            KotlinBoolean(bool: await MainActor.run { () -> Bool in
                guard let app, let last = app.last, last.backup === old, last.at == app.changes else { return false }
                app.take(old, new)
                return true
            })
        }
    }

    func replace(with backup: Backup) {
        speaker.stop()
        write { try $0.replaceAll(with: backup) }
        stored = Stored(values: backup.settings)
        study.forget()
        reloadCards()
    }

    /// The app may sit in memory for days: picks up a new day and newly installed voices.
    func resume() {
        speaker.refreshVoices()
        study.resume()
    }
}
