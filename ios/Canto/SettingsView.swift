import SwiftUI
import UniformTypeIdentifiers

struct SettingsView: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Group {
                    SyncSection()
                    sound
                    cards
                    appearance
                    BackupSection()
                    problems
                }
                .listRowBackground(app.settings.look.row)
            }
            .ground(app.settings.look)
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done", systemImage: "checkmark") { dismiss() } } }
        }
    }

    /// One value of the settings, and how to change it.
    private func binding<Value>(_ value: KeyPath<Settings, Value>, _ change: @escaping (Settings, Value) -> Settings) -> Binding<Value> {
        Binding { app.settings[keyPath: value] } set: { app.change(change(app.settings, $0)) }
    }

    private var sound: some View {
        Section {
            Toggle("Recorded Cantonese", isOn: binding(\.recordings) { $0.with(recordings: $1) })
            if app.settings.recordings {
                if app.recordings.missing > 0 {
                    DownloadRow()
                } else {
                    Text("\(app.recordings.all) recordings on this phone").foregroundStyle(.secondary)
                }
            }
            voicePicker("Cantonese Voice", .cantonese)
            voicePicker("Mandarin Voice", .mandarin)
            Picker("Speed", selection: binding(\.speed) { $0.with(speed: $1) }) {
                ForEach([Float(0.6), 0.8, 1], id: \.self) { Text("\($0, format: .number)×") }
            }
            Toggle("Speak Automatically", isOn: binding(\.autoSpeak) { $0.with(autoSpeak: $1) })
        } header: {
            Text("Voice")
        } footer: {
            Text("Better voices can be downloaded in the Settings app, under Accessibility, Read & Speak, Voices.")
        }
    }

    @ViewBuilder private func voicePicker(_ title: LocalizedStringKey, _ lang: Lang) -> some View {
        let voices = app.speaker.voices[lang] ?? []
        if voices.isEmpty {
            LabeledContent(title) { Text("None installed") }
        } else {
            Picker(title, selection: Binding { app.speaker.voice(lang, app.settings)?.identifier } set: { voice in
                app.change(app.settings.withVoice(lang: lang, name: voice))
                app.speak(Speaker.sample(lang), lang)
            }) {
                ForEach(voices, id: \.identifier) { Text($0.name).tag(Optional($0.identifier)) }
            }
        }
    }

    private var cards: some View {
        Section("Cards") {
            Picker("New Cards a Day", selection: binding(\.newPerDay) { $0.with(newPerDay: $1) }) {
                ForEach([Int32(5), 10, 20], id: \.self) { Text(Int($0), format: .number) }
            }
            VStack(alignment: .leading) {
                LabeledContent("Sound Only") { Text(soundAfter) }.accessibilityHidden(true)
                Slider(
                    value: Binding { Double(app.settings.soundAfter) } set: { app.change(app.settings.with(soundAfter: Int32($0.rounded()))) },
                    in: 0...Double(Settings.companion.NEVER), step: 1
                ) { Text("Sound Only") } minimumValueLabel: { Text("Always") } maximumValueLabel: { Text("Never") }
                .accessibilityValue(Text(soundAfter))
                Text(learnedOn).font(.footnote).foregroundStyle(.secondary)
            }
            Toggle(isOn: binding(\.mixTones) { $0.with(mixTones: $1) }) {
                Text("Mix in Tones")
                Text("A tone question after every third card")
            }
            VStack(alignment: .leading) {
                Picker("Tones to Tell Apart", selection: binding(\.fourTones) { $0.with(fourTones: $1) }) {
                    Text(verbatim: "4").tag(true)
                    Text(verbatim: "6").tag(false)
                }
                Text("With 4, tones 2 and 5 count as one, and so do 3 and 6").font(.footnote).foregroundStyle(.secondary)
            }
            VStack(alignment: .leading) {
                LabeledContent("Show Right or Wrong for") { Text("\(app.settings.toneSeconds, format: .number.precision(.fractionLength(0...1))) s") }
                    .accessibilityHidden(true)
                Slider(
                    value: binding(\.toneSeconds) { $0.withToneSeconds(seconds: $1) },
                    in: Settings.companion.TONE_SECONDS_LEAST...Settings.companion.TONE_SECONDS_MOST
                ) { Text("Show Right or Wrong for") }
                .accessibilityValue(Text("\(app.settings.toneSeconds, format: .number.precision(.fractionLength(0...1))) s"))
            }
            Picker("Front of Card", selection: binding(\.front) { $0.with(front: $1) }) {
                Text("Cantonese").tag(Lang.cantonese)
                Text(app.settings.mandarin ? "Mandarin" : "English").tag(Lang.mandarin)
            }
            // One of them always stays on.
            Toggle("English Meaning", isOn: binding(\.english) { $0.with(english: $1) }).disabled(!app.settings.mandarin)
            Toggle("Mandarin Meaning", isOn: binding(\.mandarin) { $0.with(mandarin: $1) }).disabled(!app.settings.english)
            Picker("Romanization", selection: binding(\.yale) { $0.with(yale: $1) }) {
                Text(verbatim: "Jyutping").tag(false)
                Text(verbatim: "Yale").tag(true)
            }
            Picker("Character Font", selection: binding(\.font) { $0.with(font: $1) }) {
                ForEach(CardFont.choices, id: \.self) { Text($0.label) }
            }
            Toggle("Colour Characters by Tone", isOn: binding(\.toneColors) { $0.with(toneColors: $1) })
            Picker("Mandarin Script", selection: binding(\.traditionalMandarin) { $0.with(traditionalMandarin: $1) }) {
                Text(verbatim: "简体").tag(false)
                Text(verbatim: "繁體").tag(true)
            }
        }
    }

    private var soundAfter: LocalizedStringKey {
        switch app.settings.soundAfter {
        case 0: "Always"
        case 1: "After 1 right answer"
        case Settings.companion.NEVER: "Never"
        default: "After \(Int(app.settings.soundAfter)) right answers"
        }
    }

    private var learnedOn: LocalizedStringKey {
        switch app.settings.learnedOn?.intValue {
        case nil: "Everything always shows."
        case 1: "Nothing to read, from the first time."
        case let day?: "Each time you know a card, more of it is hidden. If you always do, you learn it on day \(day)."
        }
    }

    private var appearance: some View {
        Section("Appearance") {
            Picker("Colours", selection: Binding { app.settings.colors == .phone ? .neon : app.settings.colors } set: { app.change(app.settings.with(colors: $0)) }) {
                ForEach(ColorTheme.choices, id: \.self) { Text($0.label) }
            }
        }
    }

    private var problems: some View {
        let count = app.stored.problems.count
        return Section {
            if count > 0 {
                LabeledContent("Reported Cards", value: count, format: .number)
                ShareLink("Export", item: app.problemsText)
                Button("Clear", role: .destructive) { app.stored = app.stored.clearProblems() }
            }
        } header: {
            Text("Reported Problems")
        } footer: {
            if count == 0 { Text("None. A card can be reported from its menu while studying.") }
        }
    }
}

