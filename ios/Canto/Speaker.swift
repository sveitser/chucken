import AVFoundation
import Observation

/// Plays the recordings, and the phone's voices for everything else.
@MainActor @Observable final class Speaker: NSObject {
    private(set) var speaking: Lang?
    /// The best first.
    private(set) var voices: [Lang: [AVSpeechSynthesisVoice]] = [:]

    @ObservationIgnored private let synthesizer = AVSpeechSynthesizer()
    @ObservationIgnored private var player: AVAudioPlayer?
    /// What is playing now: a recording or an utterance. The one before it may still report its end.
    @ObservationIgnored private var current: NSObject?
    @ObservationIgnored private var ended: CheckedContinuation<Bool, Never>?

    override init() {
        super.init()
        synthesizer.delegate = self
        refreshVoices()
    }

    /// Alone, it stops other apps and appears on the lock screen. Otherwise your music goes on beneath it.
    func use(alone: Bool) {
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio, options: alone ? [] : .mixWithOthers)
    }

    /// Says it to the end. False if there was nothing to hear, or if it was cut short.
    func say(_ text: String, _ lang: Lang, _ settings: Settings, recording: Data? = nil) async -> Bool {
        stop()
        if let recording, let player = try? AVAudioPlayer(data: recording, fileTypeHint: AVFileType.mp3.rawValue) {
            player.delegate = self
            player.enableRate = true
            player.rate = settings.speed
            guard player.play() else { return false }
            self.player = player
            current = player
        } else {
            guard !text.isEmpty, let voice = voice(lang, settings) else { return false }
            let utterance = AVSpeechUtterance(string: text)
            utterance.voice = voice
            utterance.rate = AVSpeechUtteranceDefaultSpeechRate * settings.speed
            current = utterance
            synthesizer.speak(utterance)
        }
        speaking = lang
        return await withCheckedContinuation { ended = $0 }
    }

    func stop() {
        player?.stop()
        synthesizer.stopSpeaking(at: .immediate)
        finish(heard: false)
    }

    private func finish(heard: Bool) {
        player = nil
        current = nil
        speaking = nil
        ended?.resume(returning: heard)
        ended = nil
    }

    private nonisolated func finished(_ sound: NSObject, heard: Bool) {
        let id = ObjectIdentifier(sound)
        Task { @MainActor in
            if let current, ObjectIdentifier(current) == id { finish(heard: heard) }
        }
    }

    /// Call when coming back to the app, as voices may have been downloaded meanwhile.
    func refreshVoices() {
        let all = AVSpeechSynthesisVoice.speechVoices()
        voices = [
            .cantonese: Self.sort(all, ["zh-HK"]),
            .mandarin: Self.sort(all, ["zh-CN", "zh-TW"]),
        ]
    }

    private static func sort(_ all: [AVSpeechSynthesisVoice], _ languages: [String]) -> [AVSpeechSynthesisVoice] {
        languages.flatMap { language in
            let usual = AVSpeechSynthesisVoice(language: language)?.identifier
            return all.filter { $0.language == language }.sorted {
                if $0.quality != $1.quality { return $0.quality.rawValue > $1.quality.rawValue }
                if $0.identifier == usual || $1.identifier == usual { return $0.identifier == usual }
                return $0.name < $1.name
            }
        }
    }

    /// The chosen voice if it is still there, else the best. For English it is the phone's own.
    func voice(_ lang: Lang, _ settings: Settings) -> AVSpeechSynthesisVoice? {
        if lang == .english { return AVSpeechSynthesisVoice(language: Locale.preferredLanguages.first { $0.hasPrefix("en-") } ?? "en-US") }
        let voices = voices[lang] ?? []
        return voices.first { $0.identifier == settings.voice(lang: lang) } ?? voices.first
    }

    /// Played when choosing a voice. The Cantonese is full of sounds that Hong Kong speakers vary.
    static func sample(_ lang: Lang) -> String {
        lang == .cantonese
            ? "你好呀！我係香港人，最鍾意食牛腩麵。你今晚得唔得閒，我哋一齊去旺角吖？"
            : "你好！今天天气真热，我们一会儿去吃牛肉面，好不好？"
    }
}

extension Speaker: AVAudioPlayerDelegate {
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully heard: Bool) { finished(player, heard: heard) }
}

extension Speaker: AVSpeechSynthesizerDelegate {
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) { finished(utterance, heard: true) }
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) { finished(utterance, heard: false) }
}
