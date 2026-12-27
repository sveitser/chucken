import XCTest

/// Walks through the app and keeps a picture of every screen.
@MainActor final class ScreenshotTests: XCTestCase {
    private lazy var app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false }

    func testLight() throws {
        try launch()
        shoot("home")
        app.buttons["start"].tap()
        shoot("question")
        app.buttons["Show Meaning"].tap()
        shoot("answer")
        app.buttons["More"].tap()
        app.buttons["Report a Problem"].tap()
        app.switches.firstMatch.tap()
        shoot("report")
        app.buttons["Done"].tap()
        app.buttons["Knew it"].tap()
        XCTAssert(app.buttons["Show Meaning"].waitForExistence(timeout: 5))
        app.buttons["Undo Last Grade"].tap()
        XCTAssert(app.buttons["Knew it"].waitForExistence(timeout: 5))
        app.navigationBars.buttons.firstMatch.tap()

        tab("On the Road")
        shoot("road-start")
        app.buttons["Play"].tap()
        XCTAssert(app.buttons["Pause"].waitForExistence(timeout: 5))
        shoot("road")
        app.buttons["Pause"].tap()
        let english = app.switches["English"]
        english.tap()
        let cantonese = app.switches["Cantonese"]
        english.press(forDuration: 0.1, thenDragTo: cantonese)
        XCTAssertLessThan(english.frame.minX, cantonese.frame.minX)
        shoot("road-english-first")

        tab("Cards")
        app.buttons["Add Card"].tap()
        shoot("new-card")
        app.buttons["Cancel"].tap()
        app.searchFields.firstMatch.tap()
        app.searchFields.firstMatch.typeText("dim sum")
        shoot("cards")
    }

    func testTones() throws {
        for dark in [false, true] {
            // Long enough for the picture.
            try launch(dark: dark, settings: #"{"name": "toneSeconds", "type": "float", "value": 3}"#)
            app.buttons["tones"].tap()
            XCTAssert(app.buttons["tone-1"].waitForExistence(timeout: 5))
            shoot("tones\(dark ? "-dark" : "")")
            app.buttons["tone-1"].tap()
            shoot("tones-told\(dark ? "-dark" : "")")
        }
    }

    func testLargeText() throws {
        try launch(arguments: ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityL"])
        shoot("large-home")
        app.buttons["start"].tap()
        app.buttons["Show Meaning"].tap()
        shoot("large-answer")
        app.navigationBars.buttons.firstMatch.tap()
        tab("On the Road")
        app.buttons["Play"].tap()
        shoot("large-road")
    }

    /// iOS suspends an app within seconds unless it goes on playing.
    func testRoadPlaysInTheBackground() throws {
        try launch()
        tab("On the Road")
        app.buttons["Play"].tap()
        XCTAssert(app.buttons["Pause"].waitForExistence(timeout: 5))
        XCUIApplication(bundleIdentifier: "com.apple.Preferences").launch()
        XCTAssert(app.wait(for: .runningBackground, timeout: 20))
        Thread.sleep(forTimeInterval: 30)
        // The state can come late on a busy Mac.
        XCTAssert(app.wait(for: .runningBackground, timeout: 10))
        app.activate()
        XCTAssert(app.buttons["Pause"].exists)
    }

    func testDark() throws {
        try launch(dark: true)
        shoot("dark-home")
        app.buttons["start"].tap()
        app.buttons["Show Meaning"].tap()
        shoot("dark-answer")
        app.navigationBars.buttons.firstMatch.tap()
        tab("Stats")
        shoot("dark-stats")
    }

    func testChinese() throws {
        try launch(language: "zh-Hant-HK")
        shoot("chinese-home")
        app.buttons["設定"].tap()
        shoot("chinese-settings")
        app.swipeUp()
        shoot("chinese-settings-end")
        app.buttons["完成"].tap()
        tab("統計")
        shoot("chinese-stats")
    }

    /// Tapping a character of the answer looks up its word.
    func testWords() throws {
        try launch(settings: #"{"name": "font", "type": "string", "value": "Kai"}"#)
        app.buttons["start"].tap()
        app.buttons["Show Meaning"].tap()
        // Between two characters it plays the card instead.
        for y in [0.45, 0.35, 0.55, 0.65] where !app.navigationBars["Words"].exists {
            app.buttons["Cantonese"].coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: y)).tap()
        }
        XCTAssert(app.navigationBars["Words"].waitForExistence(timeout: 10))
        shoot("words")
    }

    func testThemes() throws {
        for (theme, dark) in [("Gruvbox", false), ("Solarized", true), ("Catppuccin", true)] {
            try launch(dark: dark, settings: #"{"name": "colors", "type": "string", "value": "\#(theme)"}"#)
            shoot("\(theme)-home")
            app.buttons["start"].tap()
            shoot("\(theme)-question")
            app.buttons["Show Meaning"].tap()
            shoot("\(theme)-answer")
            app.navigationBars.buttons.firstMatch.tap()
            tab("On the Road")
            shoot("\(theme)-road")
            tab("Stats")
            shoot("\(theme)-stats")
        }
        tab("Study")
        app.buttons["Settings"].tap()
        app.swipeUp()
        shoot("themes-settings")
    }

    /// A sheet on a Section of a Form opens from every row and closes again.
    func testScanStaysOpen() throws {
        try launch()
        app.buttons["Settings"].tap()
        app.buttons["Scan a Code"].tap()
        let scan = app.navigationBars["Scan a Code"]
        XCTAssert(scan.waitForExistence(timeout: 5))
        XCTAssertFalse(scan.waitForNonExistence(timeout: 3), "The sheet closed by itself")
    }

    private func tab(_ name: String) { app.tabBars.buttons[name].tap() }

    private func shoot(_ name: String) {
        // Animations end first.
        Thread.sleep(forTimeInterval: 1)
        let picture = XCTAttachment(screenshot: app.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }

    private func launch(language: String = "en", dark: Bool = false, settings: String = "", arguments: [String] = []) throws {
        app.launchArguments = ["-AppleLanguages", "(\(language))"] + arguments
        app.launchEnvironment["BACKUP"] = try backup(settings)
        if dark { app.launchEnvironment["DARK"] = "yes" }
        app.launch()
    }

    /// Two weeks of studying, five new cards a day. The first card is due today.
    private func backup(_ settings: String) throws -> String {
        let deck = try String(contentsOf: XCTUnwrap(Bundle(for: Self.self).url(forResource: "deck", withExtension: "tsv")), encoding: .utf8)
        let keys = deck.split(separator: "\n").dropFirst().prefix(65).map { "deck-\($0.prefix { $0 != "\t" })" }
        let now = Int(Date.now.timeIntervalSince1970)
        let today = (now + TimeZone.current.secondsFromGMT() - 4 * 3600) / 86_400
        var answers: [String] = []
        var reviews: [String] = []
        for (i, key) in keys.enumerated() {
            let met = today - 13 + i / 5
            for day in Set([met, met + 2, met + 6]) where day < today {
                let at = (now - (today - day) * 86_400) * 1000
                answers.append(
                    """
                    {"id": \(answers.count + 1), "at": \(at), "day": \(day), "card": "\(key)", "front": "Cantonese", "knew": \((i + day) % 6 != 0), \
                    "revealMillis": 4000, "totalMillis": \(7000 + i % 7 * 900), "plays": 1}
                    """
                )
            }
            let due = i % 9 == 0 ? today : today + 1 + i % 12
            reviews.append(
                """
                {"card": "\(key)", "front": "Cantonese", "stability": \(4 + i % 30), "difficulty": 5, "last": \(min(met + 6, today - 1)), "due": \(due), "introduced": \(met)}
                """
            )
        }
        return """
            {"app": "canto", "version": 1, "reviews": [\(reviews.joined(separator: ","))], "cards": [], \
            "answers": [\(answers.joined(separator: ","))], "settings": [\(settings)]}
            """
    }
}
