import SwiftUI

/// A card: its front, and below it the answer once that shows. Tapping a language plays it, and holding it offers to copy.
struct CardPanels: View {
    let card: Card
    let front: Lang
    let revealed: Bool
    let onPlay: (Lang) -> Void
    /// Given the syllable tapped, once the answer shows.
    var onLookUp: ((Int) -> Void)?

    @Environment(AppModel.self) private var app

    var body: some View {
        VStack(spacing: 6) {
            panel(front)
            if revealed {
                panel(front.other).transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
    }

    private func panel(_ lang: Lang) -> some View {
        let settings = app.settings
        let speaks = settings.speaks(lang: lang)
        let speaking = app.speaker.speaking?.side == lang
        return VStack(alignment: .leading, spacing: 14) {
            if lang == .cantonese {
                CantoneseText(card: card, settings: settings, onLookUp: revealed ? onLookUp : nil)
            } else {
                MandarinText(card: card, settings: settings)
            }
            if lang != front, !card.note(settings: settings).isEmpty {
                Text(card.note(settings: settings)).font(.callout)
            }
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .overlay(alignment: .bottomTrailing) {
            if speaks {
                Image(systemName: "speaker.wave.2.fill")
                    .symbolEffect(.variableColor.iterative, isActive: speaking)
                    .opacity(speaking ? 1 : 0.4)
                    .padding(18)
            }
        }
        .foregroundStyle(settings.look.ink(lang))
        .background(settings.look.panel(lang), in: .rect(cornerRadius: 28))
        .contentShape(.rect(cornerRadius: 28))
        .contextMenu { CopyButtons(texts: card.texts(lang: lang, settings: settings)) }
        .onTapGesture { if speaks { onPlay(lang) } }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(lang.name)
        .accessibilityAddTraits(speaks ? .isButton : [])
        .accessibilityHint(speaks ? Text("Plays \(lang.label)") : Text(verbatim: ""))
        .accessibilityActions {
            if lang == .cantonese, revealed, let onLookUp { Button("Look Up Words") { onLookUp(0) } }
        }
    }
}

struct CopyButtons: View {
    let texts: [String]

    var body: some View {
        ForEach(texts, id: \.self) { text in
            Button("Copy “\(text)”", systemImage: "doc.on.doc") { UIPasteboard.general.string = text }
        }
    }
}

/// Every character with its reading below it.
struct CantoneseText: View {
    let card: Card
    let settings: Settings
    let onLookUp: ((Int) -> Void)?

    var body: some View {
        let size = characterSize(card.cantonese.count, of: [60, 46, 38, 32])
        if let syllables = Romanization.shared.align(text: card.cantonese, jyutping: card.jyutping, yale: false) {
            Flow {
                ForEach(Array(syllables.enumerated()), id: \.offset) { i, syllable in
                    VStack(spacing: 2) {
                        Text(Tone.cantonese(syllable.text, syllable.reading, settings)).font(settings.font.han(size))
                        Text(Romanization.shared.show(jyutping: syllable.reading, yale: settings.yale)).font(size > 40 ? .body : .subheadline).fontWeight(.medium)
                    }
                    .fixedSize()
                    .contentShape(.rect)
                    // Letters are not in the dictionary. Tapping those still plays.
                    .gesture(TapGesture().onEnded { onLookUp?(i) }, isEnabled: onLookUp != nil && !syllable.reading.isEmpty)
                }
            }
            .accessibilityElement()
            .accessibilityLabel(card.cantonese)
        } else {
            Text(card.cantonese).font(settings.font.han(size))
            Text(Romanization.shared.show(jyutping: card.jyutping, yale: settings.yale)).font(.title3)
        }
    }
}

struct MandarinText: View {
    let card: Card
    let settings: Settings

    var body: some View {
        let mandarin = card.mandarin(settings: settings)
        let english = card.english(settings: settings)
        if !english.isEmpty { Text(english).font(english.count > 60 ? .title3 : .title2).fontWeight(.medium) }
        if !mandarin.isEmpty {
            VStack(alignment: .leading, spacing: 4) {
                Text(Tone.mandarin(mandarin, card.pinyin, settings)).font(settings.font.han(characterSize(mandarin.count, of: [48, 36, 28, 26]), mandarin == card.simplified ? .mainland : .taiwan))
                Text(card.pinyin).font(.title3)
            }
        }
    }
}

/// Short sentences get larger characters.
private func characterSize(_ count: Int, of sizes: [CGFloat]) -> CGFloat {
    switch count {
    case ...4: sizes[0]
    case ...12: sizes[1]
    case ...24: sizes[2]
    default: sizes[3]
    }
}
