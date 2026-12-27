import XCTest

extension AppSettings {
    /// A reader with the sections earlier versions began with.
    static var usual: AppSettings {
        var s = AppSettings()
        s.topics = usualTopics
        return s
    }
}

final class FirstTopicsTests: XCTestCase {
    /// A new reader starts with none; a phone that is already set up keeps what it has, also when it never wrote it down.
    func testOnlyANewReaderStartsWithoutTopics() throws {
        XCTAssertEqual(AppSettings().topics, [])
        func read(_ json: String) throws -> [String] { try JSONDecoder().decode(AppSettings.self, from: Data(json.utf8)).topics }
        XCTAssertEqual(try read(#"{"onboarded":true}"#), AppSettings.usualTopics)
        XCTAssertEqual(try read(#"{"onboarded":true,"topics":["SPORTS","s:gaming"]}"#), ["SPORTS", "s:gaming"])
        XCTAssertEqual(try read(#"{"topics":[]}"#), [])
        XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(AppSettings())).topics, [])
    }
}
