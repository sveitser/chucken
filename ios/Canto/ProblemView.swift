import SwiftUI

/// What is wrong with a reported card, down to one character.
struct ProblemView: View {
    let card: Card

    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let settings = app.settings
        NavigationStack {
            Form {
                Group {
                    Section("Cantonese") {
                        if let syllables = Romanization.shared.align(text: card.cantonese, jyutping: card.jyutping, yale: settings.yale) {
                            Flow {
                                ForEach(Array(syllables.enumerated()), id: \.offset) { i, syllable in
                                    VStack(spacing: 4) {
                                        chip(.cantonese, i, syllable.text, font: settings.font.han(24))
                                        if !syllable.reading.isEmpty { chip(.jyutping, i, syllable.reading, font: .footnote) }
                                    }
                                }
                            }
                            .padding(.vertical, 4)
                        } else {
                            row(.cantonese, card.cantonese)
                            row(.jyutping, card.jyutping)
                        }
                        row(.voice, String(localized: "Voice"))
                    }
                    Section("Meaning") {
                        row(.english, card.english(settings: settings))
                        row(.mandarin, card.mandarin(settings: settings))
                        row(.pinyin, card.mandarin(settings: settings).isEmpty ? "" : card.pinyin)
                        row(.note, card.note(settings: settings))
                    }
                    Button("Remove Report", role: .destructive) {
                        app.stored = app.stored.report(key: card.key, problem: nil)
                        dismiss()
                    }
                }
                .listRowBackground(settings.look.row)
            }
            .ground(settings.look)
            .tint(.red)
            .navigationTitle("What Is Wrong?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done", systemImage: "checkmark") { dismiss() } } }
        }
    }

    private func wrong(_ part: Part) -> Binding<Bool> {
        Binding { app.stored.problems[card.key]?.parts.contains(part) ?? false } set: { _ in app.mark(card, part) }
    }

    private func chip(_ field: Field, _ at: Int, _ text: String, font: Font) -> some View {
        let isWrong = wrong(Part(field: field, at: KotlinInt(value: Int32(at))))
        return Toggle(isOn: isWrong) { Text(text).font(font) }.toggleStyle(.button).tint(isWrong.wrappedValue ? .red : .primary)
    }

    @ViewBuilder private func row(_ field: Field, _ text: String) -> some View {
        if !text.isEmpty { Toggle(isOn: wrong(Part(field: field, at: nil))) { Text(text) } }
    }
}
