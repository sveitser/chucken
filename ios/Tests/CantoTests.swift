import Foundation
import SwiftUI
import Testing
@testable import Canto

/// The shared code has its own tests. These cover what is written in Swift.
@MainActor struct CantoTests {
    private let app = AppModel(inMemory: true, defaults: UserDefaults(suiteName: UUID().uuidString)!)

    @Test func readsTheAssets() async {
        #expect(app.cards.count >= 100 && app.cards.allSatisfy { !$0.cantonese.isEmpty })
        #expect(app.recordings.all == app.cards.count)
        let words = await app.words(app.cards.first { $0.cantonese.contains("飲茶") }!)
        #expect(words.contains { $0.text == "飲茶" && !$0.meanings.isEmpty })
    }

    @Test func gradesAndTakesBack() throws {
        let card = try #require(app.study.card)
        app.study.reveal()
        app.study.grade(true)
        #expect(app.study.card?.key != card.key)
        #expect(app.backup().reviews.map(\.cardKey) == [card.key])
        app.study.undo()
        #expect(app.study.card?.key == card.key)
        #expect(app.study.revealed)
        #expect(app.backup().reviews.isEmpty)
        #expect(app.backup().answers.map(\.undone) == [true])
    }

    @Test func missedCardComesBack() throws {
        let card = try #require(app.study.card)
        let left = app.study.session?.queue.count
        app.study.reveal()
        app.study.grade(false)
        #expect(app.study.session?.queue.count == left)
        #expect(app.study.session?.queue.contains { $0.key == card.key } == true)
    }

    @Test func removesFromTheDeck() throws {
        let card = try #require(app.study.card)
        app.study.remove()
        #expect(app.stored.removed == [card.key])
        #expect(app.study.card?.key != card.key)
        app.study.undo()
        #expect(app.stored.removed.isEmpty)
        #expect(app.study.card?.key == card.key)
    }

    @Test func studiesATopic() throws {
        app.change(app.settings.withTopic(topic: .swearing))
        let queue = try #require(app.study.session?.queue)
        #expect(!queue.isEmpty && queue.allSatisfy { $0.topics.contains(.swearing) })
        #expect(app.study.moreNew)
        app.change(app.settings.withTopic(topic: nil))
        #expect(app.study.session?.queue.contains { !$0.topics.contains(.swearing) } == true)
    }

    @Test func asksForTonesAndGoesOnByItself() async throws {
        app.change(app.settings.withToneSeconds(seconds: 0.2).with(autoSpeak: false))
        app.study.startTones()
        let first = try #require(app.study.tones?.question)
        app.study.pick(first.tone % 6 + 1)
        #expect(app.study.tones?.knew == false)
        // Only the first choice counts.
        app.study.pick(first.tone)
        #expect(app.backup().answers.map(\.knew) == [false])
        #expect(app.backup().reviews.map(\.cardKey) == [first.key])
        try await wait { app.study.tones?.picked == nil }
        #expect(app.study.tones?.question?.key != first.key)
        #expect(app.study.tones?.total == 1)
        app.study.stopTones()
        #expect(app.study.tones == nil)
    }

