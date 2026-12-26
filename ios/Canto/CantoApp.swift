import SwiftUI

@main
struct CantoApp: App {
    @State private var app = AppModel()
    @Environment(\.scenePhase) private var phase
    private var dark = false

    init() {
        #if DEBUG
        // The UI tests bring a backup, to have something to show, and choose the look.
        let test = ProcessInfo.processInfo.environment
        if let json = test["BACKUP"] { app.replace(with: try! Backup.companion.parse(text: json).upgraded()) }
        dark = test["DARK"] != nil
        #endif
    }

    var body: some Scene {
        WindowGroup {
            TabView {
                Tab("Study", systemImage: "rectangle.on.rectangle.angled") { HomeView() }
                Tab("On the Road", systemImage: "headphones") { RoadView() }
                Tab("Cards", systemImage: "list.bullet") { CardsView() }
                Tab("Stats", systemImage: "chart.bar") { StatsView() }
            }
            .tint(app.settings.look.accent)
            .preferredColorScheme(dark ? .dark : nil)
            .environment(app)
            .onChange(of: phase, initial: true) {
                switch phase {
                case .active:
                    app.resume()
                    app.sync.start()
                case .background: app.sync.stop()
                default: break
                }
            }
        }
    }
}
