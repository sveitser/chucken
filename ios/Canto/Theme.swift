import SwiftUI

extension Color {
    /// As on Android: pink for Cantonese, cyan for Mandarin and English.
    static let cantonesePanel = Color(light: 0xFFC4EA, dark: 0x451239)
    static let cantoneseInk = Color(light: 0x3B002C, dark: 0xFFC4EA)
    static let mandarinPanel = Color(light: 0xA8F4FF, dark: 0x06373F)
    static let mandarinInk = Color(light: 0x00323A, dark: 0xB5F6FF)
    static let accent = Color(light: 0xA3097B, dark: 0xD63FA8)

    fileprivate init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { $0.userInterfaceStyle == .dark ? UIColor(dark) : UIColor(light) })
    }
}

private extension UIColor {
    convenience init(_ hex: UInt32) {
        func part(_ value: UInt32) -> CGFloat { CGFloat(value & 0xFF) / 255 }
        self.init(red: part(hex >> 16), green: part(hex >> 8), blue: part(hex), alpha: 1)
    }
}

extension Lang {
    var panel: Color { self == .cantonese ? .cantonesePanel : .mandarinPanel }
    var ink: Color { self == .cantonese ? .cantoneseInk : .mandarinInk }
}

/// Characters in the colour of their tone: Mandarin's neutral tone, then the six of Cantonese, in the hues of Pleco.
enum Tone {
    /// In light and in dark mode.
    private static let hues: [(UInt32, UInt32)] = [
        (0x6E686C, 0xB0ABB3), (0x008091, 0x4FE0F0), (0x5A8000, 0xBDEE62), (0x4968EF, 0x84AEFF), (0xC2185B, 0xFF6884), (0x00580A, 0x36B055), (0x512DA8, 0xB87CFF),
    ]
    private static let colors = hues.map { Color(light: $0.0, dark: $0.1) }

    static func cantonese(_ text: String, _ jyutping: String, _ settings: Settings) -> AttributedString {
        color(text, settings.toneColors ? Romanization.shared.tones(text: text, jyutping: jyutping) : nil) { $0 }
    }

    /// Mandarin's tones look like the Cantonese ones of the same melody, its low third like the sixth.
    static func mandarin(_ text: String, _ pinyin: String, _ settings: Settings) -> AttributedString {
        color(text, settings.toneColors ? Romanization.shared.mandarinTones(text: text, pinyin: pinyin) : nil) { $0 == 3 ? 6 : $0 }
    }

    /// Letters have no tone, and a card typed by hand may have readings that do not fit.
    private static func color(_ text: String, _ tones: [Any]?, _ index: (Int) -> Int) -> AttributedString {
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