    @Test func mixesTonesIntoStudying() async throws {
        app.change(app.settings.withToneSeconds(seconds: 0.2).with(mixTones: true, autoSpeak: false))
        #expect(app.settings.mixTones && app.settings.toneMillis == 200)
        for _ in 0..<3 {
            #expect(!app.study.asking)
            app.study.reveal()
            app.study.grade(true)
        }
        #expect(app.study.asking && !app.study.canUndo)
        let left = app.study.session?.queue.count
        app.study.pick(try #require(app.study.tones?.question).tone)
        try await wait { !app.study.asking }
        #expect(app.study.session?.queue.count == left && app.study.canUndo)
        #expect(app.backup().answers.count == 4)
    }

    private func wait(_ done: () -> Bool) async throws {
        for _ in 0..<100 where !done() { try await Task.sleep(for: .milliseconds(50)) }
        #expect(done())
    }

    @Test func ownCardIsSavedChangedAndDeleted() {
        func card(_ english: String) -> UserCard {
            UserCard(id: 7, english: english, simplified: "你好", traditional: "你好", pinyin: "nǐ hǎo", cantonese: "你好", jyutping: "nei5 hou2")
        }
        app.save(card("Hi"))
        app.save(card("Hello"))
        #expect(app.own.map(\.english) == ["Hello"])
        #expect(app.cards[0].key == "user-7")
        app.delete(app.own[0])
        #expect(app.own.isEmpty)
    }

    @Test func backupBringsEverythingBack() throws {
        app.study.reveal()
        app.study.grade(true)
        app.report(app.cards[1])
        app.change(app.settings.with(newPerDay: 20, yale: true, speed: 0.8))
        let json = app.backup().toJson()
        let other = AppModel(inMemory: true, defaults: UserDefaults(suiteName: UUID().uuidString)!)
        other.merge(try Backup.companion.parse(text: json))
        #expect(Set(other.backup().reviews) == Set(app.backup().reviews) && other.stored.problems == app.stored.problems)
        #expect(other.settings.newPerDay == 20 && other.settings.yale && other.settings.speed == 0.8)
    }

    @Test func addsWhatAnotherPhoneDid() throws {
        let other = AppModel(inMemory: true, defaults: UserDefaults(suiteName: UUID().uuidString)!)
        for phone in [app, other] {
            phone.study.reveal()
            phone.study.grade(phone === app)
        }
        app.merge(other.backup())
        app.merge(other.backup())
        #expect(app.backup().answers.map(\.knew).sorted { $0 && !$1 } == [true, false])
        #expect(app.backup().reviews.count == 1)
    }

    @Test func refusesABrokenBackup() {
        #expect(throws: (any Error).self) { try Backup.companion.parse(text: #"{"app": "canto", "version": 1, "reviews": ["#) }
    }

    @Test func countsStats() async throws {
        app.study.reveal()
        app.study.grade(true)
        await app.refreshStats()
        let stats = try #require(app.stats)
        #expect(stats.reviews == 1 && stats.ticks == 1 && stats.words > 0)
    }

    @Test func fillsInMandarin() {
        #expect("我们没时间".traditional == "我們沒時間")
        #expect("你好".pinyin == "nǐ hǎo")
    }

    @Test func colorsTones() {
        func colored(_ text: AttributedString) -> [Bool] { text.runs.map { $0[AttributeScopes.SwiftUIAttributes.ForegroundColorAttribute.self] != nil } }
        #expect(colored(Tone.cantonese("好dope", "hou2", app.settings)) == [true, false])
        #expect(colored(Tone.mandarin("你好。", "nǐ hǎo.", app.settings)) == [true, false])
        #expect(colored(Tone.mandarin("你好", "nǐ hǎo", app.settings.with(toneColors: false))) == [false])
    }

    @Test func everyThemeHasItsColors() {
        let looks = ColorTheme.choices.map { Look.of($0) }
        #expect(looks.count == 5 && looks.allSatisfy { $0.tones.count == 7 })
        #expect(looks.filter { $0.page == nil }.count == 1)
        #expect(Set(looks.map(\.accent)).count == 5)
    }

    @Test func daysTurnOverAtFour() {
        let day = Day.of(.now)
        let midnight = Day.date(day)
        #expect(Day.of(midnight + 5 * 3600) == day)
        #expect(Day.of(midnight + 3 * 3600) == day - 1)
    }

    /// Needs the internet.
    @Test(.timeLimit(.minutes(2))) func fetchesAndPlaysARecording() async throws {
        let mp3 = try await Recordings.fetch(Asset.clips()[0])
        let file = URL.temporaryDirectory.appending(path: "clip.mp3")
        try mp3.write(to: file)
        #expect(await app.speaker.say("", .cantonese, app.settings, recording: file))
    }
}
