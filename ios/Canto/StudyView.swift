import SwiftUI

struct StudyView: View {
    @Environment(AppModel.self) private var app
    @State private var tapped: Tapped?
    @State private var reporting: Card?
    @Environment(\.colorScheme) private var scheme
    /// Counted to feel each grade.
    @State private var ticks = 0
    @State private var crosses = 0

    /// The syllable to look up.
    private struct Tapped: Identifiable {
        let card: Card
        let id: Int
    }

    var body: some View {
        Group {
            if app.study.asking, let practice = app.study.tones {
                ToneAsked(practice: practice)
            } else if let card = app.study.card, let session = app.study.session {
                study(card, session)
            } else {
                Done()
            }
        }
        .background(app.settings.look.page ?? .clear)
        .toolbarVisibility(.hidden, for: .tabBar)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if app.study.asking, let session = app.study.session {
                ToolbarItem(placement: .principal) { Left(session: session) }
            } else if let session = app.study.session, let card = session.current {
                ToolbarItem(placement: .principal) { Left(session: session) }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    undoButton
                    menu(card)
                }
            } else {
                ToolbarItem(placement: .topBarTrailing) { undoButton }
            }
        }
        .sheet(item: $tapped) { WordsView(card: $0.card, syllable: $0.id) }
        .sheet(item: $reporting) { ProblemView(card: $0) }
        .sensoryFeedback(.success, trigger: ticks)
        .sensoryFeedback(.error, trigger: crosses)
        .onAppear { app.study.start() }
        .onDisappear {
            app.study.stopTones()
            app.speaker.stop()
        }
    }

    private func study(_ card: Card, _ session: Session) -> some View {
        GeometryReader { space in
            ScrollView {
                CardPanels(
                    card: card, front: session.front, revealed: app.study.revealed,
                    onPlay: { app.study.play(card, $0) }, onLookUp: { tapped = Tapped(card: card, id: $0) }, faded: app.study.faded
                )
                .padding(.horizontal)
                .frame(minHeight: space.size.height)
                .id(app.study.turn)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .safeAreaInset(edge: .bottom, spacing: 12) { actions(session).padding([.horizontal, .bottom]).background(app.settings.look.page ?? Color(.systemBackground)) }
        .animation(.snappy, value: app.study.revealed)
    }

    private var undoButton: some View {
        Button("Undo Last Grade", systemImage: "arrow.uturn.backward") { app.study.undo() }.disabled(!app.study.canUndo)
    }

    private func menu(_ card: Card) -> some View {
        let reported = app.stored.problems[card.key] != nil
        return Menu("More", systemImage: reported ? "flag.fill" : "ellipsis") {
            Button(reported ? "Mark What Is Wrong" : "Report a Problem", systemImage: "flag") {
                app.report(card)
                reporting = card
            }
            // Only with the answer, as it is there to be asked about.
            if app.study.revealed, let front = app.study.session?.front {
                ShareLink("Share as a Picture", item: CardPicture(card: card, front: front, scheme: scheme, app: app), preview: SharePreview(card.cantonese))
            }
            Button("Remove from Deck", systemImage: "minus.circle", role: .destructive) { app.study.remove() }
        }
    }

    @ViewBuilder private func actions(_ session: Session) -> some View {
        if app.study.revealed {
            let faded = app.study.faded
            HStack(spacing: 12) {
                gradeButton("xmark", "Again soon", faded?.helps == true ? "with more showing" : nil, app.settings.look.cross) {
                    app.study.grade(false)
                    crosses += 1
                }
                .accessibilityLabel("Missed it")
                gradeButton("checkmark", interval(app.study.wait), faded?.then.map(then), app.settings.look.tick) {
                    app.study.grade(true)
                    ticks += 1
                }
                .accessibilityLabel("Knew it")
            }
        } else {
            Button { app.study.reveal() } label: {
                Text(session.front == .cantonese ? "Show Meaning" : "Show Cantonese").font(.title3.bold()).frame(maxWidth: .infinity, minHeight: 60)
                    .foregroundStyle(app.settings.look.onAccent)
            }
            .buttonStyle(.borderedProminent)
        }
    }

    private func gradeButton(_ icon: String, _ caption: LocalizedStringKey, _ detail: LocalizedStringKey?, _ tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.title.bold())
                Text(caption).font(.subheadline)
                if let detail { Text(detail).font(.footnote) }
            }
            .frame(maxWidth: .infinity, minHeight: 60)
        }
        .buttonStyle(.bordered)
        .tint(tint)
    }

    private func then(_ then: Then) -> LocalizedStringKey {
        switch then {
        case .less: "then with less"
        case .sound: "then sound only"
        default: "learned by ear"
        }
    }

    private func interval(_ days: Int) -> LocalizedStringKey {
        switch days {
        case 1: "Tomorrow"
        case ..<60: "In \(days) days"
        case ..<730: "In \(days / 30) months"
        default: "In \(days / 365) years"
        }
    }
}

private struct Left: View {
    let session: Session

    var body: some View {
        let left = session.queue.count
        HStack {
            ProgressView(value: Double(session.done), total: Double(max(1, Int(session.done) + left))).frame(width: 90)
            Text("\(left) left").font(.subheadline).monospacedDigit().foregroundStyle(.secondary)
        }
        .accessibilityElement(children: .combine)
    }
}

private struct Done: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        ContentUnavailableView {
            Label("Done for Today", systemImage: "checkmark.circle")
        } description: {
            if let done = app.study.session?.done, done > 0 { Text("You studied \(Int(done)) cards.") }
            if let next { Text("Next review: \(next, format: .dateTime.weekday(.wide).day().month())") }
        } actions: {
            if app.study.moreNew {
                Button { app.study.learnMore(); app.study.start() } label: {
                    Text("Learn \(Int(Study.more)) More").foregroundStyle(app.settings.look.onAccent)
                }
                .buttonStyle(.borderedProminent)
            }
        }
    }

    private var next: Date? {
        guard let session = app.study.session, let days = app.study.nextReview else { return nil }
        return Day.date(session.day + Int64(days))
    }
}
