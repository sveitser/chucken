import Foundation
import SwiftData

// What the database holds. The shared code works with its own types, so each row converts to and from one.

@Model final class ReviewRow {
    #Unique<ReviewRow>([\.cardKey, \.front])
    var cardKey: String
    var front: String
    var stability: Double
    var difficulty: Double
    var lastDay: Int64
    var dueDay: Int64
    var introducedDay: Int64

    init(_ it: Review) {
        cardKey = it.cardKey
        front = it.front.name
        stability = it.stability
        difficulty = it.difficulty
        lastDay = it.lastDay
        dueDay = it.dueDay
        introducedDay = it.introducedDay
    }

    var review: Review {
        Review(cardKey: cardKey, front: .named(front), stability: stability, difficulty: difficulty, lastDay: lastDay, dueDay: dueDay, introducedDay: introducedDay)
    }
}

/// One answer, never changed but to mark it as taken back.
@Model final class AnswerRow {
    @Attribute(.unique) var id: Int64
    var at: Int64
    var day: Int64
    var cardKey: String
    var front: String
    var knew: Bool
    var revealMillis: Int64
    var totalMillis: Int64
    var plays: Int32
    var undone: Bool

    init(_ it: Answer) {
        id = it.id
        at = it.at
        day = it.day
        cardKey = it.cardKey
        front = it.front.name
        knew = it.knew
        revealMillis = it.revealMillis
        totalMillis = it.totalMillis
        plays = it.plays
        undone = it.undone
    }

    var answer: Answer {
        Answer(id: id, at: at, day: day, cardKey: cardKey, front: .named(front), knew: knew, revealMillis: revealMillis, totalMillis: totalMillis, plays: plays, undone: undone)
    }
}

/// A card of your own.
@Model final class CardRow {
    @Attribute(.unique) var id: Int64
    var english: String
    var simplified: String
    var traditional: String
    var pinyin: String
    var cantonese: String
    var jyutping: String

    init(_ it: UserCard) {
        id = it.id
        english = it.english
        simplified = it.simplified
        traditional = it.traditional
        pinyin = it.pinyin
        cantonese = it.cantonese
        jyutping = it.jyutping
    }

    var card: UserCard {
        UserCard(id: id, english: english, simplified: simplified, traditional: traditional, pinyin: pinyin, cantonese: cantonese, jyutping: jyutping)
    }
}

/// Every change is saved at once.
extension ModelContext {
    func reviews() throws -> [Review] { try fetch(FetchDescriptor<ReviewRow>()).map(\.review) }
    func answers() throws -> [Answer] { try fetch(FetchDescriptor<AnswerRow>(sortBy: [SortDescriptor(\.id)])).map(\.answer) }
    func cards() throws -> [UserCard] { try fetch(FetchDescriptor<CardRow>(sortBy: [SortDescriptor(\.id)])).map(\.card) }

    /// Replaces the one there is, as the rows have unique keys.
    func put(_ review: Review) throws {
        insert(ReviewRow(review))
        try save()
    }

    func put(_ card: UserCard) throws {
        insert(CardRow(card))
        try save()
    }

    func log(_ answer: Answer) throws {
        let row = AnswerRow(answer)
        // The time is as good a number as any, and higher than all before it.
        row.id = answer.at
        insert(row)
        try save()
    }

    func forget(_ key: String, _ front: Lang) throws {
        let front = front.name
        try remove(#Predicate<ReviewRow> { $0.cardKey == key && $0.front == front })
        try save()
    }

    func undoLast(_ key: String, _ front: Lang) throws {
        let front = front.name
        var last = FetchDescriptor<AnswerRow>(
            predicate: #Predicate { $0.cardKey == key && $0.front == front && !$0.undone }, sortBy: [SortDescriptor(\.id, order: .reverse)]
        )
        last.fetchLimit = 1
        try fetch(last).first?.undone = true
        try save()
    }

    func delete(_ card: UserCard) throws {
        let (id, key) = (card.id, card.key)
        try remove(#Predicate<CardRow> { $0.id == id })
        try remove(#Predicate<ReviewRow> { $0.cardKey == key })
        try save()
    }

    func replaceAll(with backup: Backup) throws {
        try remove(Predicate<ReviewRow>.true)
        try remove(Predicate<AnswerRow>.true)
        try remove(Predicate<CardRow>.true)
        try save()
        backup.reviews.forEach { insert(ReviewRow($0)) }
        backup.answers.forEach { insert(AnswerRow($0)) }
        backup.cards.forEach { insert(CardRow($0)) }
        try save()
    }

    private func remove<Row: PersistentModel>(_ which: Predicate<Row>) throws {
        for row in try fetch(FetchDescriptor(predicate: which)) { delete(row) }
    }
}
