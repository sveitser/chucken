import SwiftUI
import UniformTypeIdentifiers

struct SettingsView: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Group {
                    if app.sync.state != nil || PhoneSync.isOffered { SyncSection() }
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
            Toggle(isOn: binding(\.mixTones) { $0.with(mixTones: $1) }) {
                Text("Mix in Tones")
                Text("A tone question after every third card")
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
private struct SyncSection: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        let state = app.sync.state
        Section {
            if state == nil || state?.problem == .signIn {
                Button("Sync with Google Drive", systemImage: "arrow.triangle.2.circlepath") { Task { await app.sync.signIn() } }
            } else {
                Label("Sync with Google Drive", systemImage: "arrow.triangle.2.circlepath")
            }
            if let state {
                Text(message(state)).foregroundStyle(.secondary)
                Button("Stop Syncing", role: .destructive) { app.sync.turnOff() }
            }
            if app.sync.signInFailed { Text("Could not sign in. Tap to try again.").foregroundStyle(.red) }
        } header: {
            Text("Sync")
        } footer: {
            Text("Sign in once on each device, and they all have the same progress and cards, by themselves. Chucken sees only its own files.")
        }
    }

    private func message(_ state: SyncState) -> LocalizedStringKey {
        switch state.problem {
        case nil: state.doneAt == nil ? "Syncing" : "Up to date"
        case .some(.offline): "No connection. It goes on by itself."
        case .some(.signIn): "Tap to sign in again."
        case .some(.full): "Your Google Drive is full."
        default: "That did not work. It tries again by itself."
        }
    }
}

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
        } header: {
            Text("Backup")
        } footer: {
            Text("The file works on Android too. An iCloud backup of your iPhone also has your progress.")
        }
        .alert(Text(message ?? ""), isPresented: shown($message)) {}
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
