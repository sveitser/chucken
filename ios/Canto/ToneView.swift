import SwiftUI

/// One tone after another, for as long as you like.
struct ToneView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        Group {
            if let practice = app.study.tones, practice.question != nil {
                ToneAsked(practice: practice)
            } else if app.settings.drill != .sentences, app.recordings.missing > 0 {
                List { Section("This needs the recordings.") { DownloadRow() } }
            } else {
                Color.clear
            }
        }
        .safeAreaInset(edge: .top) {
            VStack {
                Picker("Practise with", selection: Binding { app.settings.drill } set: { app.change(app.settings.with(drill: $0)) }) {
                    ForEach(Drill.entries, id: \.self) { Text($0.label).tag($0) }
                }
                if app.settings.drill == .words {
                    Picker("Hear", selection: Binding { app.settings.wholeWord } set: { app.change(app.settings.with(wholeWord: $0)) }) {
                        Text("Alone").tag(false)
                        Text("Whole Word").tag(true)
                    }
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
        }
        // Without a question, it may be that the recordings had to come first.
        .onChange(of: app.recordings.busy) { if app.study.tones?.question == nil { app.study.startTones() } }
        .background(app.settings.look.page ?? .clear)
        .navigationTitle("Tones")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
        .toolbar {
            if let practice = app.study.tones, practice.total > 0 {
                ToolbarItem(placement: .topBarTrailing) {
                    Text("\(Int(practice.right)) of \(Int(practice.total)) right").font(.subheadline).monospacedDigit().foregroundStyle(.secondary).fixedSize()
                }
                .sharedBackgroundVisibility(.hidden)
            }
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button("Last Answer", systemImage: "backward.end") { app.study.lookBack() }
                    .disabled(!app.study.canLookBack)
                    .accessibilityIdentifier("look-back")
                let told = app.study.tones.flatMap { $0.picked == nil ? nil : $0.question }
                let flagged = told?.isFlagged(problems: app.stored.problems) ?? false
                Button(flagged ? "Reported as Wrong" : "Report as Wrong", systemImage: flagged ? "flag.fill" : "flag") { if let told { app.flag(told) } }
                    .tint(flagged ? .red : nil)
                    .disabled(told == nil)
            }
        }
        .onAppear { app.study.startTones() }
        .onDisappear {
            app.study.stopTones()
            app.speaker.stop()
        }
    }
}

/// The sentence with a tone left out, and what to choose from.
struct ToneAsked: View {
    let practice: TonePractice

    @Environment(AppModel.self) private var app

    var body: some View {
        if let hello = practice.hello {
            meet(hello)
        } else if let question = practice.question {
            GeometryReader { space in
                ScrollView {
                    let told = practice.picked != nil
                    CardPanels(card: told ? question.shown.card : question.card, front: .cantonese, revealed: false, onPlay: { _ in app.study.play(listens ? question.sound(settings: app.settings) : question.card, .cantonese) }, practice: practice, onlyHeard: listens, under: told && question.drill == .words ? question.under(settings: app.settings) : nil)
                        .padding(.horizontal)
                        .frame(minHeight: space.size.height)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            .safeAreaInset(edge: .bottom, spacing: 12) {
                VStack(alignment: .leading, spacing: 12) {
                    // Characters make a line higher, so the question keeps its room and nothing moves.
                    ZStack(alignment: .leading) {
                        asks(question).hidden()
                        says(question)
                    }
                    .font(.title3.bold()).padding(.horizontal, 8)
                    Grid(horizontalSpacing: 8, verticalSpacing: 8) {
                        let choices = question.choices.map { $0.map(\.int32Value) }
                        let first = choices.prefix(Int(question.columns))
                        GridRow { ForEach(first, id: \.self) { option($0, question) } }
                        if choices.count > first.count { GridRow { ForEach(choices.dropFirst(first.count), id: \.self) { option($0, question) } } }
                    }
                    if practice.back {
                        HStack {
                            // The panel plays all that is said.
                            if let heard = question.heard {
                                Button { app.study.play(heard.sound, .cantonese) } label: { Label("Syllable", systemImage: "speaker.wave.2").frame(maxWidth: .infinity, minHeight: 44) }
                                    .buttonStyle(.bordered)
                            }
                            Button { app.study.lookOn() } label: { Text("Next").bold().frame(maxWidth: .infinity, minHeight: 44) }
                                .buttonStyle(.borderedProminent)
                                .accessibilityIdentifier("look-on")
                        }
                    }
                }
                .padding([.horizontal, .bottom])
                .background(app.settings.look.page ?? Color(.systemBackground))
            }
            .sensoryFeedback(trigger: practice.total) { _, _ in practice.knew ? .success : .error }
        }
    }

    private var listens: Bool { practice.question?.heard != nil && practice.picked == nil }

    /// Something else by the voice that comes next.
    private func meet(_ hello: ToneQuestion) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            CardPanels(card: hello.card, front: .cantonese, revealed: false, onPlay: { _ in app.study.play(hello.card, .cantonese) })
            Text("Voice \(Int(hello.heard?.voice ?? 1))").font(.title3.bold())
            Text("Listen to how high and how low it goes. Next come single syllables of this voice.")
            Button { app.study.met() } label: { Text("Start").font(.title3.bold()).frame(maxWidth: .infinity, minHeight: 60) }
                .buttonStyle(.borderedProminent)
                .accessibilityIdentifier("met")
        }
        .padding()
    }

