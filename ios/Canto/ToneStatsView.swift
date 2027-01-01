import Charts
import SwiftUI

/// How well each tone is told apart, in one of the ways to practise.
struct ToneStatsView: View {
    @Environment(AppModel.self) private var app
    @State private var chosen: Drill?

    var body: some View {
        let drill = chosen ?? app.settings.drill
        List {
            if let stats = app.stats?.tones {
                let hearing = stats.of(drill: drill)
                Group {
                    Section { AllTones(hearing: hearing) }
                    Section("Each Tone") {
                        ForEach(Array(hearing.tones.enumerated()), id: \.offset) { i, trend in
                            NavigationLink { OneToneView(tone: Int32(i + 1)) } label: { row(Int32(i + 1), trend) }
                        }
                    }
                }
                .listRowBackground(app.settings.look.row)
            }
        }
        .ground(app.settings.look)
        .safeAreaInset(edge: .top) {
            Picker("Practise with", selection: Binding { drill } set: { chosen = $0 }) {
                ForEach(Drill.entries, id: \.self) { Text($0.label).tag($0) }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
        }
        .navigationTitle("Tones")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func row(_ tone: Int32, _ trend: Trend) -> some View {
        HStack {
            Contours(tones: [tone], colored: app.settings.toneColors)
            VStack(alignment: .leading) {
                Text(Int(tone), format: .number).font(.headline)
                Text(toneName([tone])).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            Chart(trend.dated, id: \.date) { point in
                LineMark(x: .value("Day", point.date), y: .value("Right", point.percent))
            }
            .foregroundStyle(.secondary)
            .chartYScale(domain: 0...100)
            .chartXAxis(.hidden)
            .chartYAxis(.hidden)
            .frame(width: 80, height: 30)
            .accessibilityHidden(true)
            Text(trend.percent).font(.headline).monospacedDigit().frame(minWidth: 52, alignment: .trailing)
        }
    }
}

private struct AllTones: View {
    let hearing: Hearing
    @State private var touched: Date?

    var body: some View {
        let points = hearing.all.dated
        let guess = Int(hearing.guess)
        let chosen = touched.flatMap { touched in points.min { abs($0.date.timeIntervalSince(touched)) < abs($1.date.timeIntervalSince(touched)) } }
        VStack(alignment: .leading, spacing: 4) {
            Text("Right").font(.headline)
            if let last = points.last, let first = points.first {
                HStack(alignment: .firstTextBaseline) {
                    Text(verbatim: "\((chosen ?? last).percent)%").font(.system(size: 52, weight: .bold, design: .rounded))
                    if let chosen { Text(chosen.date, format: .dateTime.day().month()).foregroundStyle(.secondary) } else { Text("of the last \(Int(hearing.all.count))") }
                }
                // One day is no line.
                if points.count > 1 {
                    Text("\(first.percent)% on \(first.date.formatted(.dateTime.day().month()))").foregroundStyle(.secondary)
                    Chart {
                        ForEach(points, id: \.date) { point in
                            LineMark(x: .value("Day", point.date), y: .value("Right", point.percent)).lineStyle(StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                        }
                        RuleMark(y: .value("Right", guess)).foregroundStyle(.secondary).lineStyle(StrokeStyle(lineWidth: 1, dash: [6, 4]))
                            .annotation(position: .bottom, alignment: .trailing) { Text("just guessing, \(guess)%").font(.caption).foregroundStyle(.secondary) }
                        if let chosen { PointMark(x: .value("Day", chosen.date), y: .value("Right", chosen.percent)) }
                    }
                    .chartXSelection(value: $touched)
                    .chartYScale(domain: 0...100)
                    .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) }
                    .frame(height: 160)
                    .padding(.top, 12)
                } else {
                    Text("just guessing, \(guess)%").foregroundStyle(.secondary)
                }
            } else {
                Text("Shows after a few answers.")
            }
        }
        .padding(.vertical, 4)
    }
}

/// One tone in all ways to practise, and what it is mistaken for.
private struct OneToneView: View {
    let tone: Int32

    @Environment(AppModel.self) private var app

    var body: some View {
        List {
            if let stats = app.stats?.tones {
                let i = Int(tone) - 1
                let all = Drill.entries.map { ($0, stats.of(drill: $0).tones[i]) }
                let drawn = all.filter { $0.1.points.count > 1 }
                let picked = Drill.entries.map { ($0, stats.of(drill: $0).picked[i]) }.filter { !$0.1.isEmpty }
                Group {
                    Section { ForEach(all, id: \.0) { figure($0.0, $0.1) } }
                    if !drawn.isEmpty { Section("Right Answers Over Time") { graph(drawn) } }
                    ForEach(picked, id: \.0) { drill, choices in
                        Section { ForEach(choices, id: \.tones) { choice($0) } } header: { asked(drill) }
                    }
                    if picked.isEmpty { Section { Text("This fills up as you practise from now on.") } header: { asked(app.settings.drill) } }
                }
                .listRowBackground(app.settings.look.row)
            }
        }
        .ground(app.settings.look)
        .navigationTitle("Tone \(Int(tone)), \(toneName([tone]))")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func asked(_ drill: Drill) -> Text {
        switch drill {
        case .sounds: Text("Sounds: What You Chose for Tone \(Int(tone))")
        case .words: Text("Words: What You Chose for Tone \(Int(tone))")
        default: Text("Sentences: What You Chose for Tone \(Int(tone))")
        }
    }

    private func figure(_ drill: Drill, _ trend: Trend) -> some View {
        LabeledContent {
            Text(trend.percent).font(.title2.bold()).foregroundStyle(.primary)
        } label: {
            Label { Text(drill.label) } icon: { Image(systemName: "circle.fill").font(.caption).foregroundStyle(color(drill)) }
            if let first = trend.dated.first, trend.points.count > 1 {
                Text("\(first.percent)% on \(first.date.formatted(.dateTime.day().month()))")
            } else if trend.now != nil {
                Text("of the last \(Int(trend.count))")
            } else {
                Text("Shows after a few answers.")
            }
        }
    }

    /// Pink, and a cyan that is darker, as to some they look the same otherwise.
    private func color(_ drill: Drill) -> Color {
        switch drill {
        case .sounds: Color(light: 0xA3097B, dark: 0xFF9FDF)
        case .words: .primary
        default: Color(light: 0x488F9C, dark: 0x498C98)
        }
    }

    private func graph(_ drawn: [(Drill, Trend)]) -> some View {
        Chart {
            ForEach(drawn, id: \.0) { drill, trend in
                ForEach(trend.dated, id: \.date) { point in
                    LineMark(x: .value("Day", point.date), y: .value("Right", point.percent)).lineStyle(StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                }
                .foregroundStyle(by: .value("Practise with", drill.label))
            }
        }
        .chartForegroundStyleScale(domain: drawn.map { $0.0.label }, range: drawn.map { color($0.0) })
        .chartYScale(domain: 0...100)
        .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) }
        .frame(height: 190)
        .padding(.vertical, 8)
    }

    /// What was chosen, with a bar for how often.
    private func choice(_ choice: Picked) -> some View {
        let tones = choice.tones.map(\.int32Value)
        return HStack {
            Contours(tones: tones, colored: app.settings.toneColors)
            Text(verbatim: "\(tones.map(String.init).joined(separator: " / ")) \(toneName(tones))")
            Spacer()
            ProgressView(value: Double(choice.percent), total: 100).tint(choice.right ? .accentColor : .secondary).frame(width: 90).accessibilityHidden(true)
            Text(verbatim: "\(Int(choice.percent))%").monospacedDigit().frame(minWidth: 44, alignment: .trailing)
        }
        .accessibilityElement(children: .combine)
    }
}

private extension Trend {
    var percent: String { now.map { "\($0.intValue)%" } ?? "–" }
    var dated: [(date: Date, percent: Int)] { points.map { (Day.date($0.first!.int64Value), $0.second!.intValue) } }
}
