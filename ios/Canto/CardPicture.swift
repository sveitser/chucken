import SwiftUI

/// A card with its answer as a PNG, to ask somebody about it. Only drawn once it is really shared.
struct CardPicture: Transferable {
    let card: Card
    let front: Lang
    let scheme: ColorScheme
    let app: AppModel

    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .png) { try await $0.png() }.suggestedFileName("Chucken.png")
    }

    @MainActor private func png() throws -> Data {
        let panels = CardPanels(card: card, front: front, revealed: true, onPlay: { _ in })
            .padding()
            .frame(width: 400)
            .background(app.settings.look.page ?? Color(.systemBackground))
            .environment(app)
            .environment(\.colorScheme, scheme)
        let renderer = ImageRenderer(content: panels)
        renderer.scale = 3
        guard let data = renderer.uiImage?.pngData() else { throw CocoaError(.fileWriteUnknown) }
        return data
    }
}