/// Saves everything to a file and reads it back. The Android app understands the same file.
private struct BackupSection: View {
    @Environment(AppModel.self) private var app
    @State private var saving: JSONFile?
    @State private var opening = false
    @State private var found: Backup?
    @State private var message: LocalizedStringKey?

    var body: some View {
        Section {
            Button("Save a Backup", systemImage: "square.and.arrow.up") { saving = JSONFile(text: app.backup().toJson()) }
                .fileExporter(isPresented: shown($saving), document: saving, contentType: .json, defaultFilename: "chucken-backup") { _ in }
            Button("Add a Backup File", systemImage: "square.and.arrow.down") { opening = true }
                .fileImporter(isPresented: $opening, allowedContentTypes: [.json]) { result in
                    if let url = try? result.get() { read(url) }
                }
                .alert("Add this backup?", isPresented: shown($found), presenting: found) { backup in
                    Button("Add") {
                        app.merge(backup)
                        message = "The backup is added."
                    }
                } message: { backup in
                    let studied = Set(backup.reviews.map(\.cardKey)).count
                    Text("Studied cards in the backup: \(studied). Your own cards: \(backup.cards.count). Your progress here is kept, and the two become one.")
                }
                // On the button, as in SyncSection.
                .alert(Text(message ?? ""), isPresented: shown($message)) {}
        } header: {
            Text("Backup")
        } footer: {
            Text("The file works on Android too. An iCloud backup of your iPhone also has your progress.")
        }
    }

    private func read(_ url: URL) {
        let allowed = url.startAccessingSecurityScopedResource()
        defer { if allowed { url.stopAccessingSecurityScopedResource() } }
        do {
            found = try Backup.companion.parse(text: String(contentsOf: url, encoding: .utf8))
        } catch {
            message = "That file is not a Chucken backup, or it was cut short. Nothing was changed."
        }
    }

    private func shown<Value>(_ value: Binding<Value?>) -> Binding<Bool> {
        Binding { value.wrappedValue != nil } set: { if !$0 { value.wrappedValue = nil } }
    }
}

private struct JSONFile: FileDocument {
    static let readableContentTypes = [UTType.json]
    let text: String

    init(text: String) { self.text = text }
    init(configuration: ReadConfiguration) throws { text = String(decoding: configuration.file.regularFileContents ?? Data(), as: UTF8.self) }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: Data(text.utf8)) }
}
