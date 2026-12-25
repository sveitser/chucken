import SwiftUI

/// The colours of a theme. As on Android, Cantonese has one panel, and Mandarin and English share the other.
struct Look {
    /// The ground, and the rows of a list on it. Neon has none: it sits on the system's own.
    var page: Color?
    var row: Color?
    let cantonesePanel: Color
    let cantoneseInk: Color
    let mandarinPanel: Color
    let mandarinInk: Color
    let accent: Color
    /// On a button filled with the accent.
    let onAccent: Color
    let tick: Color
    let cross: Color
    /// In the hues of Pleco: Mandarin's neutral tone, then the six of Cantonese.
    let tones: [Color]

    func panel(_ lang: Lang) -> Color { lang == .cantonese ? cantonesePanel : mandarinPanel }
    func ink(_ lang: Lang) -> Color { lang == .cantonese ? cantoneseInk : mandarinInk }

    private static let neon = Look(
        cantonesePanel: Color(light: 0xFFC4EA, dark: 0x451239), cantoneseInk: Color(light: 0x3B002C, dark: 0xFFC4EA),
        mandarinPanel: Color(light: 0xA8F4FF, dark: 0x06373F), mandarinInk: Color(light: 0x00323A, dark: 0xB5F6FF),
        accent: Color(light: 0xA3097B, dark: 0xD63FA8), onAccent: .white, tick: .green, cross: .red,
        tones: [
            (0x6E686C, 0xB0ABB3), (0x008091, 0x4FE0F0), (0x5A8000, 0xBDEE62), (0x4968EF, 0x84AEFF), (0xC2185B, 0xFF6884), (0x00580A, 0x36B055), (0x512DA8, 0xB87CFF),
        ].map { Color(light: $0.0, dark: $0.1) }
    )

    /// By the name of the theme, shared with Android. Just `Dictionary` would be the one of Cantonese words.
    private static let published = Swift.Dictionary(uniqueKeysWithValues: ColorTheme.entries.compactMap { theme -> (String, Look)? in
        guard let light = theme.accents(dark: false), let dark = theme.accents(dark: true) else { return nil }
        func color(_ part: (Accents) -> Int64) -> Color { Color(light: part(light), dark: part(dark)) }
        return (theme.name, Look(
            page: color(\.page), row: color(\.raised),
            cantonesePanel: color(\.cantonesePanel), cantoneseInk: color(\.ink), mandarinPanel: color(\.mandarinPanel), mandarinInk: color(\.ink),
            accent: color(\.cantonese), onAccent: color(\.page), tick: color(\.tick), cross: color(\.cross),
            tones: light.tones.indices.map { tone in color { $0.tones[tone].int64Value } }
        ))
    })

    static func of(_ theme: ColorTheme) -> Look { published[theme.name] ?? neon }
}

extension Settings {
    var look: Look { .of(colors) }
}

extension ColorTheme {
    /// iOS has no colours taken from the wallpaper, as Android's `phone` has.
    static let choices = entries.filter { $0 != .phone }

    var label: String {
        switch name {
        case "Neon", "Phone": String(localized: "Neon")
        case "RosePine": "Rosé Pine"
        default: name
        }
    }
}

extension View {
    /// Puts a list on the theme's ground. Its rows take their colour with `listRowBackground`.
    func ground(_ look: Look) -> some View {
        scrollContentBackground(look.page == nil ? .automatic : .hidden).background(look.page ?? .clear)
    }
}

private extension Color {
    init(light: Int64, dark: Int64) {
        self.init(uiColor: UIColor { $0.userInterfaceStyle == .dark ? UIColor(dark) : UIColor(light) })
    }
}

private extension UIColor {
    convenience init(_ hex: Int64) {
        func part(_ value: Int64) -> CGFloat { CGFloat(value & 0xFF) / 255 }
        self.init(red: part(hex >> 16), green: part(hex >> 8), blue: part(hex), alpha: 1)
    }
}

/// Characters in the colour of their tone.
enum Tone {
    static func cantonese(_ text: String, _ jyutping: String, _ settings: Settings) -> AttributedString {
        color(text, settings.toneColors ? Romanization.shared.tones(text: text, jyutping: jyutping) : nil, settings.look.tones) { $0 }
    }

    /// Mandarin's tones look like the Cantonese ones of the same melody, its low third like the sixth.
    static func mandarin(_ text: String, _ pinyin: String, _ settings: Settings) -> AttributedString {
        color(text, settings.toneColors ? Romanization.shared.mandarinTones(text: text, pinyin: pinyin) : nil, settings.look.tones) { $0 == 3 ? 6 : $0 }
    }

    /// Letters have no tone, and a card typed by hand may have readings that do not fit.
    private static func color(_ text: String, _ tones: [Any]?, _ colors: [Color], _ index: (Int) -> Int) -> AttributedString {
        var result = AttributedString(text)
        for (place, tone) in zip(Romanization.shared.tokens(text: text), tones ?? []) {
            guard let tone = tone as? Int, colors.indices.contains(tone),
                let range = Range(NSRange(location: Int(place.first), length: Int(place.last - place.first) + 1), in: result)
            else { continue }
            result[range].foregroundColor = colors[index(tone)]
        }
        return result
    }
}

/// Whose form of a character to draw. They differ between places that share the code.
enum Region: String { case hongKong = "HK", taiwan = "TC", mainland = "SC" }

extension CardFont {
    /// iOS has no serif Chinese font of its own.
    static let choices: [CardFont] = [.sans, .kai]

    var label: String { self == .kai ? "楷體" : "黑體" }

    func han(_ size: CGFloat, _ region: Region = .hongKong) -> Font {
        .custom(self == .kai ? "LXGWWenKaiTC-Bold" : "PingFang\(region.rawValue)-Semibold", size: size, relativeTo: .title)
    }
}
