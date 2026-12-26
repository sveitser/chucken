import SwiftUI

/// Every card, with the removed ones first, where they can be found again.
struct CardsView: View {
    @Environment(AppModel.self) private var app
    @State private var query = ""
    @State private var editing: UserCard?
    @State private var deleting: UserCard?

    var body: some View {
        let removed = app.stored.removed
        let found = app.cards.filter { $0.matches(query: query.trimmingCharacters(in: .whitespaces)) }
        let own = Set(app.own.map(\.key))
        NavigationStack {
            List {
                Group {
                    section("Removed", found.filter { removed.contains($0.key) })
                    section("Your Cards", found.filter { own.contains($0.key) && !removed.contains($0.key) })
                    section("Deck", found.filter { !own.contains($0.key) && !removed.contains($0.key) })
                }
                .listRowBackground(app.settings.look.row)
            }
            .ground(app.settings.look)
            .overlay { if found.isEmpty { ContentUnavailableView.search(text: query) } }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always))
            .navigationTitle("Cards")
            .toolbar { Button("Add Card", systemImage: "plus") { editing = UserCard(id: 0, english: "", simplified: "", traditional: "", pinyin: "", cantonese: "", jyutping: "") } }
            .sheet(item: $editing) { EditView(card: $0) }
            .confirmationDialog("Delete this card?", isPresented: Binding { deleting != nil } set: { if !$0 { deleting = nil } }, titleVisibility: .visible, presenting: deleting) { card in
                Button("Delete", role: .destructive) { app.delete(card) }
            } message: { _ in
                Text("Its review history goes too.")
            }
        }
    }

    @ViewBuilder private func section(_ title: LocalizedStringKey, _ cards: [Card]) -> some View {
        if !cards.isEmpty { Section(title) { ForEach(cards) { row($0) } } }
    }

    private func row(_ card: Card) -> some View {
        let settings = app.settings
        let own = app.own.first { $0.key == card.key }
        let removed = app.stored.removed.contains(card.key)
        return Button { app.speak(card, .cantonese) } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(card.cantonese).font(settings.font.han(20))
                Text(Romanization.shared.show(jyutping: card.jyutping, yale: settings.yale)).font(.subheadline).foregroundStyle(settings.look.accent)
                Text([card.english(settings: settings), card.mandarin(settings: settings)].filter { !$0.isEmpty }.joined(separator: " · "))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
        }
        .tint(.primary)
        .accessibilityHint("Plays Cantonese")
        .swipeActions {
            if removed {
                Button("Put Back", systemImage: "arrow.uturn.backward") { app.study.setRemoved(card, false) }.tint(.green)
            } else {
                Button("Remove", systemImage: "minus.circle") { app.study.setRemoved(card, true) }.tint(.orange)
            }
            if let own { Button("Edit", systemImage: "pencil") { editing = own }.tint(.blue) }
        }
        .contextMenu {
            CopyButtons(texts: card.texts(lang: .cantonese, settings: settings) + card.texts(lang: .mandarin, settings: settings))
            if let own {
                Divider()
                Button("Edit", systemImage: "pencil") { editing = own }
                Button("Delete", systemImage: "trash", role: .destructive) { deleting = own }
            }
        }
    }
}

extension UserCard: @retroactive Identifiable {}

struct EditView: View {
    let card: UserCard

    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var english: String
    @State private var mandarin: String
    @State private var pinyin: String
    @State private var cantonese: String
    @State private var jyutping: String

    init(card: UserCard) {
        self.card = card
        english = card.english
        mandarin = card.simplified
        pinyin = card.pinyin
        cantonese = card.cantonese
        jyutping = card.jyutping
    }

    var body: some View {
        NavigationStack {
            Form {
                Group {
                    Section("Cantonese") {
                        TextField("Characters", text: $cantonese, axis: .vertical)
                        TextField("Jyutping, like nei5 hou2", text: $jyutping, axis: .vertical).textInputAutocapitalization(.never).autocorrectionDisabled()
                    }
                    Section("English") { TextField("English", text: $english, axis: .vertical) }
                    Section {
                        TextField("Simplified characters", text: $mandarin, axis: .vertical)
                        TextField("Pinyin", text: $pinyin, axis: .vertical).textInputAutocapitalization(.never).autocorrectionDisabled()
                    } header: {
                        Text("Mandarin")
                    } footer: {
                        Text("Leave the pinyin empty to have it filled in.")
                    }
                }
                .listRowBackground(app.settings.look.row)
            }
            .ground(app.settings.look)
            .navigationTitle(card.id == 0 ? "New Card" : "Edit Card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel", systemImage: "xmark") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save", systemImage: "checkmark", action: save).disabled(cantonese.trimmed.isEmpty || english.trimmed.isEmpty && mandarin.trimmed.isEmpty)
                }
            }
        }
    }

    private func save() {
        app.save(
            UserCard(
                // The time is a number that no card had before.
                id: card.id == 0 ? Int64(Date.now.timeIntervalSince1970 * 1000) : card.id,
                english: english.trimmed,
                simplified: mandarin.trimmed,
                traditional: mandarin.trimmed.traditional,
                pinyin: pinyin.trimmed.isEmpty ? mandarin.trimmed.pinyin : pinyin.trimmed,
                cantonese: cantonese.trimmed,
                jyutping: jyutping.lowercased().split(whereSeparator: \.isWhitespace).joined(separator: " ")
            )
        )
        dismiss()
    }
}

extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    /// From simplified characters.
    var traditional: String { applyingTransform(StringTransform("Hans-Hant"), reverse: false) ?? self }
    var pinyin: String { applyingTransform(.mandarinToLatin, reverse: false) ?? "" }
}