    private func asks(_ question: ToneQuestion) -> Text {
        switch question.drill {
        case .sounds: Text("Which tone do you hear?")
        case .words: Text("Which one was it?")
        default: Text("Which tone is \(question.character)?")
        }
    }

    private func says(_ question: ToneQuestion) -> Text {
        if practice.picked == nil { return asks(question) }
        if practice.knew && !question.four && question.heard == nil { return Text("Right") }
        let reading = question.answer(yale: app.settings.yale)
        // A whole word has more than one tone.
        if question.drill == .words { return practice.knew ? Text("Right, \(reading)") : Text("It’s \(reading)") }
        return practice.knew ? Text("Right, \(reading), \(toneName([question.tone]))") : Text("It’s \(reading), \(toneName([question.tone]))")
    }

    private func option(_ tones: [Int32], _ question: ToneQuestion) -> some View {
        let settings = app.settings
        let told = practice.picked != nil
        let possible = question.possible(tones: tones.map { KotlinInt(int: $0) })
        let right = told && tones.contains(question.tone)
        let wrong = !right && practice.picked.map { tones.contains($0.int32Value) } ?? false
        let ground = right ? settings.look.tick.opacity(0.3) : wrong ? settings.look.cross.opacity(0.25) : settings.look.row ?? Color(.secondarySystemBackground)
        return Button { app.study.pick(tones[0]) } label: {
            let all = tones.map { KotlinInt(int: $0) }
            let colored = settings.toneColors && !right && !wrong
            VStack(spacing: 2) {
                if let word = question.word(tones: all) {
                    Text(word.character).font(.largeTitle.bold()).foregroundStyle(colored ? settings.look.tones[Int(tones[0])] : .primary)
                    Text(question.options(tones: all, yale: settings.yale)).font(.headline)
                } else {
                    Contours(tones: tones, colored: colored)
                    Text(question.options(tones: all, yale: settings.yale)).font(.title3.bold())
                    Text(toneName(tones)).font(.subheadline)
                }
            }
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: 84)
            .overlay(alignment: .topTrailing) {
                if right || wrong { Image(systemName: right ? "checkmark" : "xmark").font(.subheadline.bold()).padding(8).accessibilityLabel(right ? Text("Right") : Text("Wrong")) }
            }
            .background(ground, in: .rect(cornerRadius: 22))
            .contentShape(.rect(cornerRadius: 22))
        }
        .buttonStyle(.plain)
        .opacity(told && !right && !wrong ? 0.4 : possible ? 1 : 0.25)
        .disabled(!possible)
        .allowsHitTesting(!told)
        .accessibilityIdentifier("tone-\(tones[0])")
    }
}

/// Of tones that are one button.
func toneName(_ tones: [Int32]) -> String {
    switch tones {
    case [2, 5]: String(localized: "rising")
    case [3, 6]: String(localized: "level")
    case [1]: String(localized: "high")
    case [2]: String(localized: "rising")
    case [3]: String(localized: "mid")
    case [4]: String(localized: "low falling")
    case [5]: String(localized: "low rising")
    default: String(localized: "low")
    }
}

/// How the pitch of tones goes, each in its colour.
struct Contours: View {
    let tones: [Int32]
    let colored: Bool

    @Environment(AppModel.self) private var app

    var body: some View {
        ZStack {
            ForEach(tones, id: \.self) { tone in
                ContourLine(contour: Contour.companion.all[Int(tone) - 1])
                    .stroke(colored ? app.settings.look.tones[Int(tone)] : .primary, style: StrokeStyle(lineWidth: 4, lineCap: .round))
            }
        }
        .frame(width: 40, height: 22)
        .accessibilityHidden(true)
    }
}

private struct ContourLine: Shape {
    let contour: Contour

    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: 5, y: CGFloat(contour.from)))
            path.addLine(to: CGPoint(x: 35, y: CGFloat(contour.to)))
        }
    }
}
