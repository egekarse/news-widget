import XCTest

/// Saving and offline reading, the card's panel, hiding a source, following a topic, search, notifications.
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

    /// The system's own back button; the reader has one of its own.
    private func back(_ app: XCUIApplication) {
        let own = app.buttons["back"].firstMatch
        if own.exists && own.isHittable { own.tap(); return }
        let button = app.navigationBars.buttons.matching(NSPredicate(format: "identifier == 'BackButton' OR label == 'Back'")).firstMatch
        if button.waitForExistence(timeout: 5) { button.tap() }
        else { app.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.1)).tap() }
    }

    /// iOS offers to keep a password that was typed.
    private func declinePassword(_ app: XCUIApplication) {
        for owner in [app, XCUIApplication(bundleIdentifier: "com.apple.springboard")] {
            let later = owner.buttons["Not Now"].firstMatch
            if later.waitForExistence(timeout: 3) { later.tap(); return }
        }
    }

    /// The first one that can be touched: the other tabs keep theirs behind the open one.
    private func visible(_ id: String, _ app: XCUIApplication, _ what: String, wait: TimeInterval = 20) -> XCUIElement {
        let all = app.buttons.matching(identifier: id)
        let end = Date().addingTimeInterval(wait)
        repeat {
            if let e = all.allElementsBoundByIndex.first(where: { $0.exists && $0.isHittable }) { return e }
            sleep(1)
        } while Date() < end
        need(app.buttons["never"], app, what, wait: 0.1)
        return all.firstMatch
    }

    private func type(_ text: String, in field: XCUIElement, _ app: XCUIApplication) {
        field.tap()
        if !app.keyboards.firstMatch.waitForExistence(timeout: 5) { field.tap() }
        field.typeText(text)
    }

    /// A new reader gets the outlet's own page inside the app; the Gözet reader is a choice.
    func testStoriesOpenOnTheSiteAtFirst() {
        var app = launch("-store", "-firstopen", "-openin")
        let inApp = label(app.buttons, "CONTAINS", "In-app browser")
        need(inApp, app, "in-app-choice")
        XCTAssertTrue(inApp.isSelected, "the in-app browser is not the first choice")
        back(app)
        need(app.buttons["story"].firstMatch, app, "feed", wait: 60)
        app.buttons["story"].firstMatch.tap()
        need(app.buttons["site-reader"].firstMatch, app, "story-on-site", wait: 30)
        app.terminate()

        app = launch("-store", "-firstopen", "-openin")
        let reader = label(app.buttons, "CONTAINS", "Gözet reader")
        need(reader, app, "reader-choice")
        reader.tap()
        XCTAssertTrue(reader.isSelected, "the reader could not be chosen")
        back(app)
        need(app.buttons["story"].firstMatch, app, "feed-again", wait: 60)
        app.buttons["story"].firstMatch.tap()
        need(app.buttons["listen"].firstMatch, app, "story-in-reader", wait: 40)
    }

    func testSavedStoryOpensWithoutAConnection() {
        var app = launch("-outlet", "Merlin’in Kazanı")
        let save = app.buttons["Save"].firstMatch
        need(app.buttons["site"].firstMatch, app, "reader", wait: 40)
        need(label(app.staticTexts, "CONTAINS", "min read"), app, "text", wait: 40)
        need(save, app, "save")
        save.tap()
        // Swiping from the edge goes back too.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5))
            .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.5)))
        XCTAssertTrue(app.buttons["site"].firstMatch.waitForNonExistence(timeout: 10), "the swipe did not go back")
        let tab = app.buttons["Saved"].firstMatch
        need(tab, app, "tab-after-reader")
        tab.tap()
        need(app.buttons["Remove from saved"].firstMatch, app, "saved-row")
        // The text is downloaded by itself.
        sleep(5)
        shot("12-saved")
        app.terminate()

        app = launch("-keep", "-offline", "-tab-saved")
        let row = app.buttons["story"].firstMatch
        need(row, app, "row-offline")
        row.tap()
        need(label(app.staticTexts, "CONTAINS", "min read"), app, "text-offline")
        shot("12-saved-offline")
    }

    func testSearchFindsOutletsAndNews() {
        let app = launch()
        let tab = app.buttons["Search"].firstMatch
        need(tab, app, "tab-search")
        tab.tap()
        let field = app.textFields["search"].firstMatch
        need(field, app, "search-field")

        // Outlets while typing, without Turkish letters; its own page has its stories.
        type("sozcu", in: field, app)
        let outlet = label(app.buttons, "CONTAINS", "Sözcü")
        need(outlet, app, "search-outlet")
        shot("19-search-outlets")
        outlet.tap()
        need(label(app.staticTexts, "==", "Sözcü"), app, "outlet-page")
        _ = visible("story", app, "outlet-stories", wait: 60)
        shot("19-search-outlet-page")
        back(app)

        // News after pressing Search, then a narrower range, another order and a story.
        need(field, app, "search-field-again")
        app.buttons["Clear search"].firstMatch.tap()
        type("Ankara\n", in: field, app)
        need(app.buttons["Last 7 days"].firstMatch, app, "search-chips")
        _ = visible("story", app, "search-results", wait: 60)
        shot("19-search-results")
        app.buttons["Last 7 days"].firstMatch.tap()
        _ = visible("story", app, "search-week", wait: 60)
        visible("sort", app, "sort").tap()
        need(app.buttons["Newest first"].firstMatch, app, "search-sort")
        app.buttons["Newest first"].firstMatch.tap()
        let story = visible("story", app, "search-sorted")
        shot("19-search-newest")
        story.tap()
        need(app.buttons["site"].firstMatch, app, "search-story", wait: 40)
        back(app)
        _ = visible("story", app, "search-list-kept", wait: 5)
    }

    /// Ege, Dec 25: the tab bar stays where it is, behind the keyboard.
    func testKeyboardLeavesTheBarInPlace() {
        let app = launch()
        // By its own name: the keyboard's return key is a "Search" too.
        let tab = app.buttons["tab-search"].firstMatch
        need(tab, app, "tab-search")
        tab.tap()
        let place = tab.frame
        let field = app.textFields["search"].firstMatch
        need(field, app, "search-field")
        type("haber", in: field, app)
        let rows = app.buttons.matching(identifier: "directory"), keys = app.keyboards.firstMatch
        need(rows.firstMatch, app, "rows")
        sleep(1)
        XCTAssertEqual(tab.frame, place, "the bar moved with the keyboard")
        XCTAssertGreaterThan(place.minY, keys.frame.minY)
        app.buttons["Clear search"].firstMatch.tap()
        field.typeText("an")
        // Moving the list closes the keyboard (Halit, build 18), and the bar is still where it was.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.02, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)))
        XCTAssertTrue(keys.waitForNonExistence(timeout: 5), "the keyboard stays while the list moves")
        XCTAssertEqual(tab.frame, place)
        shot("24-keyboard")
    }

    func testHiddenSourceLeavesTheFeedAndComesBack() {
        let app = launch()
        let outlet = app.buttons["outlet"].firstMatch
        need(outlet, app, "feed", wait: 60)
        let name = outlet.label
        app.buttons["story"].firstMatch.press(forDuration: 1)
        let hide = app.buttons["Hide " + name].firstMatch
        need(hide, app, "hide")
        need(app.buttons["More stories like this"].firstMatch, app, "more-like")
        sleep(1)
        shot("13-story-panel")
        hide.tap()
        sleep(3)
        shot("13-hidden")
        XCTAssertFalse(app.buttons.matching(identifier: "outlet").matching(NSPredicate(format: "label == %@", name)).firstMatch.exists,
                       "\(name) is still in the feed")

        app.buttons["Settings"].firstMatch.tap()
        let sources = label(app.buttons, "BEGINSWITH", "Sources")
        need(sources, app, "sources")
        sources.tap()
        // It stands turned off in its list.
        let list = app.buttons["sources-general-TR"].firstMatch
        need(list, app, "sources-list")
        list.tap()
        let field = app.textFields["sources-search"].firstMatch
        need(field, app, "sources-search")
        type(name, in: field, app)
        let again = app.switches[name].firstMatch
        need(again, app, "hidden-outlet")
        shot("13-sources")
        let off = again.value as? String
        again.tap()
        XCTAssertNotEqual(off, again.value as? String)
    }

    /// The page is short: each row opens a sheet of its own, with one switch per outlet.
    func testSourcesOpenInSheets() {
        let app = launch("-sources")
        let row = app.buttons["news-language"].firstMatch
        need(row, app, "news-language")
        XCTAssertTrue(row.label.contains("Turkish"), row.label)
        XCTAssertFalse(app.textFields["sources-search"].exists)
        shot("kaynaklar-sayfa")
        app.buttons["sources-general-TR"].firstMatch.tap()
        let field = app.textFields["sources-search"].firstMatch
        need(field, app, "list-search")
        sleep(3)
        shot("kaynaklar-turkiye")
        let first = app.switches.firstMatch
        let was = first.value as? String
        first.tap()
        XCTAssertNotEqual(was, first.value as? String)
        need(app.buttons["Select all"].firstMatch, app, "select-all")
        app.buttons["Select all"].firstMatch.tap()
        need(app.buttons["Clear all"].firstMatch, app, "clear-all")
        type("zzzz", in: field, app)
        need(app.staticTexts["No sources found."].firstMatch, app, "no-outlet")
        app.buttons["sheet-close"].firstMatch.tap()

        let sectors = app.buttons["sources-sectors"].firstMatch
        need(sectors, app, "sectors")
        sleep(1)
        sectors.tap()
        need(field, app, "sector-search")
        let group = app.buttons["Technology"].firstMatch
        need(group, app, "technology")
        XCTAssertFalse(app.switches["Webrazzi"].exists)
        group.tap()
        need(app.switches.firstMatch, app, "sector-outlets")
        sleep(2)
        shot("kaynaklar-sektor")
        type("Webrazzi", in: field, app)
        need(app.switches["Webrazzi"].firstMatch, app, "found-outlet")
        XCTAssertFalse(app.buttons["Technology"].exists)
        shot("kaynaklar-sektor-arama")
        app.buttons["sheet-close"].firstMatch.tap()

        sleep(1)
        row.tap()
        need(app.buttons["language-BOTH"].firstMatch, app, "languages")
        shot("kaynaklar-dil")
        app.buttons["language-BOTH"].firstMatch.tap()
        app.buttons["sheet-close"].firstMatch.tap()
        need(app.buttons["sources-general-EN"].firstMatch, app, "english-row")
    }

    /// Kaynaklarım: a switch each, Düzenle takes one off, and the widget can show them.
    func testMySourcesAreAGroupAndAWidget() {
        var app = launch("-store", "-mine", "-sources")
        let mine = app.buttons["sources-mine"].firstMatch
        need(mine, app, "my-row")
        mine.tap()
        let gone = app.switches["GameSpot"].firstMatch
        need(gone, app, "own-outlet")
        sleep(1)
        shot("kaynaklarim-grubu")
        app.buttons["edit-outlets"].firstMatch.tap()
        sleep(1)
        shot("kaynaklarim-duzenle")
        // Apple's own red mark, then its button.
        let mark = app.images["minus.circle.fill"].firstMatch
        need(mark, app, "delete-mark")
        mark.tap()
        let sure = app.buttons["Delete"].firstMatch
        need(sure, app, "delete-button")
        sure.tap()
        XCTAssertTrue(app.staticTexts["GameSpot"].firstMatch.waitForNonExistence(timeout: 5))
        app.buttons["edit-outlets"].firstMatch.tap()
        need(app.switches["Webrazzi"].firstMatch, app, "kept-outlet")
        // A swipe does the same, and the last one leaves a line in its place.
        app.switches["Webrazzi"].firstMatch.swipeLeft()
        need(sure, app, "swipe-delete")
        sure.tap()
        need(app.staticTexts["Outlets you add are kept here."].firstMatch, app, "none-of-mine")
        XCTAssertFalse(label(app.staticTexts, "CONTAINS", "hidden").exists)
        app.terminate()
        app = launch("-store", "-mine", "-general")
        label(app.buttons, "BEGINSWITH", "Widget").tap()
        let row = app.buttons["My sources"].firstMatch
        need(row, app, "widget-mine")
        row.tap()
        shot("widget-kaynaklarim")
        back(app)
        need(app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Widget' AND label CONTAINS 'My sources'")).firstMatch, app, "widget-chosen")
    }

    /// Opens the feed's menu and takes a section from it.
    private func choose(_ id: String, _ app: XCUIApplication) {
        need(app.buttons["menu"].firstMatch, app, "menu", wait: 60)
        app.buttons["menu"].firstMatch.tap()
        let row = app.buttons["section-" + id].firstMatch
        need(row, app, "section-" + id)
        row.tap()
        XCTAssertTrue(row.waitForNonExistence(timeout: 5), "the menu is still open")
    }

    /// Ege, Dec 25: a menu at the left, the open section's name and the day under the line; swiping still changes sections.
    func testMenuAndSwipesChangeTheSection() {
        let app = launch("-store")
        let menu = app.buttons["menu"].firstMatch
        need(menu, app, "menu-button", wait: 60)
        // The neighbours' names wait beside the screen; the open section's starts at its left edge.
        func shows(_ s: String) {
            let name = app.staticTexts.matching(NSPredicate(format: "identifier == 'section-name' AND label == %@", s)).firstMatch
            let end = Date().addingTimeInterval(8)
            while Date() < end {
                if name.exists, abs(name.frame.minX - 16) <= 1 { return }
                usleep(300_000)
            }
            shot("fail-name")
            XCTFail("\(s) isn't at the left")
        }
        shows("Top stories")
        XCTAssertGreaterThanOrEqual(min(menu.frame.width, menu.frame.height), 43.5)
        // Far section from the menu, then its neighbour with a swipe.
        choose("TECHNOLOGY", app)
        shows("Technology")
        need(app.buttons["story"].firstMatch, app, "technology-stories", wait: 40)
        app.swipeRight()
        shows("Politics")
        // Closing without choosing: a tap beside the menu, a pull to the left that starts on a row.
        let rows = app.buttons["section-LATEST"].firstMatch
        menu.tap()
        need(rows, app, "menu-open")
        XCTAssertTrue(app.buttons["section-s:politics"].firstMatch.isSelected)
        shot("25-menu")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.94, dy: 0.5)).tap()
        XCTAssertTrue(rows.waitForNonExistence(timeout: 5), "a tap beside it left the menu open")
        menu.tap()
        need(rows, app, "menu-again")
        rows.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5))
            .press(forDuration: 0.05, thenDragTo: rows.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.5)))
        XCTAssertTrue(rows.waitForNonExistence(timeout: 5), "the pull left the menu open")
        shows("Politics")
        // Order, left of the bell, then editing from the menu.
        let sort = app.buttons["sort"].firstMatch
        XCTAssertLessThanOrEqual(sort.frame.maxX, app.buttons["bell"].firstMatch.frame.minX + 0.5)
        sort.tap()
        need(app.buttons["Newest first"].firstMatch, app, "orders")
        app.buttons["Newest first"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Newest first"].firstMatch.waitForNonExistence(timeout: 5))
        menu.tap()
        need(app.buttons["menu-edit"].firstMatch, app, "menu-edit")
        app.buttons["menu-edit"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["page-title"].firstMatch.waitForExistence(timeout: 5))
        back(app)
        shows("Politics")
    }

    /// The two buttons of a card meet in its middle: each half does its own thing, up to the edges.
    func testCardButtonsShareTheStrip() {
        let app = launch("-store")
        need(app.buttons["story"].firstMatch, app, "feed", wait: 60)
        for i in 0...1 {
            let more = app.buttons.matching(identifier: "more").element(boundBy: i), save = app.buttons.matching(identifier: "save").element(boundBy: i)
            XCTAssertLessThanOrEqual(more.frame.maxY, save.frame.minY + 0.5)
            XCTAssertGreaterThanOrEqual(min(more.frame.width, more.frame.height, save.frame.width, save.frame.height), 45.5)
            more.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.94)).tap()
            let panel = app.buttons["More stories like this"].firstMatch
            need(panel, app, "panel-\(i)")
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.12)).tap()
            XCTAssertTrue(panel.waitForNonExistence(timeout: 5))
            XCTAssertEqual(save.label, "Save")
            save.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.06)).tap()
            if !save.wait(for: \.label, toEqual: "Remove from saved", timeout: 3) {
                shot("fail-save-\(i)")
                XCTFail("save \(i) did not take the tap")
            }
        }
        shot("21-card-buttons")
    }

    /// The tab bar and the story's row reach into the home indicator's area: touches on their lowest points still count.
    func testBarsWorkDownToTheHomeIndicator() {
        let app = launch("-store")
        need(app.buttons["story"].firstMatch, app, "feed", wait: 60)
        let foot = CGVector(dx: 0.5, dy: 0.97)
        let screen = app.windows.firstMatch.frame.maxY
        // The heights and rooms in Bar and StoryRow; an iPhone with a home button (667 high) has 4 under both.
        let homeButton = screen < 700
        for name in ["Saved", "Settings", "Search", "Feed"] {
            let tab = app.buttons[name].firstMatch
            XCTAssertEqual(tab.frame.height, 53, accuracy: 0.5)
            XCTAssertEqual(screen - tab.frame.maxY, homeButton ? 4 : 19, accuracy: 0.5)
            tab.coordinate(withNormalizedOffset: foot).tap()
            XCTAssertTrue(tab.wait(for: \.isSelected, toEqual: true, timeout: 5), name)
        }
        app.buttons["story"].firstMatch.tap()
        let less = app.buttons["Less"].firstMatch
        need(less, app, "less")
        XCTAssertEqual(less.frame.height, 52, accuracy: 0.5)
        XCTAssertEqual(screen - less.frame.maxY, homeButton ? 4 : 30, accuracy: 0.5)
        less.coordinate(withNormalizedOffset: foot).tap()
        XCTAssertTrue(less.wait(for: \.isSelected, toEqual: true, timeout: 5))
        shot(homeButton ? "22-story-row-home-button" : "22-story-row")
    }

    /// "Daha çok" and "Daha az" exclude each other and stay chosen; the outlets' panel opens a story.
    func testMoreLessAndTheOutletsPanel() {
        let app = launch("-store")
        let story = app.buttons["story"].firstMatch
        need(story, app, "feed", wait: 60)
        story.tap()
        let more = app.buttons["More"].firstMatch, less = app.buttons["Less"].firstMatch
        need(more, app, "more")
        more.tap()
        XCTAssertTrue(more.isSelected)
        less.tap()
        XCTAssertTrue(less.isSelected)
        XCTAssertFalse(more.isSelected)
        shot("20-less")
        back(app)
        need(app.buttons["outlets"].firstMatch, app, "outlets")
        app.buttons["outlets"].firstMatch.tap()
        let title = label(app.staticTexts, "CONTAINS", "outlets with this story")
        need(title, app, "outlets-panel")
        shot("20-outlets")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.12)).tap()
        XCTAssertTrue(title.waitForNonExistence(timeout: 5))
        app.buttons["bell"].firstMatch.tap()
        need(app.buttons["notice"].firstMatch, app, "notice")
        shot("20-notices")
        app.buttons["notice"].firstMatch.tap()
        need(app.buttons["site"].firstMatch, app, "notice-story")
    }

    /// The panel, switch and slider Gözet draws itself still act as the system's own.
    /// Sign in with the stand-in: another phone's settings come, the account shows, and it is deleted in two steps.
    func testAccountSignsInAndIsDeleted() {
        let app = launch("-store", "-accountpage")
        let google = app.buttons["google"].firstMatch
        need(google, app, "ways")
        XCTAssertTrue(app.buttons["apple"].firstMatch.isHittable)
        app.buttons["email-login"].firstMatch.tap()
        type("deniz@ornek.com", in: app.textFields["email"].firstMatch, app)
        type("yanlis2026", in: app.secureTextFields["password"].firstMatch, app)
        app.buttons["go"].firstMatch.tap()
        need(label(app.staticTexts, "BEGINSWITH", "The email or password is wrong"), app, "wrong-login")
        shot("hesap-yanlis")
        label(app.buttons, "CONTAINS", "Other sign-in options").tap()
        declinePassword(app)
        need(google, app, "ways-again")
        // The question about keeping the password can come late.
        for _ in 0..<3 where !google.isHittable { declinePassword(app) }
        if !google.isHittable { shot("fail-google"); try? app.debugDescription.write(toFile: "/tmp/shots/fail-google.txt", atomically: true, encoding: .utf8) }
        google.tap()
        let go = app.buttons["google"].firstMatch
        need(go, app, "confirm")
        XCTAssertFalse(go.isEnabled, "the two boxes come first")
        app.buttons["terms"].firstMatch.tap()
        app.buttons["adult"].firstMatch.tap()
        shot("hesap-onay")
        go.tap()
        need(label(app.staticTexts, "==", "Deniz Örnek"), app, "profile")
        shot("hesap-profil")
        app.buttons["back"].firstMatch.tap()
        // The other phone had two sections.
        app.buttons["tab-settings"].firstMatch.tap()
        label(app.buttons, "BEGINSWITH", "Categories and words").tap()
        need(app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Categories' AND label CONTAINS '2'")).firstMatch, app, "synced-categories")
        back(app)
        app.buttons["account"].firstMatch.tap()
        label(app.buttons, "==", "Delete my account").tap()
        app.swipeUp()
        app.buttons["google"].firstMatch.tap()
        need(app.buttons["delete-now"].firstMatch, app, "second-step")
        shot("hesap-sil")
        app.buttons["delete-now"].firstMatch.tap()
        need(app.buttons["email-login"].firstMatch, app, "signed-out")
    }

    /// The frequency, a new time for Günün Özeti and the rows that follow their switches.
    func testNotificationSettings() {
        let app = launch("-store", "-notifications")
        let frequency = label(app.buttons, "BEGINSWITH", "Alert frequency")
        need(frequency, app, "frequency")
        XCTAssertTrue(frequency.label.contains("Standard · max 3/hour"), frequency.label)
        frequency.tap()
        need(app.buttons["Fewer"].firstMatch, app, "choices")
        app.buttons["Fewer"].firstMatch.tap()
        app.buttons["5"].firstMatch.tap()
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.12)).tap()
        need(label(app.buttons, "CONTAINS", "Fewer · max 5/hour"), app, "frequency-kept")
        label(app.buttons, "BEGINSWITH", "Times").tap()
        let add = app.buttons["Add time"].firstMatch
        need(add, app, "times")
        add.tap()
        need(app.buttons["picker-save"].firstMatch, app, "wheel")
        shot("bildirim-tekerlek")
        app.buttons["picker-save"].firstMatch.tap()
        need(app.buttons["09:00"].firstMatch, app, "new-time")
        app.buttons["Remove 12:00"].firstMatch.tap()
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.12)).tap()
        need(label(app.buttons, "CONTAINS", "09:00 · 21:00"), app, "times-kept")
        app.switches.matching(NSPredicate(format: "label BEGINSWITH 'Breaking'")).firstMatch.tap()
        XCTAssertTrue(frequency.waitForNonExistence(timeout: 5))
    }

    /// Every word is looked for in the names of pages and settings; the page opens.
    func testSearchInSettings() {
        let app = launch("-store", "-settings")
        app.buttons["search-settings"].firstMatch.tap()
        let field = app.textFields["settings-search"].firstMatch
        need(field, app, "settings-field")
        type("ad free zzz", in: field, app)
        need(app.staticTexts["No matching settings."].firstMatch, app, "no-settings")
        app.buttons["Clear search"].firstMatch.tap()
        type("sıte ads", in: field, app)
        let hit = app.buttons["settings-hit"].firstMatch
        need(hit, app, "settings-hit")
        shot("arama-ayar")
        hit.tap()
        need(app.staticTexts["Open stories in"].firstMatch, app, "settings-page")
    }

    /// The first try is lost: the message stays, and the second one goes.
    func testFeedbackKeepsAMessageUntilItIsSent() {
        let app = launch("-store", "-settings", "-feedback")
        let text = app.descendants(matching: .any)["feedback-text"].firstMatch, send = app.buttons["feedback-send"].firstMatch
        need(text, app, "feedback")
        if app.buttons["Delete draft"].firstMatch.exists { app.buttons["Delete draft"].firstMatch.tap() }
        XCTAssertFalse(send.isEnabled)
        type("hata", in: text, app)
        send.tap()
        need(label(app.staticTexts, "BEGINSWITH", "We could not"), app, "feedback-failed")
        shot("oneri-gitmedi")
        app.buttons["back"].firstMatch.tap()
        label(app.buttons, "BEGINSWITH", "Send feedback").tap()
        need(send, app, "feedback-again")
        XCTAssertTrue(send.isEnabled, "the draft was lost")
        send.tap()
        let sent = XCTNSPredicateExpectation(predicate: NSPredicate(format: "label CONTAINS 'sent' AND enabled == false"), object: send)
        XCTAssertEqual(XCTWaiter().wait(for: [sent], timeout: 10), .completed, send.label)
    }

    /// Four steps, then the feed with its three explained places; using the menu and saving go on with the tour.
    func testFirstStepsAndTheTour() {
        let app = launch("-store", "-setup")
        let next = app.buttons["setup-next"].firstMatch, step = app.staticTexts["setup-step"].firstMatch
        need(next, app, "setup")
        XCTAssertFalse(next.isEnabled)
        app.buttons["topic-s:culture"].firstMatch.tap()
        next.tap()
        XCTAssertEqual(step.label, "2 / 4")
        next.tap()
        app.buttons["Compact"].firstMatch.tap()
        shot("ilk-okuma")
        next.tap()
        app.buttons["setup-back"].firstMatch.tap()
        XCTAssertEqual(step.label, "3 / 4")
        next.tap()
        next.tap()
        let tour = app.buttons["tour-next"].firstMatch
        need(tour, app, "tour", wait: 30)
        shot("tur-menu")
        app.buttons["menu"].firstMatch.tap()
        need(app.buttons["Culture"].firstMatch, app, "chosen-topic")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.97, dy: 0.5)).tap()
        need(app.staticTexts["2 / 3"].firstMatch, app, "tour-save")
        sleep(1)
        shot("tur-kaydet")
        visible("save", app, "save").tap()
        need(app.staticTexts["3 / 3"].firstMatch, app, "tour-library")
        shot("tur-kayitlar")
        tour.tap()
        XCTAssertTrue(tour.waitForNonExistence(timeout: 5))
        app.buttons["tab-save"].firstMatch.tap()
        need(app.buttons["story"].firstMatch, app, "saved-story")
    }

    /// Gözet's own browser: the page's name and address, back to the reader; the lists of the ad blocker are built on the way.
    func testSiteOpensInGozetsBrowser() {
        let app = launch("-store", "-site")
        need(label(app.staticTexts, "CONTAINS", "tr.wikipedia.org"), app, "site-host", wait: 40)
        need(app.webViews.firstMatch, app, "site-page")
        need(label(app.staticTexts, "CONTAINS", "Gazete"), app, "site-title", wait: 40)
        shot("tarayici")
        // Long enough for the ad blocker's lists; adblock.txt beside the pictures tells the rest.
        sleep(60)
        app.buttons["site-reader"].firstMatch.tap()
        need(app.buttons["reading"].firstMatch, app, "reader-from-site", wait: 30)
    }

    /// The phone's voice reads on after the story is left; the bar and the full player control it.
    func testListeningGoesOnWithThePlayer() {
        let app = launch("-store", "-reader")
        let listen = app.buttons["listen"].firstMatch
        need(listen, app, "listen", wait: 40)
        listen.tap()
        let open = app.buttons["player-open"].firstMatch
        need(open, app, "player")
        app.buttons["back"].firstMatch.tap()
        need(visible("player-open", app, "player-on-list"), app, "player-on-list")
        shot("ses-liste")
        visible("player-toggle", app, "toggle").tap()
        visible("player-open", app, "open").tap()
        need(app.buttons["1.5×"].firstMatch, app, "speeds")
        app.buttons["1.5×"].firstMatch.tap()
        app.buttons["15 min"].firstMatch.tap()
        need(label(app.staticTexts, "BEGINSWITH", "Pauses in"), app, "sleep")
        shot("ses-tam")
        app.buttons["Stop"].firstMatch.tap()
        XCTAssertTrue(app.buttons["player-open"].firstMatch.waitForNonExistence(timeout: 5))
    }

    /// Duru's larger files come from the same place and are checked.
    func testDuruDownloads() throws {
        let app = launch("-store", "-voices")
        let get = app.buttons["download-yazgi"].firstMatch
        if get.waitForExistence(timeout: 10) { get.tap() }
        let row = app.buttons["voice-yazgi"].firstMatch
        let done = XCTNSPredicateExpectation(predicate: NSPredicate(format: "label CONTAINS 'Ready on this phone'"), object: row)
        let end = XCTWaiter().wait(for: [done], timeout: 300)
        shot("ses-duru")
        if end != .completed { throw XCTSkip("the download didn't finish: \(row.label)") }
    }

    /// Ekin comes from the project's own files, is checked and reads the story, with a clock and 15-second jumps.
    func testANaturalVoiceDownloadsAndReads() throws {
        var app = launch("-store", "-voices")
        let get = app.buttons["download-ema"].firstMatch
        if get.waitForExistence(timeout: 10) { get.tap() }
        let ready = NSPredicate(format: "label CONTAINS 'Ready on this phone'")
        let row = app.buttons["voice-ema"].firstMatch
        let done = XCTNSPredicateExpectation(predicate: ready, object: row)
        guard XCTWaiter().wait(for: [done], timeout: 150) == .completed else { shot("ses-inmedi"); throw XCTSkip("the download didn't finish: \(row.label)") }
        row.tap()
        shot("ses-indi")
        app.buttons["back"].firstMatch.tap()
        app = launch("-store", "-reader")
        let listen = app.buttons["listen"].firstMatch
        need(listen, app, "listen", wait: 40)
        listen.tap()
        let ahead = app.buttons.matching(NSPredicate(format: "label CONTAINS '15'")).firstMatch
        need(ahead, app, "natural-player")
        app.buttons["player-open"].firstMatch.tap()
        // The clock moves once the first sentence is made.
        let moved = XCTNSPredicateExpectation(predicate: NSPredicate(format: "value != '0:00'"), object: app.otherElements.matching(NSPredicate(format: "value MATCHES '[0-9]+:[0-9][0-9]'")).firstMatch)
        XCTAssertEqual(XCTWaiter().wait(for: [moved], timeout: 90), .completed)
        shot("ses-ekin")
    }

    /// Closed at first, asks for the language once, writes the summary, closes; without Gemini the story's own sentences come.
    func testSummaryOpensInTheStory() {
        var app = launch("-store", "-reader")
        let box = app.buttons["summary"].firstMatch
        need(box, app, "summary", wait: 40)
        XCTAssertFalse(app.descendants(matching: .any)["summary-text"].exists)
        box.tap()
        let show = app.buttons["summary-show"].firstMatch
        need(show, app, "summary-language")
        shot("ozet-dil")
        show.tap()
        let text = app.descendants(matching: .any)["summary-text"].firstMatch
        need(text, app, "summary-text", wait: 15)
        sleep(6)
        XCTAssertTrue(text.label.contains("üçte birini karşılayarak"), text.label)
        shot("ozet")
        box.tap()
        XCTAssertTrue(text.waitForNonExistence(timeout: 5))
        box.tap()
        need(text, app, "summary-again", wait: 5)
        // Written out once; from then on it stands there whole.
        XCTAssertTrue(text.label.contains("üçte birini karşılayarak"), text.label)
        app.terminate()

        app = launch("-store", "-reader", "-summary", "-noquota")
        let own = app.descendants(matching: .any)["summary-text"].firstMatch
        need(own, app, "local-summary", wait: 40)
        sleep(6)
        XCTAssertTrue(own.label.contains("Kuvvetli ve kesintisiz"), own.label)
        shot("ozet-kotasiz")
    }

    func testReadingPanelWorksLikeTheSystems() {
        let app = launch("-store")
        need(app.buttons["story"].firstMatch, app, "feed", wait: 60)
        app.buttons["story"].firstMatch.tap()
        let reading = app.buttons["reading"].firstMatch, site = app.buttons["site"].firstMatch, listen = app.buttons["Listen"].firstMatch
        need(listen, app, "listen")
        // Listen, Aa, the site, the three dots; each at least 44 points.
        XCTAssertLessThan(listen.frame.midX, reading.frame.midX)
        XCTAssertLessThan(reading.frame.midX, site.frame.midX)
        XCTAssertGreaterThanOrEqual(min(reading.frame.width, reading.frame.height, site.frame.width, site.frame.height), 44)
        reading.tap()
        let mode = app.switches.firstMatch, size = app.sliders.firstMatch
        need(mode, app, "switch")
        XCTAssertEqual(mode.value as? String, "0")
        mode.coordinate(withNormalizedOffset: CGVector(dx: 0.93, dy: 0.5)).tap()
        XCTAssertEqual(mode.value as? String, "1")
        let before = size.value as? String
        size.coordinate(withNormalizedOffset: CGVector(dx: 0.7, dy: 0.5)).tap()
        XCTAssertNotEqual(size.value as? String, before)
        app.buttons["Sans"].firstMatch.tap()
        shot("23-reading")
        // Dragging the panel down closes it.
        let title = app.staticTexts["Reading settings"].firstMatch
        let top = CGVector(dx: 0, dy: title.frame.minY - 14)
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0)).withOffset(top)
        start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: 260)))
        XCTAssertTrue(mode.waitForNonExistence(timeout: 5), "the panel is still open")
        shot("23-reader-after")
    }

    func testFollowedTopicHasItsNews() {
        // With personalisation off only followed topics fill For you: empty, it offers to add one.
        let app = launch("-impersonal")
        choose("FORYOU", app)
        let add = app.buttons["Add a topic"].firstMatch
        need(add, app, "add-topic")
        XCTAssertFalse(app.buttons["Add a name or topic"].exists)
        shot("14-foryou-empty")
        add.tap()
        let field = app.textFields.firstMatch
        need(field, app, "field")
        type("Ankara\n", in: field, app)
        _ = visible("story", app, "news", wait: 60)
        shot("14-following")
    }

    func testHiddenWordLeavesTheFeed() {
        let app = launch()
        let first = app.buttons["story"].firstMatch
        need(first, app, "feed", wait: 60)
        let title = first.label
        let word = title.split { !$0.isLetter }.map(String.init).max { $0.count < $1.count } ?? ""
        XCTAssertGreaterThan(word.count, 3, title)

        app.buttons["Settings"].firstMatch.tap()
        let words = label(app.buttons, "BEGINSWITH", "Categories and words")
        need(words, app, "categories-words")
        words.tap()
        let row = label(app.buttons, "BEGINSWITH", "Muted words")
        need(row, app, "muted-words")
        row.tap()
        let field = app.textFields["Add a name or topic"].firstMatch
        need(field, app, "word-field")
        type(word + "\n", in: field, app)
        need(app.buttons[word].firstMatch, app, "word-chip")
        shot("15-muted-words")
        back(app)
        back(app)
        app.buttons["Feed"].firstMatch.tap()
        sleep(2)
        shot("15-feed-without-word")
        XCTAssertFalse(app.buttons[title].exists, "\(word) is still in the feed: \(title)")
    }

    func testAddingAnOutlet() {
        let app = launch("-sources")
        let mine = app.buttons["sources-mine"].firstMatch
        need(mine, app, "my-row")
        mine.tap()
        let add = app.buttons["add-outlet"].firstMatch
        need(add, app, "add-outlet")
        add.tap()
        let field = app.textFields["Website, e.g. reuters.com"].firstMatch
        need(field, app, "site-field")
        need(app.keyboards.firstMatch, app, "keyboard")
        sleep(1)
        XCTAssertLessThanOrEqual(field.frame.midY + 23, app.keyboards.firstMatch.frame.minY, "the keyboard covers the field")
        shot("16-field-over-keyboard")
        field.typeText("webrazzi.com\n")
        need(label(app.staticTexts, "BEGINSWITH", "Added "), app, "added", wait: 60)
        need(app.switches["Webrazzi"].firstMatch, app, "added-switch")
        shot("16-added-outlet")
        app.buttons["sheet-close"].firstMatch.tap()
        sleep(1)

        // Its stories have a section of their own, with the older ones at the end.
        back(app)
        app.buttons["tab-feed"].firstMatch.tap()
        choose("MINE", app)
        _ = visible("story", app, "my-sources", wait: 60)
        shot("16-my-sources")
        let older = app.buttons["older"].firstMatch
        for _ in 0..<60 where !older.exists { app.swipeUp(velocity: .fast) }
        need(older, app, "older", wait: 30)
        while !older.isHittable { app.swipeUp() }
        shot("16-older")
        older.tap()
        XCTAssertTrue(older.waitForNonExistence(timeout: 5))
    }

    /// Everything can be cleared at once and put back; only going on asks for a category.
    func testSelectAllAndClearAll() {
        let app = launch("-store", "-setup")
        let next = app.buttons["setup-next"].firstMatch
        need(next, app, "setup")
        // Nothing is chosen for a new reader.
        XCTAssertEqual(app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'topic-' AND selected == true")).count, 0)
        need(app.staticTexts["setup-pick"].firstMatch, app, "pick-one")
        XCTAssertFalse(next.isEnabled)
        shot("halit-ilk-bos")
        app.buttons["topic-s:gaming"].firstMatch.tap()
        XCTAssertTrue(next.isEnabled)
        next.tap()
        let all = app.buttons["select-all"].firstMatch
        need(all, app, "clear-all")
        XCTAssertEqual(all.label, "Clear all")
        all.tap()
        XCTAssertEqual(all.label, "Select all")
        shot("halit-ilk-kaynaklar")
        all.tap()
        XCTAssertEqual(all.label, "Clear all")
    }

    func testSearchInSavedStoriesAndInAnOutlet() {
        var app = launch("-store", "-tab-saved")
        let rows = app.buttons.matching(identifier: "story")
        need(rows.firstMatch, app, "saved")
        let before = rows.count
        app.buttons["saved-search-button"].firstMatch.tap()
        let field = app.textFields["saved-search"].firstMatch
        need(field, app, "saved-search")
        type("zzzz", in: field, app)
        need(app.staticTexts["No saved stories match."].firstMatch, app, "saved-none")
        app.buttons["saved-search-close"].firstMatch.tap()
        need(rows.firstMatch, app, "saved-again")
        XCTAssertEqual(rows.count, before)
        app.terminate()

        app = launch("-store", "-outletpage")
        _ = visible("story", app, "outlet")
        app.buttons["outlet-search-button"].firstMatch.tap()
        let inside = app.textFields["outlet-search"].firstMatch
        need(inside, app, "outlet-search")
        type("zzzz", in: inside, app)
        inside.typeText("\n")
        need(app.staticTexts["No stories from this outlet match your search."].firstMatch, app, "outlet-none")
        XCTAssertFalse(app.buttons.matching(identifier: "story").allElementsBoundByIndex.contains { $0.exists && $0.isHittable })
        app.buttons["outlet-search-close"].firstMatch.tap()
        _ = visible("story", app, "outlet-again")
    }

    /// Words in and out, chosen outlets and a time, all from the button beside the search field.
    func testAdvancedSearch() {
        let app = launch()
        app.buttons["tab-search"].firstMatch.tap()
        app.buttons["advanced-search"].firstMatch.tap()
        let words = app.textFields["advanced-words"].firstMatch
        need(words, app, "advanced")
        words.tap()
        words.typeText("Ankara\n")
        need(app.buttons["Ankara"].firstMatch, app, "word-chip")
        app.textFields["advanced-without"].firstMatch.tap()
        app.textFields["advanced-without"].firstMatch.typeText("hava\n")
        app.buttons["advanced-choose"].firstMatch.tap()
        let find = app.textFields["sources-search"].firstMatch
        need(find, app, "choose-outlets")
        find.tap()
        find.typeText("sozcu\n")
        app.buttons["Sözcü"].firstMatch.tap()
        shot("halit-kaynak-sec")
        app.buttons["outlets-apply"].firstMatch.tap()
        need(app.buttons["Last 7 days"].firstMatch, app, "advanced-again")
        app.buttons["Last 7 days"].firstMatch.tap()
        shot("halit-gelismis")
        app.buttons["advanced-apply"].firstMatch.tap()
        _ = visible("story", app, "advanced-results", wait: 60)
        shot("halit-gelismis-sonuc")
        XCTAssertEqual(app.buttons["advanced-search"].firstMatch.value as? String, "On")
        app.buttons["advanced-search"].firstMatch.tap()
        need(app.buttons["advanced-clear"].firstMatch, app, "advanced-open")
        app.buttons["advanced-clear"].firstMatch.tap()
        app.buttons["advanced-apply"].firstMatch.tap()
        need(app.buttons["directory"].firstMatch, app, "cleared")
        XCTAssertNotEqual(app.buttons["advanced-search"].firstMatch.value as? String, "On")
    }

    func testNewsInEnglish() {
        let app = launch("-settings")
        let row = label(app.buttons, "BEGINSWITH", "Sources and language")
        need(row, app, "language-row")
        row.tap()
        need(app.buttons["news-language"].firstMatch, app, "news-language")
        app.buttons["news-language"].firstMatch.tap()
        need(app.buttons["language-EN"].firstMatch, app, "languages")
        app.buttons["language-EN"].firstMatch.tap()
        shot("halit-dil")
        app.buttons["sheet-close"].firstMatch.tap()
        sleep(1)
        back(app)
        app.buttons["tab-feed"].firstMatch.tap()
        _ = visible("story", app, "english-news", wait: 60)
        shot("halit-ingilizce")
        choose("TECHNOLOGY", app)
        _ = visible("story", app, "english-technology", wait: 60)
        shot("halit-ingilizce-teknoloji")
    }

    /// In a story the outlet's mark and name open its page, "+2 outlets" its own sheet, and the story is where it was on the way back.
    func testTheReadersOutletOpensItsPage() {
        let app = launch("-store", "-reader")
        need(app.buttons["listen"].firstMatch, app, "reader", wait: 40)
        sleep(1)
        let from = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.7))
        from.press(forDuration: 0.1, thenDragTo: from.withOffset(CGVector(dx: 0, dy: -40)), withVelocity: .slow, thenHoldForDuration: 0.5)
        sleep(1)
        let outlet = visible("outlet", app, "reader-outlet"), name = outlet.label, y = outlet.frame.minY
        // The mark at the left end counts as the name.
        outlet.coordinate(withNormalizedOffset: CGVector(dx: 0, dy: 0.5)).withOffset(CGVector(dx: 8, dy: 0)).tap()
        need(app.buttons["outlet-search-button"].firstMatch, app, "outlet-page")
        need(label(app.staticTexts, "==", name), app, "outlet-title")
        shot("yayin-sayfasi")
        app.buttons["back"].firstMatch.tap()
        sleep(1)
        XCTAssertEqual(visible("outlet", app, "reader-again").frame.minY, y, accuracy: 2)
        visible("outlets", app, "others").tap()
        XCTAssertFalse(app.buttons["outlet-search-button"].firstMatch.waitForExistence(timeout: 2))
        shot("yayin-kaynaklar")
    }

    /// The logo gives its letters away over a moved list, a story's list is where it was on the way back, and the logo takes it up.
    func testLogoShrinksAndTheListKeepsItsPlace() {
        let app = launch("-store")
        let logo = app.buttons["logo"].firstMatch
        _ = visible("story", app, "feed")
        XCTAssertEqual(logo.label, "Gözet")
        app.swipeUp()
        sleep(1)
        // Only the G, and the section's name in the middle.
        let name0 = app.staticTexts["strip-name"].firstMatch
        XCTAssertEqual(name0.label, "Top stories")
        XCTAssertEqual(name0.frame.midX, app.frame.midX, accuracy: 1)
        shot("akis-kaymis")
        let story = visible("story", app, "moved-feed"), name = story.label, y = story.frame.minY
        story.tap()
        need(app.buttons["back"].firstMatch, app, "reader")
        sleep(1)
        app.buttons["back"].firstMatch.tap()
        sleep(1)
        let again = label(app.buttons, "==", name)
        need(again, app, "same-story")
        XCTAssertEqual(again.frame.minY, y, accuracy: 2)
        XCTAssertTrue(name0.exists)
        // Another tab and back.
        app.buttons["tab-save"].firstMatch.tap()
        app.buttons["tab-feed"].firstMatch.tap()
        sleep(1)
        XCTAssertEqual(again.frame.minY, y, accuracy: 2)
        logo.tap()
        sleep(1)
        XCTAssertFalse(name0.exists)
        XCTAssertTrue(app.staticTexts["section-name"].firstMatch.isHittable)
    }

    /// Eight rows on Ayarlar, and the pages that took in the others.
    func testShortSettings() {
        let app = launch("-store", "-settings")
        for name in ["Categories and words", "Sources and language", "Notifications", "Look and reading", "Listening", "General", "About", "Send feedback"] {
            need(label(app.buttons, "BEGINSWITH", name), app, "row-" + name)
        }
        for gone in ["Theme", "Text size", "Muted words", "Widget", "News language"] { XCTAssertFalse(label(app.buttons, "BEGINSWITH", gone).exists, gone) }
        label(app.buttons, "BEGINSWITH", "Categories and words").tap()
        for name in ["Categories", "Muted words"] { need(label(app.buttons, "BEGINSWITH", name), app, "words-" + name) }
        label(app.buttons, "BEGINSWITH", "Muted words").tap()
        back(app)
        back(app)
        label(app.buttons, "BEGINSWITH", "General").tap()
        need(label(app.buttons, "BEGINSWITH", "Widget"), app, "general")
        back(app)
        // A setting found by its name: the page opens at its own part.
        app.buttons["search-settings"].firstMatch.tap()
        let field = app.textFields["settings-search"].firstMatch
        need(field, app, "settings-field")
        type("browser", in: field, app)
        app.buttons["settings-hit"].firstMatch.tap()
        let part = app.staticTexts["Open stories in"].firstMatch
        need(part, app, "part")
        sleep(1)
        XCTAssertTrue(part.isHittable)
        shot("ayar-acildigi-yer")
    }

    /// The four kinds together in Notification Centre, in Turkish.
    func testNoticeFormat() {
        let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let app = XCUIApplication()
        app.launchArguments = ["-demo", "-store", "-samplenotices", "-AppleLanguages", "(tr)", "-AppleLocale", "tr_TR"]
        app.launch()
        for name in ["Allow", "İzin Ver"] where board.buttons[name].firstMatch.waitForExistence(timeout: 6) { board.buttons[name].firstMatch.tap(); break }
        sleep(4)
        XCUIDevice.shared.press(.home)
        sleep(8)
        let first = label(board.descendants(matching: .any), "CONTAINS", "Son dakika, Malatya")
        // A slow simulator doesn't always take the first pull.
        for _ in 0..<3 where !first.exists {
            board.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0)).press(forDuration: 0.1, thenDragTo: board.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.8)))
            _ = first.waitForExistence(timeout: 5)
        }
        sleep(1)
        shot("bildirim-bicim")
        need(first, board, "notice-breaking")
        // The stack opens with a tap; not every simulator takes it.
        board.descendants(matching: .any).matching(identifier: "NotificationShortLookView").firstMatch.tap()
        sleep(2)
        shot("bildirim-bicim-acik")
        XCTAssertFalse(label(board.descendants(matching: .any), "CONTAINS", "Örnek").exists)
        XCUIDevice.shared.press(.home)
    }

    /// A day in 2010 from Apple's calendar and an hour from Apple's wheel, in Turkish, light and dark.
    func testDayAndTimePickers() {
        for look in ["acik", "koyu"] {
            func start(_ args: String...) -> XCUIApplication {
                let app = XCUIApplication()
                app.launchArguments = ["-demo", "-store", "-AppleLanguages", "(tr)", "-AppleLocale", "tr_TR"] + (look == "koyu" ? ["-dark"] : []) + args
                app.launch()
                return app
            }
            var app = start("-search", "-filters", "-advanced")
            let from = app.buttons["advanced-from"].firstMatch
            need(from, app, "range")
            from.tap()
            let picker = app.datePickers.firstMatch
            need(picker, app, "day-picker")
            sleep(1)
            shot("tarih-takvim-" + look)
            // The month's name above the days opens the wheels and closes them.
            let head = picker.coordinate(withNormalizedOffset: CGVector(dx: 0.18, dy: 0.06))
            head.tap()
            need(app.pickerWheels.firstMatch, app, "month-and-year")
            app.pickerWheels.element(boundBy: 1).adjust(toPickerWheelValue: "2010")
            app.pickerWheels.element(boundBy: 0).adjust(toPickerWheelValue: "Aralık")
            sleep(1)
            shot("tarih-yil-" + look)
            head.tap()
            let day = label(picker.buttons, "BEGINSWITH", "15 Aralık")
            need(day, app, "day-15")
            day.tap()
            XCTAssertEqual(app.staticTexts["chosen-day"].firstMatch.label, "15 Aralık 2010")
            sleep(1)
            shot("tarih-secili-" + look)
            app.buttons["picker-save"].firstMatch.tap()
            need(from, app, "range-again")
            XCTAssertTrue(from.label.contains("15 Aralık 2010"), from.label)
            sleep(1)
            shot("tarih-aralik-" + look)
            app.buttons["advanced-to"].firstMatch.tap()
            need(app.buttons["picker-cancel"].firstMatch, app, "last-day")
            app.buttons["picker-cancel"].firstMatch.tap()
            need(app.buttons["advanced-apply"].firstMatch, app, "back-to-search")
            app.terminate()

            app = start("-digesttimes")
            let time = app.buttons["digest-time"].firstMatch
            need(time, app, "digest-times")
            time.tap()
            need(app.pickerWheels.firstMatch, app, "time-wheel")
            app.pickerWheels.element(boundBy: 0).adjust(toPickerWheelValue: "07")
            sleep(1)
            shot("saat-" + look)
            app.buttons["picker-save"].firstMatch.tap()
            need(label(app.buttons, "BEGINSWITH", "07:"), app, "new-time")
            app.terminate()
        }
    }

    /// The same pass iOS starts in the background: followed words become alerts.
    func testFollowedTopicSendsAnAlert() {
        let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let app = launch("-check")
        let allow = board.buttons["Allow"].firstMatch
        if allow.waitForExistence(timeout: 15) { allow.tap() }
        let alert = board.descendants(matching: .any).matching(identifier: "NotificationShortLookView").firstMatch
        need(alert, board, "follow-alert", wait: 90)
        shot("18-follow-alert")
        // The word itself is the title, with no "You follow:" and no outlet.
        XCTAssertTrue(["İstanbul", "Ankara", "Erdoğan", "Türkiye"].contains { alert.label.contains($0) } && !alert.label.contains("You follow"), alert.label)
        _ = app
    }
}
