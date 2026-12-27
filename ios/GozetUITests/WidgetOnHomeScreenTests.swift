import XCTest

/// Adds the real widget to the simulator's Home Screen in each size, as a person would, and saves pictures of it.
final class WidgetOnHomeScreenTests: XCTestCase {
    private let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    override func setUp() { continueAfterFailure = false }

    private func shot(_ name: String) {
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/shots/\(name).png"))
    }

    private func tap(_ e: XCUIElement, _ what: String, wait: TimeInterval = 10) {
        if !e.waitForExistence(timeout: wait) {
            shot("fail-" + what)
            try? board.debugDescription.write(toFile: "/tmp/shots/fail-\(what).txt", atomically: true, encoding: .utf8)
            XCTFail("not found: " + what)
        }
        e.tap()
    }

    /// The reader is up: only it has the button to the outlet's site.
    private func storyIsOpen(_ app: XCUIApplication, _ name: String) {
        let safari = app.buttons["site"].firstMatch
        let ok = safari.waitForExistence(timeout: 60)
        if ok { sleep(5) }
        shot(name)
        if !ok { try? app.debugDescription.write(toFile: "/tmp/shots/\(name).txt", atomically: true, encoding: .utf8) }
        XCTAssertTrue(ok, "the story did not open")
    }

    /// What a tap on the widget or an alert does when the app isn't running.
    func testDeepLinkStartsTheAppOnTheStory() {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()
        XCTAssertTrue(app.buttons["story"].firstMatch.waitForExistence(timeout: 40))
        app.terminate()
        app.open(URL(string: "gozet://article?link=https://www.bbc.com/turkce&title=Deneme%20ba%C5%9Fl%C4%B1k&source=BBC&time=0&image=")!)
        storyIsOpen(app, "10-deep-link")
    }

    func testFeedComesBackAfterChangingSettings() {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()
        let story = app.buttons["story"].firstMatch
        if !story.waitForExistence(timeout: 60) {
            shot("fail-first-feed")
            try? app.debugDescription.write(toFile: "/tmp/shots/fail-first-feed.txt", atomically: true, encoding: .utf8)
            XCTFail("the feed did not load")
        }
        tap(app.buttons["tab-settings"].firstMatch, "settings")
        tap(app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Sources'")).firstMatch, "sources")
        let toggle = app.switches["International outlets in World"].firstMatch
        XCTAssertTrue(toggle.waitForExistence(timeout: 10))
        for _ in 0..<6 where !toggle.isHittable { app.swipeUp() }
        let was = toggle.value as? String
        toggle.tap()
        XCTAssertNotEqual(was, toggle.value as? String, "the switch did not turn")
        tap(app.buttons["back"].firstMatch, "back")
        tap(app.buttons["tab-feed"].firstMatch, "feed")
        XCTAssertTrue(story.waitForExistence(timeout: 60), "the feed stayed empty")
        shot("11-after-settings")
    }

    func testFirstRunNeedsBothBoxes() {
        let app = XCUIApplication()
        app.launchArguments = ["-fresh"]
        app.launch()
        let start = app.buttons["Start"].firstMatch
        XCTAssertTrue(start.waitForExistence(timeout: 20))
        XCTAssertFalse(start.isEnabled)
        app.buttons.matching(NSPredicate(format: "label CONTAINS '18'")).firstMatch.tap()
        XCTAssertFalse(start.isEnabled)
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'accept'")).firstMatch.tap()
        XCTAssertTrue(start.isEnabled)
        start.tap()
        // The first steps, then the tour.
        let next = app.buttons["setup-next"].firstMatch
        XCTAssertTrue(next.waitForExistence(timeout: 10))
        // No category comes chosen, and the way on waits for one.
        XCTAssertFalse(next.isEnabled)
        app.buttons["topic-s:culture"].firstMatch.tap()
        for _ in 0..<4 { next.tap() }
        // The permission question may cover the feed; the feed loads behind it.
        XCTAssertTrue(app.buttons["story"].firstMatch.waitForExistence(timeout: 40))
    }

    func testAlertsArriveAndOpenTheStory() {
        let app = XCUIApplication()
        let banner = board.descendants(matching: .any).matching(identifier: "NotificationShortLookView").firstMatch
        let opened = app.buttons["site"].firstMatch
        // Each launch sends the alerts anew. The simulator can miss a banner's few seconds, and iOS 26.2's ignores taps
        // in Notification Centre, so a missed banner means another launch.
        for _ in 0..<4 where !opened.exists {
            app.terminate()
            app.launchArguments = ["-demo", "-alerts"]
            app.launch()
            // Asked only once per install: an earlier test may have answered it.
            let allow = board.buttons["Allow"].firstMatch
            if allow.waitForExistence(timeout: 5) { allow.tap() }
            guard banner.waitForExistence(timeout: 60) else { continue }
            shot("09-breaking")
            banner.tap()
            _ = opened.waitForExistence(timeout: 10)
        }
        storyIsOpen(app, "09-opened")
    }

    func testWidgetShowsNewsAndOpensStory() {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()
        XCTAssertTrue(app.buttons["story"].firstMatch.waitForExistence(timeout: 40), "Gündem did not load")

        for (i, size) in ["small", "medium", "large"].enumerated() {
            XCUIDevice.shared.press(.home)
            sleep(1)
            board.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.75)).press(forDuration: 2)
            tap(board.buttons["Edit"].firstMatch, "edit")
            tap(board.buttons["Add Widget"].firstMatch, "add-widget")
            let search = board.searchFields.firstMatch
            tap(search, "search")
            search.typeText("Gozet")
            tap(board.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[cd] 'Gozet' AND (elementType == %d OR elementType == %d)",
                                                                       XCUIElement.ElementType.cell.rawValue, XCUIElement.ElementType.staticText.rawValue)).firstMatch, "result")
            sleep(2)
            for _ in 0..<i { board.swipeLeft(); sleep(1) }
            shot("08-gallery-\(size)")
            tap(board.buttons.matching(NSPredicate(format: "label CONTAINS 'Add Widget'")).firstMatch, "confirm")
            sleep(1)
            let done = board.buttons["Done"].firstMatch
            if done.waitForExistence(timeout: 5) { done.tap() } else { XCUIDevice.shared.press(.home) }
            sleep(10)
            shot("08-home-\(size)")
        }

        // The large widget is at the top: refresh it, then open its first story.
        let refresh = board.buttons.matching(NSPredicate(format: "label == 'Refresh'")).firstMatch
        tap(refresh, "refresh")
        sleep(5)
        app.terminate()
        board.coordinate(withNormalizedOffset: CGVector(dx: 0.35, dy: 0.18)).tap()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 15), "the widget did not open the app")
        storyIsOpen(app, "08-opened-from-widget")
    }
}
