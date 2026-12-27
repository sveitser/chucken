import AVFoundation
import CoreImage.CIFilterBuiltins
import Foundation
import Observation
import SwiftUI
import UIKit
import VisionKit

/// Keeps this phone the same as your other devices, if you want. The rules are shared with the other apps.
@MainActor @Observable final class PhoneSync {
    /// Nil when it is off.
    private(set) var state: SyncState?
    @ObservationIgnored private var sync: Sync?
    @ObservationIgnored private var finishing = UIBackgroundTaskIdentifier.invalid

    /// Only an app that keeps what it stores can be one of your devices, not one that runs a test.
    init(_ store: SyncStore, enabled: Bool) {
        guard enabled else { return }
        let sync = IosSyncKt.makeSync(store: store, shelf: Files()) { [weak self] new in
            // Kotlin calls this on the main thread.
            MainActor.assumeIsolated { self?.state = new }
        }
        self.sync = sync
        state = sync.state
    }

    /// What another device has to scan. Turns syncing on.
    func invite() -> String { sync?.invite() ?? "" }

    /// False if it is not the code of another device.
    func join(_ link: String) -> Bool { sync?.join(link: link) ?? false }

    /// What was sent stays there, for your other devices.
    func turnOff() { sync?.turnOff() }

    /// Something was stored on this phone.
    func changed() { sync?.changed() }

    func start() { sync?.start() }

    /// The app leaves the screen: iOS gives it half a minute to send what is new.
    func stop() {
        guard let sync else { return }
        sync.stop()
        guard state != nil else { return }
        finishing = UIApplication.shared.beginBackgroundTask { self.finish() }
        Task {
            _ = try? await sync.finish()
            finish()
        }
    }

    private func finish() {
        UIApplication.shared.endBackgroundTask(finishing)
        finishing = .invalid
    }
}

/// iOS may delete what is in the caches, and then it is read again.
private final class Files: NSObject, SyncShelf, @unchecked Sendable {
    private let folder = URL.cachesDirectory.appending(path: "sync")

    /// In the keychain, and never in a backup or on another phone: one set up from a backup of this one is another device.
    var group: String? {
        get {
            var found: CFTypeRef?
            guard SecItemCopyMatching(Self.item.merging([kSecReturnData: true]) { $1 } as CFDictionary, &found) == errSecSuccess, let data = found as? Data else { return nil }
            return String(decoding: data, as: UTF8.self)
        }
        set {
            SecItemDelete(Self.item as CFDictionary)
            guard let newValue else { return }
            SecItemAdd(Self.item.merging([kSecValueData: Data(newValue.utf8), kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]) { $1 } as CFDictionary, nil)
        }
    }

    private static var item: [CFString: Any] { [kSecClass: kSecClassGenericPassword, kSecAttrService: "dev.canto.sync", kSecAttrAccount: "group"] }

    func get(name: String) async throws -> String? { try? String(contentsOf: folder.appending(path: name), encoding: .utf8) }

    func put(name: String, text: String) async throws {
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try? text.write(to: folder.appending(path: name), atomically: true, encoding: .utf8)
    }

    func keep(names: Set<String>) async throws {
        for file in (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] where !names.contains(file.lastPathComponent) {
            try? FileManager.default.removeItem(at: file)
        }
    }
}

struct SyncSection: View {
    @Environment(AppModel.self) private var app
    @State private var code: Code?
    @State private var scans = false

    private struct Code: Identifiable {
        let id: String
        /// Devices seen before.
        let others: Int32
    }

    var body: some View {
        let state = app.sync.state
        Section {
            LabeledContent("Keep your devices the same") { if let state { Text(message(state)) } }
            // Sheets go on their buttons: a Form applies a Section's modifiers to every row, so each row presents the sheet and it closes.
            Button("Show a Code", systemImage: "qrcode") { code = Code(id: app.sync.invite(), others: state?.others ?? 0) }
                .sheet(item: $code) { CodeView(link: $0.id, connected: (app.sync.state?.others ?? 0) > $0.others).presentationDetents([.medium, .large]) }
            Button("Scan a Code", systemImage: "qrcode.viewfinder") { scans = true }
                .sheet(isPresented: $scans) { ScanView() }
            if state != nil { Button("Stop Syncing", role: .destructive) { app.sync.turnOff() } }
        } header: {
            Text("Sync")
        } footer: {
            Text("Connect them once with a code. After that it happens by itself. No account, and nobody else can read it.")
        }
    }

    private func message(_ state: SyncState) -> LocalizedStringKey {
        switch state.problem {
        case nil: state.done ? "Up to date" : "Syncing"
        case .some(.offline): "No connection. It goes on by itself."
        default: "That did not work. It tries again by itself."
        }
    }
}

private struct CodeView: View {
    let link: String
    let connected: Bool

    var body: some View {
        if connected {
            ContentUnavailableView("Connected", systemImage: "checkmark.circle")
        } else {
            ScrollView {
                VStack(spacing: 16) {
                    // Black on white in dark mode, too, as not every camera reads it the other way around.
                    if let image { Image(uiImage: image).interpolation(.none).resizable().scaledToFit().padding(20).background(.white, in: .rect(cornerRadius: 16)).frame(maxWidth: 300).accessibilityLabel("Show a Code") }
                    Text("In the app on your other device, go to Settings and Scan a Code. To use the web app there, scan this with the phone's camera. Do not show it to anyone else: with it they can read your progress.")
                }
                .padding(24)
            }
        }
    }

    private var image: UIImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(link.utf8)
        filter.correctionLevel = "M"
        return filter.outputImage.flatMap { CIContext().createCGImage($0, from: $0.extent) }.map { UIImage(cgImage: $0) }
    }
}

private struct ScanView: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var allowed: Bool?
    @State private var wrong = false

    var body: some View {
        NavigationStack {
            Group {
                if allowed == true && DataScannerViewController.isSupported {
                    Scanner { if app.sync.join($0) { dismiss() } else { wrong = true } }
                        .overlay(alignment: .bottom) {
                            Text(wrong ? "That is not a code from Chucken." : "On your other device, go to Settings and Show a Code.").padding().background(.regularMaterial, in: .rect(cornerRadius: 16)).padding()
                        }
                } else if allowed != nil {
                    ContentUnavailableView("No Camera", systemImage: "camera", description: Text("Chucken needs the camera to scan the code. You can allow it in the phone's settings."))
                } else {
                    Color.clear
                }
            }
            .navigationTitle("Scan a Code")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
        .task { allowed = await AVCaptureDevice.requestAccess(for: .video) }
    }
}

private struct Scanner: UIViewControllerRepresentable {
    let onText: (String) -> Void

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let scanner = DataScannerViewController(recognizedDataTypes: [.barcode(symbologies: [.qr])], isHighlightingEnabled: true)
        scanner.delegate = context.coordinator
        try? scanner.startScanning()
        return scanner
    }

    func updateUIViewController(_ scanner: DataScannerViewController, context: Context) { context.coordinator.onText = onText }

    static func dismantleUIViewController(_ scanner: DataScannerViewController, coordinator: Coordinator) { scanner.stopScanning() }

    func makeCoordinator() -> Coordinator { Coordinator(onText: onText) }

    @MainActor final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        var onText: (String) -> Void

        init(onText: @escaping (String) -> Void) { self.onText = onText }

        func dataScanner(_ dataScanner: DataScannerViewController, didAdd addedItems: [RecognizedItem], allItems: [RecognizedItem]) {
            for case .barcode(let code) in addedItems { if let text = code.payloadStringValue { onText(text) } }
        }
    }
}
