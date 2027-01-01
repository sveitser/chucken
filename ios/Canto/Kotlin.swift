import Foundation
@_exported import Shared

/// SwiftUI has one of these too.
typealias Settings = Shared.Settings

/// Everything from Kotlin is a value that never changes.
extension KotlinBase: @unchecked @retroactive Sendable {}

extension Settings {
    /// The same, but for what is given.
    func with(
        front: Lang? = nil, newPerDay: Int32? = nil, soundAfter: Int32? = nil, mixTones: Bool? = nil, fourTones: Bool? = nil, drill: Drill? = nil, withBefore: Bool? = nil, yale: Bool? = nil, font: CardFont? = nil, toneColors: Bool? = nil,
        traditionalMandarin: Bool? = nil, english: Bool? = nil, mandarin: Bool? = nil, colors: ColorTheme? = nil, autoSpeak: Bool? = nil, speed: Float? = nil, recordings: Bool? = nil
    ) -> Settings {
        doCopy(
            front: front ?? self.front, newPerDay: newPerDay ?? self.newPerDay, topic: topic, soundAfter: soundAfter ?? self.soundAfter, mixTones: mixTones ?? self.mixTones, fourTones: fourTones ?? self.fourTones, drill: drill ?? self.drill, withBefore: withBefore ?? self.withBefore, toneSeconds: toneSeconds,
            yale: yale ?? self.yale, font: font ?? self.font, toneColors: toneColors ?? self.toneColors,
            traditionalMandarin: traditionalMandarin ?? self.traditionalMandarin, english: english ?? self.english, mandarin: mandarin ?? self.mandarin,
            language: language, theme: theme, colors: colors ?? self.colors, autoSpeak: autoSpeak ?? self.autoSpeak, speed: speed ?? self.speed, recordings: recordings ?? self.recordings,
            roadPlays: roadPlays, roadOrder: roadOrder,
            engine: engine, cantoneseVoice: cantoneseVoice, mandarinVoice: mandarinVoice
        )
    }
}

extension Topic {
    var label: String {
        switch name {
        case "Swearing": String(localized: "Swearing")
        case "Arguing": String(localized: "Arguing")
        case "Greetings": String(localized: "Hello, Thanks, Sorry")
        case "Phone": String(localized: "Phone and Messages")
        case "Food": String(localized: "Food and Drink")
        case "Cooking": String(localized: "Cooking")
        case "EatingOut": String(localized: "Eating Out")
        case "Shopping": String(localized: "Shopping")
        case "Money": String(localized: "Money")
        case "Work": String(localized: "Work")
        case "School": String(localized: "School and Languages")
        case "Home": String(localized: "Home")
        case "Family": String(localized: "Family")
        case "Love": String(localized: "Love and Dating")
        case "Feelings": String(localized: "Feelings")
        case "Health": String(localized: "Health")
        case "Looks": String(localized: "Clothes and Looks")
        case "Time": String(localized: "Time and Dates")
        case "Transport": String(localized: "Getting Around")
        case "Travel": String(localized: "Travel")
        case "Nature": String(localized: "Nature and Weather")
        case "Leisure": String(localized: "Free Time")
        case "News": String(localized: "News and Crime")
        default: name
        }
    }
}

extension Drill {
    var label: String {
        switch self {
        case .sounds: String(localized: "Sounds")
        case .words: String(localized: "Words")
        default: String(localized: "Sentences")
        }
    }
}

extension Card: @retroactive Identifiable {
    public var id: String { key }
}

extension Lang {
    var other: Lang { self == .cantonese ? .mandarin : .cantonese }

    var label: String {
        switch self {
        case .cantonese: String(localized: "Cantonese")
        case .mandarin: String(localized: "Mandarin")
        default: String(localized: "English")
        }
    }

    static func named(_ name: String) -> Lang { entries.first { $0.name == name } ?? .cantonese }
}

/// The files that come with the app, the same as Android's.
enum Asset {
    static func data(_ name: String) -> Data { try! Data(contentsOf: Bundle.main.url(forResource: name, withExtension: nil)!) }
    static func text(_ name: String) -> String { String(decoding: data(name), as: UTF8.self) }

    static func deck() -> [Card] { IosKt.parseDeck(text: text("deck.tsv")) }
    static func clips() -> [Clip] { IosKt.parseClips(text: text("sources.tsv")) }
    static func snippets() -> [Snippet] { IosKt.parseSnippets(text: text("voices.tsv"), words: text("words.tsv")) }
    static func frequency() -> Frequency { IosKt.parseFrequency(text: text("frequency.tsv")) }
    static func dictionary(_ frequency: Frequency) -> Shared.Dictionary { IosKt.openDictionary(file: data("dictionary.tsv"), frequency: frequency) }
}

/// Days are counted from 1970 and turn over at four in the morning, as on Android.
enum Day {
    private static func offset(_ date: Date) -> Int { TimeZone.current.secondsFromGMT(for: date) }

    static func of(_ date: Date) -> Int64 { SessionKt.studyDay(now: Int64(date.timeIntervalSince1970) + Int64(offset(date))) }

    static var today: Int64 { of(.now) }

    /// Its midnight, here.
    static func date(_ day: Int64) -> Date {
        let utc = Date(timeIntervalSince1970: Double(day) * 86_400)
        return utc - Double(offset(utc))
    }
}
