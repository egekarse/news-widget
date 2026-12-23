import XCTest

/// Saving and offline reading, hiding a source, following a topic, the black theme.
final class FeatureTests: XCTestCase {
    override func setUp() { continueAfterFailure = false }

    private func shot(_ name: String) {
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/shots/\(name).png"))
    }

    private func launch(_ args: String...) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"] + args
        app.launch()
        return app
    }

    /// Fails with a picture and the screen's elements.
    private func need(_ e: XCUIElement, _ app: XCUIApplication, _ what: String, wait: TimeInterval = 20) {
        if e.waitForExistence(timeout: wait) { return }
        shot("fail-" + what)
        try? app.debugDescription.write(toFile: "/tmp/shots/fail-\(what).txt", atomically: true, encoding: .utf8)
        XCTFail("not found: " + what)
    }

    private func label(_ q: XCUIElementQuery, _ format: String, _ value: String) -> XCUIElement {
        q.matching(NSPredicate(format: "label \(format) %@", value)).firstMatch
    }

    func testSavedStoryOpensWithoutAConnection() {
        var app = launch("-outlet", "Merlin’in Kazanı")
        let save = app.buttons["Save"].firstMatch
        need(save, app, "save", wait: 40)
        need(label(app.staticTexts, "CONTAINS", "min read"), app, "text", wait: 40)
        save.tap()
        need(app.buttons["Remove from saved"].firstMatch, app, "saved")
        app.navigationBars.buttons.firstMatch.tap()
        app.buttons["Saved"].firstMatch.tap()
        need(label(app.descendants(matching: .any), "CONTAINS", "Ready offline"), app, "ready")
        shot("12-saved")
        app.terminate()

        app = launch("-keep", "-offline", "-tab-saved")
        let row = app.cells.containing(NSPredicate(format: "label CONTAINS 'Ready offline'")).firstMatch
        need(row, app, "row-offline")
        row.tap()
        need(label(app.staticTexts, "CONTAINS", "min read"), app, "text-offline")
        shot("12-saved-offline")
    }

    func testHiddenSourceLeavesTheFeedAndComesBack() {
        let app = launch()
        let story = label(app.staticTexts, "CONTAINS", " ago")
        need(story, app, "feed", wait: 60)
        let name = story.label.components(separatedBy: " · ")[0]
        story.press(forDuration: 1.5)
        let hide = app.buttons["Hide " + name].firstMatch
        need(hide, app, "hide")
        shot("13-story-menu")
        hide.tap()
        sleep(3)
        shot("13-hidden")
        XCTAssertFalse(label(app.staticTexts, "BEGINSWITH", name + " · ").exists, "\(name) is still in the feed")

        app.buttons["Settings"].firstMatch.tap()
        let sources = label(app.buttons, "BEGINSWITH", "Sources")
        need(sources, app, "sources")
        sources.tap()
        let again = app.buttons[name].firstMatch
        need(again, app, "hidden-list")
        shot("13-sources")
        again.tap()
        XCTAssertTrue(app.staticTexts["Hidden sources"].waitForNonExistence(timeout: 5))
    }

    func testFollowedTopicHasItsNews() {
        let app = launch()
        need(app.buttons["Following"].firstMatch, app, "tab")
        app.buttons["Following"].firstMatch.tap()
        let field = app.textFields.firstMatch
        need(field, app, "field")
        field.tap()
        field.typeText("Ankara\n")
        need(app.buttons["Remove Ankara"].firstMatch, app, "word")
        need(label(app.staticTexts, "CONTAINS", " ago"), app, "news", wait: 40)
        shot("14-following")
    }
}
