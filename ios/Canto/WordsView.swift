import SwiftUI

/// The words of a card with their meanings, opened at the one that was tapped.
struct WordsView: View {
    let card: Card
    let syllable: Int

    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @State private var words: [Word] = []
    @State private var chosen: Int?

    private static let hasPleco = UIApplication.shared.canOpenURL(URL(string: "plecoapi://")!)

    var body: some View {
        NavigationStack {
            ScrollViewReader { scroll in
                List(Array(words.enumerated()), id: \.offset) { i, word in
                    row(word, open: i == chosen)
                        .contentShape(.rect)
                        .onTapGesture { chosen = i }
                        .accessibilityAddTraits(.isButton)
                        .listRowBackground(i == chosen ? app.settings.look.cantonesePanel : app.settings.look.row)
                }
                .task {
                    words = await app.words(card)
                    chosen = words.firstIndex { syllable < $0.to }
                    // The word before it stays in sight, to show that there are more.
                    if let chosen { scroll.scrollTo(max(0, chosen - 1), anchor: .top) }
                }
            }
            .ground(app.settings.look)
            .navigationTitle("Words")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done", systemImage: "checkmark") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
        // Glass would let the colours of the card through.
        .presentationBackground(app.settings.look.page ?? Color(.systemGroupedBackground))
    }

    private func row(_ word: Word, open: Bool) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                HStack(alignment: .firstTextBaseline) {
                    Text(Tone.cantonese(word.text, word.reading, app.settings)).font(app.settings.font.han(24))
                    Text(Romanization.shared.show(jyutping: word.reading, yale: app.settings.yale)).foregroundStyle(.secondary)
                }
                Text(word.meanings.isEmpty ? String(localized: "Not in the dictionary") : word.meanings.joined(separator: "; "))
                    .font(.subheadline)
                    .lineLimit(open ? nil : 2)
            }
            Spacer()
            if open, Self.hasPleco {
                Button("Pleco") { openURL(pleco(word.text)) }.buttonStyle(.bordered)
            }
            Button("Play", systemImage: "speaker.wave.2") {
                app.speak(Romanization.shared.spoken(cantonese: word.text, jyutping: word.reading), .cantonese)
            }
            .labelStyle(.iconOnly)
            .buttonStyle(.borderless)
        }
    }

    private func pleco(_ word: String) -> URL {
        URL(string: "plecoapi://x-callback-url/s")!.appending(queryItems: [URLQueryItem(name: "q", value: word)])
    }
}
