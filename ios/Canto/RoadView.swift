import SwiftUI

/// Hands-free: the card being played, big buttons, and what to play.
struct RoadView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        NavigationStack {
            Group {
                if let card = app.road.card {
                    ScrollView {
                        CardPanels(card: card, front: app.settings.road[0].side, revealed: true, onPlay: { _ in app.road.play() })
                            .padding(.horizontal)
                            .id(card.key)
                    }
                    .scrollBounceBehavior(.basedOnSize)
                } else {
                    ContentUnavailableView(
                        "On the Road", systemImage: "headphones", description: Text("Plays card after card, also while the phone is locked.")
                    )
                }
            }
            .safeAreaInset(edge: .bottom) { controls.padding(.horizontal).padding(.vertical, 8).background(app.settings.look.page ?? Color(.systemBackground)) }
            .background(app.settings.look.page ?? .clear)
            .navigationTitle("On the Road")
            .navigationSubtitle(app.settings.topic?.label ?? "")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private var controls: some View {
        VStack(spacing: 14) {
            if app.road.silent { Text("Nothing could be played. Check the voices in Settings.").font(.callout).foregroundStyle(.red) }
            HStack(spacing: 28) {
                Button("Previous Card", systemImage: "backward.end.fill") { app.road.skip(-1) }.disabled(app.road.card == nil)
                Button { app.road.playing ? app.road.pause() : app.road.play() } label: {
                    Label(app.road.playing ? "Pause" : "Play", systemImage: app.road.playing ? "pause.fill" : "play.fill")
                        .foregroundStyle(app.settings.look.onAccent)
                }
                .font(.largeTitle)
                .buttonStyle(.borderedProminent)
                Button("Next Card", systemImage: "forward.end.fill") { app.road.skip(1) }.disabled(app.road.card == nil)
            }
            .font(.title)
            .labelStyle(.iconOnly)
            .buttonBorderShape(.circle)
            .buttonStyle(.bordered)
            .controlSize(.extraLarge)
            Playlist().dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        }
    }
}

/// The languages in the order they are played. Tap one to play it or not, drag it to move it.
private struct Playlist: View {
    @Environment(AppModel.self) private var app
    @GestureState private var drag: (lang: Lang, distance: CGFloat)?
    @State private var width: CGFloat = 1
    private let gap: CGFloat = 8

    var body: some View {
        let settings = app.settings
        let order = settings.roadOrder.filter { settings.speaks(lang: $0) }
        HStack(spacing: gap) {
            ForEach(Array(order.enumerated()), id: \.element) { i, lang in
                let plays = settings.road.contains(lang)
                let distance: CGFloat = drag?.lang == lang ? drag!.distance : 0
                Toggle(isOn: Binding { plays } set: { _ in app.change(settings.toggleRoad(lang: lang)) }) {
                    HStack(spacing: 4) {
                        if plays { Image(systemName: "checkmark").imageScale(.small) }
                        Text(lang.label).lineLimit(1).minimumScaleFactor(0.6)
                    }
                    .font(.subheadline.weight(.medium))
                    .frame(maxWidth: .infinity, minHeight: 28)
                }
                .tint(plays ? settings.look.accent : .secondary)
                .toggleStyle(.button)
                .buttonStyle(.bordered)
                .buttonBorderShape(.capsule)
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
                .offset(x: distance)
                .zIndex(distance == 0 ? 0 : 1)
                .highPriorityGesture(
                    DragGesture(coordinateSpace: .global)
                        .updating($drag) { value, drag, _ in drag = (lang, value.translation.width) }
                        .onEnded { move(order, i, to: i + places($0.translation.width)) }
                )
                .accessibilityActions {
                    if i > 0 { Button("Play Earlier") { move(order, i, to: i - 1) } }
                    if i < order.count - 1 { Button("Play Later") { move(order, i, to: i + 1) } }
                }
            }
        }
        .sensoryFeedback(.selection, trigger: order)
    }

    private func places(_ distance: CGFloat) -> Int { Int((distance / (width + gap)).rounded()) }

    private func move(_ order: [Lang], _ from: Int, to: Int) {
        var order = order
        order.insert(order.remove(at: from), at: min(max(to, 0), order.count))
        withAnimation { app.change(app.settings.orderRoad(order: order)) }
    }
}
