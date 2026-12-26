import SwiftUI

/// One tone after another, for as long as you like.
struct ToneView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        Group {
            if let practice = app.study.tones { ToneAsked(practice: practice) } else { Color.clear }
        }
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
        }
        .onAppear { app.study.startTones() }
        .onDisappear {
            app.study.stopTones()
            app.speaker.stop()
        }
    }
}

/// The sentence with a tone left out, and the six to choose from.
struct ToneAsked: View {
    let practice: TonePractice

    @Environment(AppModel.self) private var app

    var body: some View {
        if let question = practice.question {
            GeometryReader { space in
                ScrollView {
                    CardPanels(card: question.card, front: .cantonese, revealed: false, onPlay: { _ in app.study.play(question.card, .cantonese) }, practice: practice)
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
                        ForEach([Int32(1), 4], id: \.self) { first in
                            GridRow { ForEach(first..<first + 3, id: \.self) { option($0, question) } }
                        }
                    }
                }
                .padding([.horizontal, .bottom])
                .background(app.settings.look.page ?? Color(.systemBackground))
            }
            .sensoryFeedback(trigger: practice.total) { _, _ in practice.knew ? .success : .error }
        }
    }

    private func asks(_ question: ToneQuestion) -> Text { Text("Which tone is \(question.character)?") }

    private func says(_ question: ToneQuestion) -> Text {
        if practice.picked == nil { return asks(question) }
        if practice.knew { return Text("Right") }
        return Text("It’s \(question.option(tone: question.tone, yale: app.settings.yale)), \(name(question.tone))")
    }

    private func option(_ tone: Int32, _ question: ToneQuestion) -> some View {
        let settings = app.settings
        let told = practice.picked != nil
        let right = told && tone == question.tone
        let wrong = practice.picked?.int32Value == tone && !right
        let ground = right ? settings.look.tick.opacity(0.3) : wrong ? settings.look.cross.opacity(0.25) : settings.look.row ?? Color(.secondarySystemBackground)
        return Button { app.study.pick(tone) } label: {
            VStack(spacing: 2) {
                ContourLine(contour: Contour.companion.all[Int(tone) - 1])
                    .stroke(settings.toneColors && !right && !wrong ? settings.look.tones[Int(tone)] : .primary, style: StrokeStyle(lineWidth: 4, lineCap: .round))
                    .frame(width: 40, height: 22)
                Text(question.option(tone: tone, yale: settings.yale)).font(.title3.bold())
                Text(name(tone)).font(.subheadline)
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
        .opacity(told && !right && !wrong ? 0.4 : 1)
        .allowsHitTesting(!told)
        .accessibilityIdentifier("tone-\(tone)")
    }

    private func name(_ tone: Int32) -> String {
        switch tone {
        case 1: String(localized: "high")
        case 2: String(localized: "rising")
        case 3: String(localized: "mid")
        case 4: String(localized: "falling")
        case 5: String(localized: "low rising")
        default: String(localized: "low")
        }
    }
}

/// How the pitch of a tone goes.
private struct ContourLine: Shape {
    let contour: Contour

    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: 5, y: CGFloat(contour.from)))
            path.addLine(to: CGPoint(x: 35, y: CGFloat(contour.to)))
        }
    }
}
