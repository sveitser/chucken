import Foundation
import Observation

/// The deck's recordings. They are not part of the app, which fetches them from the dataset they come from when asked to.
@MainActor @Observable final class Recordings {
    /// Keys of the cards whose recording is here.
    private(set) var have: Set<String>
    private(set) var busy = false
    private(set) var failed = false
    let all: Int

    @ObservationIgnored let sounds: Sounds
    @ObservationIgnored private let clips: [(key: String, clip: Clip)]
    @ObservationIgnored private let files: [String: URL]
    private nonisolated static let folder = URL.applicationSupportDirectory.appending(path: "recordings")

    init(_ sounds: Sounds) {
        self.sounds = sounds
        clips = sounds.clips.map { ($0.key, $0.value) }.sorted { $0.0 < $1.0 }
        files = .init(uniqueKeysWithValues: self.clips.map { ($0.key, Self.folder.appending(path: $0.clip.file)) })
        all = self.clips.count
        let names = Set((try? FileManager.default.contentsOfDirectory(atPath: Self.folder.path)) ?? [])
        have = Set(self.clips.filter { names.contains($0.clip.file) }.map(\.key))
    }

    var missing: Int { all - have.count }

    /// Rounded up, so that a small rest is not 0.
    var missingMegabytes: Int { (clips.filter { !have.contains($0.key) }.reduce(0) { $0 + Int($1.clip.size) } + 999_999) / 1_000_000 }

    /// Also for a part of a recording.
    func file(_ card: Card) -> URL? { sounds.source(key: card.key).flatMap { have.contains($0) ? files[$0] : nil } }

    /// The syllables that are here.
    var snippets: [Snippet] { sounds.snippets.filter { have.contains($0.phrase.key) } }

    /// What to play for a card, as loud as the others, if it is here.
    func sound(_ card: Card) -> Data? {
        guard let file = file(card), let data = try? Data(contentsOf: file), !data.isEmpty else { return nil }
        return IosKt.playable(sounds: sounds, key: card.key, cut: data)
    }

    /// Fetches what is missing. What arrived stays, so trying again carries on from there.
    func download() async {
        guard !busy, missing > 0 else { return }
        busy = true
        failed = false
        defer {
            busy = false
            failed = missing > 0
        }
        prepareFolder()
        var rest = clips.filter { !have.contains($0.key) }.makeIterator()
        var failures = 0
        await withTaskGroup(of: String?.self) { group in
            func next() {
                guard let (key, clip) = rest.next() else { return }
                let file = Self.folder.appending(path: clip.file)
                group.addTask {
                    do {
                        try await Self.fetch(clip).write(to: file, options: .atomic)
                        return key
                    } catch {
                        return nil
                    }
                }
            }
            for _ in 0..<4 { next() }
            for await key in group {
                if let key { have.insert(key) } else { failures += 1 }
                // Without a connection there is no point in trying them all.
                if failures < 5 { next() }
            }
        }
    }

    /// Without recordings that have been cut anew since. They can be fetched again, so backups leave them out.
    private func prepareFolder() {
        var folder = Self.folder
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? folder.setResourceValues(values)
        let current = Set(files.values.map(\.lastPathComponent))
        for old in (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] where !current.contains(old.lastPathComponent) {
            try? FileManager.default.removeItem(at: old)
        }
    }

    /// Pinned, as the table of clips points into these files.
    private nonisolated static let dataset =
        URL(string: "https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia/resolve/085f1b282aa046b904851bf02c7c95d0e7a8d6d2/")!

    /// Takes one clip out of its big zip file and cuts it.
    nonisolated static func fetch(_ clip: Clip) async throws -> Data {
        var request = URLRequest(url: dataset.appending(path: clip.zip), timeoutInterval: 30)
        request.setValue("bytes=\(clip.start)-\(clip.start + Int64(clip.size) - 1)", forHTTPHeaderField: "Range")
        for attempt in 1...4 {
            var wait = 2 * attempt
            do {
                let (bytes, response) = try await URLSession.shared.bytes(for: request)
                let http = response as! HTTPURLResponse
                if http.statusCode == 206 {
                    let data = try await bytes.reduce(into: Data()) { $0.append($1) }
                    // Apple calls it zlib, but it is the bare format that zip files use.
                    return try IosKt.cutClip(clip: clip, mp3: (data as NSData).decompressed(using: .zlib) as Data)
                }
                bytes.task.cancel()
                // Too many requests, or trouble on their side. Anything else will not get better.
                guard http.statusCode == 429 || http.statusCode >= 500 else { break }
                if let after = http.value(forHTTPHeaderField: "Retry-After").flatMap(Int.init) { wait = min(max(after, 1), 60) }
            } catch is URLError {
                // The connection may come back.
            }
            if attempt < 4 { try await Task.sleep(for: .seconds(wait)) }
        }
        throw URLError(.badServerResponse)
    }
}
