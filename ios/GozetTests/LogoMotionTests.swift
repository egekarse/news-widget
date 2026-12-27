import XCTest

/// The shared drawing's table (ortak-tasarim/kategori-basligi.md): a way of 47 points.
final class LogoMotionTests: XCTestCase {
    func testTheLogoFollowsTheList() {
        for (s, p) in [(-40.0, 0.0), (0, 0), (8, 0), (14, 0.128), (20, 0.255), (31.5, 0.5), (38, 0.638), (55, 1), (900, 1)] {
            XCTAssertEqual(LogoMotion.target(s, LogoMotion.way), p, accuracy: 0.001)
        }
        for (p, gone) in [(0.0, 0.0), (0.12, 0.18), (0.21, 0.46), (0.36, 0.91), (0.45, 1), (1, 1)] {
            XCTAssertEqual(LogoMotion.fade(p), gone, accuracy: 0.015)
        }
    }

    func testTheSmallNameIsInTheMiddleAndTouchesNothing() {
        // An iPhone 17 and the narrowest one: a short name, Havacılık ve Uzay, one that leaves the middle, one that fills the room.
        for screen in [402, 375] as [CGFloat] {
            XCTAssertEqual(StripName.place(66, in: screen).x, screen / 2 - 33, accuracy: 0.01)
            XCTAssertEqual(StripName.place(144, in: screen).x, screen / 2 - 72, accuracy: 0.01)
            let room = screen - 96 - 80.2
            let long = StripName.place(room - 2, in: screen)
            XCTAssertEqual(long.x + long.width, screen - 96, accuracy: 0.01)
            XCTAssertEqual(StripName.place(500, in: screen).x, 80.2, accuracy: 0.01)
            XCTAssertEqual(StripName.place(500, in: screen).width, room, accuracy: 0.01)
        }
    }

    func testAFlickIsCaughtUpWithAndHalfwayGoesToTheNearerEnd() {
        func frames(_ from: Double, _ target: Double, following: Bool) -> (Double, Int) {
            var p = from, n = 0
            while n < 200 {
                let next = LogoMotion.step(p, target, 1.0 / 60, following: following)
                if next == p { break }
                (p, n) = (next, n + 1)
            }
            return (p, n)
        }
        let flick = frames(0, 1, following: true)
        XCTAssertEqual(flick.0, 1)
        XCTAssertTrue((6...10).contains(flick.1), "\(flick.1)")
        XCTAssertEqual(frames(0.4, 0.4, following: false).0, 0)
        let on = frames(0.6, 0.6, following: false)
        XCTAssertEqual(on.0, 1)
        XCTAssertTrue(on.1 <= 12, "\(on.1)")
        // A slow finger: the logo is where the finger is.
        XCTAssertEqual(LogoMotion.step(0.40, 0.42, 1.0 / 60, following: true), 0.42)
    }
}
