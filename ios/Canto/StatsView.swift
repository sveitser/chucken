import Charts
import SwiftUI

struct StatsView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        NavigationStack {
            List {
                if let stats = app.stats {
                    Group {
                        Section("Estimated Vocabulary") { Vocabulary(stats: stats) }
                        Section { NavigationLink("Tones") { ToneStatsView() }.accessibilityIdentifier("tone-stats") }
                        Section("Answers a Day") { Days(days: stats.days) }
                        Section { figures(stats) }
                    }
                    .listRowBackground(app.settings.look.row)
                }
            }
            .ground(app.settings.look)
            .navigationTitle("Stats")
        }
        .task(id: app.study.turn) { await app.refreshStats() }
    }

    @ViewBuilder private func figures(_ stats: Stats) -> some View {
        LabeledContent("Cards Studied") { Text("\(Int(stats.studied)) of \(Int(stats.cards))") }
        LabeledContent("Time Studied", value: duration(stats.millis))
        LabeledContent("Streak") { Text("\(Int(stats.streak)) days") }
        if stats.reviews > 0 {
            LabeledContent("Knew It", value: Double(stats.ticks) / Double(stats.reviews), format: .percent.precision(.fractionLength(0)))
        }
        LabeledContent {
            Text(Int(stats.solid), format: .number)
        } label: {
            Text("Solid")
            Text("Known for three weeks or more")
        }
        LabeledContent("Due by Tomorrow", value: Int(stats.dueTomorrow), format: .number)
    }
}

private struct Vocabulary: View {
    let stats: Stats
    @State private var touched: Date?

    private struct Point {
        let date: Date
        let words: Int
    }

    var body: some View {
        let points = stats.growth.map { Point(date: Day.date($0.first!.int64Value), words: Int($0.second!.int32Value)) }
        let chosen = touched.flatMap { touched in points.min { abs($0.date.timeIntervalSince(touched)) < abs($1.date.timeIntervalSince(touched)) } }
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(chosen?.words ?? Int(stats.words), format: .number).font(.system(size: 52, weight: .bold, design: .rounded))
                Text("words").font(.title2)
                Spacer()
                if let chosen { Text(chosen.date, format: .dateTime.day().month()).foregroundStyle(.secondary) }
            }
            Text("They make up about \(stats.speech, format: .percent.precision(.fractionLength(0))) of everyday Hong Kong speech.")
                .foregroundStyle(.secondary)
            // One day is no line.
            if points.count > 1 {
                Chart {
                    ForEach(points, id: \.date) { point in
                        AreaMark(x: .value("Day", point.date), y: .value("Words", point.words)).foregroundStyle(.tint.opacity(0.12))
                        LineMark(x: .value("Day", point.date), y: .value("Words", point.words)).lineStyle(StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                    }
                    if let chosen {
                        RuleMark(x: .value("Day", chosen.date)).foregroundStyle(.secondary).lineStyle(StrokeStyle(lineWidth: 1))
                        PointMark(x: .value("Day", chosen.date), y: .value("Words", chosen.words))
                    }
                }
                .chartXSelection(value: $touched)
                .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) }
                .frame(height: 160)
                .padding(.top, 12)
            } else {
                Text("Once you have studied on two days, a graph shows how it grows.").font(.subheadline)
            }
        }
        .padding(.vertical, 4)
    }
}

private struct Days: View {
    let days: [DayStats]
    @State private var touched: Date?

    var body: some View {
        let chosen = days.first { day in touched.map { Calendar.current.isDate($0, inSameDayAs: Day.date(day.day)) } ?? false } ?? days.last!
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text("\(Int(chosen.reviews)) answers").font(.headline)
                Text(duration(chosen.millis)).foregroundStyle(.secondary)
                Spacer()
                Text(Day.date(chosen.day), format: .dateTime.day().month()).foregroundStyle(.secondary)
            }
            Chart(days, id: \.day) { day in
                BarMark(x: .value("Day", Day.date(day.day), unit: .day), y: .value("Answers", Int(day.reviews)), width: .ratio(0.6))
                    .cornerRadius(4)
                    .opacity(touched == nil || day.day == chosen.day ? 1 : 0.4)
            }
            .chartXSelection(value: $touched)
            .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) }
            .frame(height: 140)
            .padding(.top, 12)
        }
        .padding(.vertical, 4)
    }
}
