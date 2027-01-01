import SwiftUI

/// A card: its front, and below it the answer once that shows. Tapping a language plays it, and holding it offers to copy.
struct CardPanels: View {
    let card: Card
    let front: Lang
    let revealed: Bool
    let onPlay: (Lang) -> Void
    /// Given the syllable tapped, once the answer shows.
    var onLookUp: ((Int) -> Void)?
    /// Asks for a tone, which does not show until one is chosen.
    var practice: TonePractice?
    /// What of the Cantonese does not show before the answer does.
    var faded: Faded?

    /// Nothing shows, as the question is what is heard.
    var onlyHeard = false
    /// What to show under the front.
    var under: String?

    @Environment(AppModel.self) private var app

    /// Syllables that are heard too. They get narrower if there is little room.
    private func others(_ count: Int32) -> some View {
        ForEach(0..<Int(count), id: \.self) { _ in RoundedRectangle(cornerRadius: 12).frame(maxWidth: 44, maxHeight: 44).opacity(0.2) }
    }

    var body: some View {
        VStack(spacing: 6) {
            panel(front)
            if revealed {
                panel(front.other).transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
    }

    private var told: Bool { practice == nil || practice?.picked != nil }

    private func panel(_ lang: Lang) -> some View {
        let settings = app.settings
        let speaks = settings.speaks(lang: lang)
        let speaking = app.speaker.speaking?.side == lang
        let stage = lang == .cantonese && !revealed ? faded : nil
        let ear = onlyHeard || stage?.shows == .sound
        return VStack(alignment: .leading, spacing: 14) {
            if ear {
                // How a word is read without its tone, and that there are others around it.
                if let question = practice?.question, question.drill == .words {
                    HStack(spacing: 12) {
                        let around = question.around(settings: settings)
                        others(around?.before ?? 0)
                        Text(question.toneless(yale: settings.yale)).font(.system(size: 54, weight: .semibold)).fixedSize()
                        others(around?.after ?? 0)
                    }
                    .frame(maxWidth: .infinity)
                }
                Image(systemName: "speaker.wave.2.fill")
                    .font(.system(size: 72))
                    .symbolEffect(.variableColor.iterative, isActive: speaking)
                    .foregroundStyle(settings.look.panel(lang))
                    .frame(width: 176, height: 176)
                    .background(settings.look.ink(lang), in: .circle)
                    .frame(maxWidth: .infinity)
                    .accessibilityLabel("Sound Only")
            } else if lang == .cantonese {
                CantoneseText(card: card, settings: settings, onLookUp: revealed ? onLookUp : nil, asked: told ? practice?.question?.shown : practice?.question, told: told, faded: faded, revealed: revealed)
            } else {
                MandarinText(card: card, settings: settings)
            }
            if let under { Text(under).font(.title3) }
            if lang != front, !card.note(settings: settings).isEmpty {
                Text(card.note(settings: settings)).font(.callout)
            }
        }
        .padding(24)
        .padding(.bottom, stage == nil ? 0 : 28)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .overlay(alignment: .bottomLeading) { if let stage { Stage(faded: stage).padding(.leading, 24).padding(.bottom, 20) } }
        .overlay(alignment: .bottomTrailing) {
            if speaks, !ear {
                Image(systemName: "speaker.wave.2.fill")
                    .symbolEffect(.variableColor.iterative, isActive: speaking)
                    .opacity(speaking ? 1 : 0.4)
                    .padding(18)
            }
        }
        .foregroundStyle(settings.look.ink(lang))
        .background(settings.look.panel(lang), in: .rect(cornerRadius: 28))
        .contentShape(.rect(cornerRadius: 28))
        .contextMenu { CopyButtons(texts: onlyHeard || stage.map { $0.shows != .everything } == true ? [] : told ? card.texts(lang: lang, settings: settings) : [card.cantonese]) }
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

/// How much is left to read, as a bar and in words.
private struct Stage: View {
    let faded: Faded

    var body: some View {
        HStack(spacing: 12) {
            Capsule().strokeBorder(lineWidth: 2)
                .overlay(alignment: .leading) { Capsule().frame(width: 72 * CGFloat(faded.left)) }
                .frame(width: 72, height: 10)
                .accessibilityHidden(true)
            Text(says).font(.subheadline).fontWeight(.medium)
        }
    }

    private var says: LocalizedStringKey {
        switch faded.shows {
        case .most: "Some Is Hidden"
        case .little: "Most Is Hidden"
        case .sound: "Sound Only"
        default: "Everything Shows"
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
    var asked: ToneQuestion?
    var told = true
    var faded: Faded?
    var revealed = false

    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let size = characterSize(card.cantonese.count, of: [60, 46, 38, 32])
        if let syllables = Romanization.shared.align(text: card.cantonese, jyutping: card.jyutping, yale: false) {
            Flow {
                ForEach(Array(syllables.enumerated()), id: \.offset) { i, syllable in
                    let reading = Romanization.shared.show(jyutping: syllable.reading, yale: settings.yale)
                    let asked = asked.flatMap { Int($0.at) == i ? $0 : nil }
                    let open = told ? nil : asked?.open(yale: settings.yale)
                    let toneless = open != nil || hides(faded?.tones, i)
                    let gone = hides(faded?.characters, i)
                    let muted = hides(faded?.readings, i)
                    VStack(spacing: 2) {
                        Text(toneless ? AttributedString(syllable.text) : Tone.cantonese(syllable.text, syllable.reading, settings)).font(settings.font.han(size))
                            .opacity(gone ? 0 : 1)
                            .background { if gone { RoundedRectangle(cornerRadius: size * 0.2).fill(.foreground.opacity(0.15)).padding(.vertical, size * 0.08) } }
                        // As wide before the answer as after it, so that nothing moves.
                        ZStack {
                            Text(open ?? (toneless ? Romanization.shared.toneless(syllable: syllable.reading, yale: settings.yale) : reading)).opacity(muted ? 0 : 1)
                            if muted { Capsule().fill(.foreground.opacity(0.15)).frame(width: 32, height: 9) }
                            if let asked { Text(told ? asked.open(yale: settings.yale) : reading).hidden() }
                        }
                        .font(size > 40 ? .body : .subheadline).fontWeight(.medium)
                    }
                    .fixedSize()
                    .background { if asked != nil || wasHidden(i) { RoundedRectangle(cornerRadius: 12).fill(ground).padding(-4) } }
                    .contentShape(.rect)
                    // Letters are not in the dictionary. Tapping those still plays.
                    .gesture(TapGesture().onEnded { onLookUp?(i) }, isEnabled: onLookUp != nil && !syllable.reading.isEmpty)
                }
            }
            .accessibilityElement()
            .accessibilityLabel(syllables.enumerated().map { hides(faded?.characters, $0) ? "…" : $1.text }.joined())
        } else {
            Text(card.cantonese).font(settings.font.han(size))
            Text(Romanization.shared.show(jyutping: card.jyutping, yale: settings.yale)).font(.title3)
        }
    }

    private func has(_ places: Set<KotlinInt>?, _ i: Int) -> Bool { places?.contains(KotlinInt(int: Int32(i))) == true }

    private func hides(_ places: Set<KotlinInt>?, _ i: Int) -> Bool { !revealed && has(places, i) }

    /// The answer marks what was hidden, unless that was everything.
    private func wasHidden(_ i: Int) -> Bool { revealed && faded?.shows != .sound && has(faded?.characters, i) }

    /// Marks the character asked for. Once told, its colour is easy to read on it.
    private var ground: Color {
        if !told { return settings.look.cantoneseInk.opacity(0.14) }
        return scheme == .dark ? .black.opacity(0.35) : .white.opacity(0.55)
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
