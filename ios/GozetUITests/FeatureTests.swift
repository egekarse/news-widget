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

    private func back(_ app: XCUIApplication) {
        let button = app.navigationBars.buttons.matching(NSPredicate(format: "identifier == 'BackButton' OR label == 'Back'")).firstMatch
        if button.waitForExistence(timeout: 5) { button.tap() }
        else { app.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.1)).tap() }
    }

    func testSavedStoryOpensWithoutAConnection() {
        var app = launch("-outlet", "Merlin’in Kazanı")
        let save = app.buttons["Save"].firstMatch
        need(save, app, "save", wait: 40)
        need(label(app.staticTexts, "CONTAINS", "min read"), app, "text", wait: 40)
        save.tap()
        need(app.buttons["Remove from saved"].firstMatch, app, "saved")
        back(app)
        let tab = app.tabBars.buttons["Saved"].firstMatch
        need(tab, app, "tab-after-reader")
        shot("12-back-on-feed")
        tab.tap()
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

    func testSearchFindsOutletsAndNews() {
        let app = launch()
        let tab = app.tabBars.buttons["Search"].firstMatch
        need(tab, app, "tab-search")
        tab.tap()
        let field = app.searchFields.firstMatch
        need(field, app, "search-field")
        let story = label(app.staticTexts, "CONTAINS", " ago")

        // Outlets while typing, without Turkish letters; its own page has its stories.
        field.tap()
        if !app.keyboards.firstMatch.waitForExistence(timeout: 5) { field.tap() }
        field.typeText("sozcu")
        let outlet = label(app.buttons, "CONTAINS", "Sözcü")
        need(outlet, app, "search-outlet")
        shot("19-search-outlets")
        outlet.tap()
        need(app.navigationBars["Sözcü"].firstMatch, app, "outlet-page")
        need(story, app, "outlet-stories", wait: 60)
        shot("19-search-outlet-page")
        back(app)

        // News after pressing Search, then a narrower range, another order and a story.
        need(field, app, "search-field-again")
        let clear = app.searchFields.buttons.firstMatch
        if clear.waitForExistence(timeout: 5) { clear.tap() }
        if !app.keyboards.firstMatch.waitForExistence(timeout: 5) { field.tap() }
        field.typeText("Ankara\n")
        need(story, app, "search-results", wait: 60)
        shot("19-search-results")
        app.buttons["Past week"].firstMatch.tap()
        need(story, app, "search-week", wait: 60)
        app.buttons["Sort"].firstMatch.tap()
        need(app.buttons["Newest first"].firstMatch, app, "search-sort")
        app.buttons["Newest first"].firstMatch.tap()
        need(story, app, "search-sorted")
        shot("19-search-newest")
        story.tap()
        let site = app.buttons["Open site"].firstMatch
        need(site, app, "search-story", wait: 40)
        back(app)
        need(story, app, "search-list-kept", wait: 5)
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
        let sources = app.staticTexts["Sources"].firstMatch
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
        let retry = app.buttons["Try again"].firstMatch
        if retry.waitForExistence(timeout: 20) { shot("14-following-failed"); sleep(10); retry.tap() }
        need(label(app.staticTexts, "CONTAINS", " ago"), app, "news", wait: 40)
        shot("14-following")
    }

    func testHiddenWordLeavesTheFeed() {
        let app = launch()
        need(label(app.staticTexts, "CONTAINS", " ago"), app, "feed", wait: 60)
        // The first headline: the longest text in the first story that isn't its source line.
        let cell = app.cells.containing(NSPredicate(format: "label CONTAINS ' ago'")).firstMatch
        let title = cell.staticTexts.allElementsBoundByIndex.map(\.label).filter { !$0.contains(" ago") }.max { $0.count < $1.count } ?? ""
        let word = title.split { !$0.isLetter }.map(String.init).max { $0.count < $1.count } ?? ""
        XCTAssertGreaterThan(word.count, 3, title)

        app.buttons["Settings"].firstMatch.tap()
        let row = app.staticTexts["Muted words"].firstMatch
        need(row, app, "muted-words")
        row.tap()
        let field = app.textFields.firstMatch
        need(field, app, "word-field")
        field.tap()
        field.typeText(word + "\n")
        need(app.staticTexts[word].firstMatch, app, "word-row")
        shot("15-muted-words")
        back(app)
        need(app.buttons["Done"].firstMatch, app, "done")
        app.buttons["Done"].firstMatch.tap()
        sleep(2)
        shot("15-feed-without-word")
        XCTAssertFalse(app.staticTexts[title].exists, "\(word) is still in the feed: \(title)")
    }

    func testAddingAnOutlet() {
        let app = launch("-sources")
        let field = app.textFields["Website, e.g. reuters.com"].firstMatch
        for _ in 0..<8 where !(field.exists && field.isHittable) { app.swipeUp() }
        need(field, app, "site-field")
        field.tap()
        if !app.keyboards.firstMatch.waitForExistence(timeout: 5) { field.tap() }
        field.typeText("webrazzi.com\n")
        need(label(app.staticTexts, "BEGINSWITH", "Added "), app, "added", wait: 60)
        shot("16-added-outlet")
    }

    func testDailyDownloadFillsTheSavedTab() {
        let app = launch()
        need(app.buttons["Settings"].firstMatch, app, "settings-button")
        app.buttons["Settings"].firstMatch.tap()
        let toggle = app.switches["Download top stories daily over Wi-Fi"].firstMatch
        for _ in 0..<5 where !(toggle.exists && toggle.isHittable) { app.swipeUp() }
        need(toggle, app, "daily-toggle")
        toggle.switches.firstMatch.exists ? toggle.switches.firstMatch.tap() : toggle.tap()
        app.buttons["Done"].firstMatch.tap()
        let tab = app.tabBars.buttons["Saved"].firstMatch
        need(tab, app, "saved-tab")
        tab.tap()
        let daily = app.buttons["Downloaded"].firstMatch
        need(daily, app, "downloaded", wait: 120)
        daily.tap()
        need(label(app.descendants(matching: .any), "CONTAINS", "Ready offline"), app, "daily-ready")
        shot("17-daily")
    }

    /// The same pass iOS starts in the background: followed words become alerts.
    func testFollowedTopicSendsAnAlert() {
        let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let app = launch("-check")
        let allow = board.buttons["Allow"].firstMatch
        if allow.waitForExistence(timeout: 15) { allow.tap() }
        let alert = label(board.descendants(matching: .any), "CONTAINS", "You follow: ")
        need(alert, board, "follow-alert", wait: 90)
        shot("18-follow-alert")
        _ = app
    }
}
