import SwiftUI

/// What is left today and what is done today.
struct HomeView: View {
    @Environment(AppModel.self) private var app
    @State private var studying = false
    @State private var showsSettings = false

    var body: some View {
        NavigationStack {
            List {
                Group {
                    Section {
                        today
                        topics
                        NavigationLink("Tones") { ToneView() }.accessibilityIdentifier("tones")
                    }
                    if app.settings.recordings, app.recordings.missing > 0 {
                        Section { DownloadRow() }
                    }
                    if let stats = app.stats, let day = stats.days.last {
                        Section("Today") {
                            LabeledContent("Answers", value: Int(day.reviews), format: .number)
                            LabeledContent("Time", value: duration(day.millis))
                            LabeledContent("Streak") { Text("\(Int(stats.streak)) days") }
                        }
                    }
                }
                .listRowBackground(app.settings.look.row)
            }
            .ground(app.settings.look)
            .navigationTitle("Chucken")
            .toolbar { Button("Settings", systemImage: "gearshape") { showsSettings = true } }
            .navigationDestination(isPresented: $studying) { StudyView() }
            .sheet(isPresented: $showsSettings) { SettingsView() }
        }
        // Also after an undo, a restored backup or a new day.
        .task(id: app.study.turn) { await app.refreshStats() }
    }

    @ViewBuilder private var today: some View {
        let queue = app.study.session?.queue ?? []
        VStack(alignment: .leading, spacing: 16) {
            if queue.isEmpty {
                Label("Done for Today", systemImage: "checkmark.circle.fill").font(.title.bold())
                if app.study.moreNew {
                    bigButton("Learn \(Int(Study.more)) More") {
                        app.study.learnMore()
                        studying = true
                    }
                }
            } else {
                VStack(alignment: .leading) {
                    HStack(alignment: .firstTextBaseline) {
                        Text(queue.count, format: .number).font(.system(size: 64, weight: .bold, design: .rounded))
                        Text("left today").font(.title2)
                    }
                    makeup(queue).foregroundStyle(.secondary)
                }
                .accessibilityElement(children: .combine)
                bigButton("Study") { studying = true }
            }
        }
        .padding(.vertical, 8)
    }

    /// Everything, or the cards about one topic. Also for the road.
    private var topics: some View {
        let removed = app.stored.removed
        let counts = Topic.companion.count(cards: app.cards.filter { !removed.contains($0.key) })
        return Picker("Topic", selection: Binding { app.settings.topic } set: { app.change(app.settings.withTopic(topic: $0)) }) {
            Text("All Topics").tag(Topic?.none)
            ForEach(Topic.entries.filter { counts[$0] != nil }, id: \.self) { topic in
                Text(topic.label).badge(counts[topic]!.intValue).tag(Topic?.some(topic))
            }
        }
        .pickerStyle(.navigationLink)
    }

    private func makeup(_ queue: [Card]) -> Text {
        let reviews = app.study.session?.reviews ?? [:]
        let old = queue.count(where: { reviews[$0.key] != nil })
        let new = queue.count - old
        if old == 0 { return Text("\(new) new") }
        if new == 0 { return Text("\(old) to review") }
        return Text("\(old) to review, \(new) new")
    }

    private func bigButton(_ title: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(title).font(.title3.bold()).frame(maxWidth: .infinity, minHeight: 36).foregroundStyle(app.settings.look.onAccent) }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .accessibilityIdentifier("start")
    }
}

/// Fetches the recordings and says how far it is.
struct DownloadRow: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        let recordings = app.recordings
        Button { Task { await recordings.download() } } label: {
            Label {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Download the Recordings")
                    Group {
                        if recordings.busy {
                            ProgressView(value: Double(recordings.have.count), total: Double(recordings.all))
                            Text("\(recordings.have.count) of \(recordings.all)").monospacedDigit()
                        } else if recordings.failed {
                            Text("Some did not arrive. Tap to try again.").foregroundStyle(.red)
                        } else {
                            Text("\(recordings.missing) missing, about \(recordings.missingMegabytes) MB")
                        }
                    }
                    .font(.subheadline)
                    .foregroundStyle(Color.secondary)
                }
            } icon: {
                Image(systemName: "arrow.down.circle")
            }
        }
        .disabled(recordings.busy)
    }
}

func duration(_ millis: Int64) -> String {
    Duration.milliseconds(millis).formatted(.units(allowed: [.hours, .minutes], width: .abbreviated, fractionalPart: .hide(rounded: .up)))
}
