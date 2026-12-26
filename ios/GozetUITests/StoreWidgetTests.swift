import XCTest

/// Puts the large widget with the store's invented stories on the Home Screen. Only for tools/screenshots.sh.
final class StoreWidgetTests: XCTestCase {
    func testAddLargeWidget() throws {
        try XCTSkipUnless(FileManager.default.fileExists(atPath: "/tmp/store-widget"), "store pictures only")
        continueAfterFailure = false
        let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        func tap(_ e: XCUIElement, _ what: String) {
            if !e.waitForExistence(timeout: 10) {
                try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/shots/fail-store-\(what).png"))
                XCTFail("not found: " + what)
            }
            e.tap()
        }
        let app = XCUIApplication()
        app.launchArguments = ["-demo", "-store"]
        // [set:magaza]: the stories of Android's store set.
        if FileManager.default.fileExists(atPath: "/tmp/store-widget-turkiye") { app.launchArguments.append("-turkiye") }
        app.launch()
        XCTAssertTrue(app.buttons["story"].firstMatch.waitForExistence(timeout: 40))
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
        for _ in 0..<2 { board.swipeLeft(); sleep(1) }
        tap(board.buttons.matching(NSPredicate(format: "label CONTAINS 'Add Widget'")).firstMatch, "confirm")
        sleep(1)
        let done = board.buttons["Done"].firstMatch
        if done.waitForExistence(timeout: 5) { done.tap() } else { XCUIDevice.shared.press(.home) }
        sleep(5)
    }
}
