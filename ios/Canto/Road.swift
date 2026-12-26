import AVFoundation
import MediaPlayer
import Observation

/// Plays one card after another without a hand on the phone, also while it is locked.
@MainActor @Observable final class Road {
    private(set) var card: Card?
    private(set) var playing = false
    /// It paused by itself, as nothing could be played.
    private(set) var silent = false

    @ObservationIgnored private unowned let app: AppModel
    @ObservationIgnored private var cards: [Card] = []
    @ObservationIgnored private var at = 0
    @ObservationIgnored private var task: Task<Void, any Error>?
    /// Something else needed the speaker for a moment, like a call or the navigation.
    @ObservationIgnored private var interrupted = false
    @ObservationIgnored private let silence = try? AVAudioPlayer(data: Road.silence)

    init(_ app: AppModel) {
        self.app = app
        let controls = MPRemoteCommandCenter.shared()
        on(controls.playCommand) { $0.play() }
        on(controls.pauseCommand) { $0.pause() }
        on(controls.togglePlayPauseCommand) { $0.playing ? $0.pause() : $0.play() }
        on(controls.nextTrackCommand) { $0.skip(1) }
        on(controls.previousTrackCommand) { $0.skip(-1) }
        watchAudio()
    }

    func play() {
        if cards.isEmpty { cards = order() }
        guard !cards.isEmpty else { return }
        interrupted = false
        silent = false
        playing = true
        task?.cancel()
        app.speaker.use(alone: true)
        silence?.numberOfLoops = -1
        silence?.play()
        task = Task { try await run() }
    }

    func pause() {
        guard playing else { return }
        task?.cancel()
        playing = false
        app.speaker.stop()
        silence?.pause()
        show()
    }

    /// Before other cards are to be played.
    func forget() {
        pause()
        cards = []
        at = 0
        card = nil
        show()
    }

    func skip(_ by: Int) {
        guard !cards.isEmpty else { return }
        at = (at + by + cards.count) % cards.count
        card = cards[at]
        if playing { play() } else { show() }
    }

    /// The cards you have met come first, mixed, then the new ones in their order.
    private func order() -> [Card] {
        let (settings, removed) = (app.settings, app.stored.removed)
        let met = Set(app.write { try $0.reviews() }.map(\.cardKey))
        return RoadKt.roadOrder(cards: app.cards.filter { settings.studies(card: $0) && !removed.contains($0.key) }, met: met, random: KotlinRandom.Default.shared)
    }

    private func run() async throws {
        var unheard = 0
        while true {
            let card = cards[at]
            self.card = card
            show()
            var heard = false
            // Read for every card, so a change made on the way counts from the next one.
            for (i, lang) in app.settings.road.enumerated() {
                if i > 0 { try await Task.sleep(for: .seconds(1)) }
                if await app.say(card, lang) { heard = true }
                try Task.checkCancellation()
            }
            // One card without sound may be a card of your own with one side left empty.
            unheard = heard ? 0 : unheard + 1
            if unheard == 3 {
                pause()
                silent = true
                return
            }
            try await Task.sleep(for: .seconds(2))
            at = (at + 1) % cards.count
        }
    }

    /// Tells the lock screen.
    private func show() {
        MPNowPlayingInfoCenter.default().nowPlayingInfo = card.map {
            [
                MPMediaItemPropertyTitle: $0.cantonese,
                MPMediaItemPropertyArtist: $0.english,
                MPNowPlayingInfoPropertyPlaybackRate: playing ? 1.0 : 0.0,
            ]
        }
    }

    private func on(_ command: MPRemoteCommand, _ action: @escaping @MainActor @Sendable (Road) -> Void) {
        command.addTarget { @Sendable [weak self] _ in
            Task { @MainActor [weak self] in if let self { action(self) } }
            return .success
        }
    }

    /// Calls and the navigation interrupt it, and pulling out the headphones ends it.
    private func watchAudio() {
        let center = NotificationCenter.default
        center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            let type = (note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt).flatMap { AVAudioSession.InterruptionType(rawValue: $0) }
            let options = AVAudioSession.InterruptionOptions(rawValue: note.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0)
            MainActor.assumeIsolated {
                guard let self else { return }
                if type == .began, self.playing {
                    self.pause()
                    self.interrupted = true
                } else if type == .ended, self.interrupted, options.contains(.shouldResume) {
                    self.play()
                }
            }
        }
        center.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] note in
            let reason = (note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt).flatMap { AVAudioSession.RouteChangeReason(rawValue: $0) }
            if reason == .oldDeviceUnavailable { MainActor.assumeIsolated { self?.pause() } }
        }
    }

    /// A second of it, as a WAV file. It plays all along, as iOS puts an app to sleep in the pauses between the cards.
    private static let silence: Data = {
        let size: UInt32 = 16_000
        var file = Data()
        func add(_ value: some FixedWidthInteger) { withUnsafeBytes(of: value.littleEndian) { file.append(contentsOf: $0) } }
        file.append(contentsOf: "RIFF".utf8)
        add(36 + size)
        file.append(contentsOf: "WAVEfmt ".utf8)
        add(UInt32(16))
        // Uncompressed, one channel, 8000 samples a second of two bytes each.
        add(UInt16(1))
        add(UInt16(1))
        add(UInt32(8_000))
        add(size)
        add(UInt16(2))
        add(UInt16(16))
        file.append(contentsOf: "data".utf8)
        add(size)
        file.append(Data(count: Int(size)))
        return file
    }()
}
