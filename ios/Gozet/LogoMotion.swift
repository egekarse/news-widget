import QuartzCore
import SwiftUI

/// From the whole logo (0) to the G with the section's name beside it (1), under the finger: "özet" fades where it stands, then the
/// name comes up from under the line and settles beside the G (Ege's choice, Dec 27; shared drawing: ortak-tasarim/logo-gecisi.md).
/// Its own object, so that a moving list draws nothing but the logo anew.
@MainActor
final class LogoMotion: ObservableObject {
    /// Where it begins, and the way from the name's place in the list to its place beside the G at the usual text size.
    nonisolated static let start = 8.0, way = 36.5

    @Published private(set) var p = 0.0
    /// Large text makes the name's row taller; the row says how far its middle is then.
    var way = LogoMotion.way { didSet { if way != oldValue { wake() } } }
    var still = false { didSet { if still != oldValue { wake() } } }
    private var section = Topic.top
    private var places: [String: Double] = [:]
    private var movedAt = 0.0
    /// What the list says of itself where the system tells (iOS 18): a finger resting on it holds the logo where it is.
    private var held: Bool?
    private var turned = false
    private var link: CADisplayLink?
    private var last = 0.0

    nonisolated static func target(_ s: Double, _ way: Double) -> Double { min(1, max(0, (s - start) / way)) }
    nonisolated static func fade(_ p: Double) -> Double { let t = min(1, max(0, p / 0.44)); return t * t * (3 - 2 * t) }
    /// One frame closer: slow fingers are followed exactly, a flick is caught up with in about 120 ms, and a logo left halfway goes to
    /// the nearer end.
    nonisolated static func step(_ p: Double, _ target: Double, _ dt: Double, following: Bool) -> Double {
        let to = following ? target : target >= 0.5 ? 1 : 0
        let gap = to - p, by = dt * (following ? 14 * abs(gap) + 3 : 7 * abs(gap) + 1.4)
        return abs(gap) <= by ? to : p + (gap < 0 ? -by : by)
    }

    #if DEBUG
    /// -scrolly holds a list a few points down, for a picture of the logo on its way.
    func hold() { held = true; turned = false; wake() }
    #endif

    func now(_ topic: String, _ y: Double) {
        guard places[topic] != y else { return }
        places[topic] = y
        guard topic == section else { return }
        movedAt = CACurrentMediaTime()
        turned = false
        wake()
    }

    func phase(_ topic: String, held now: Bool) { if topic == section { held = now; wake() } }

    /// Another section: the logo goes to where that list is. When the screen opens it is there at once.
    func show(_ topic: String, at once: Bool = false) {
        section = topic
        held = nil
        turned = true
        let s = places[topic] ?? 0
        if still { p = s > 24 ? 1 : 0 } else if once { p = Self.target(s, way) >= 0.5 ? 1 : 0 }
        wake()
    }

    private func wake() {
        if still {
            let s = places[section] ?? 0
            if s > 24, p != 1 { p = 1 } else if s <= 4, p != 0 { p = 0 }
            return
        }
        guard link == nil else { return }
        last = 0
        let l = CADisplayLink(target: self, selector: #selector(tick))
        l.add(to: .main, forMode: .common)
        link = l
    }

    @objc private func tick(_ l: CADisplayLink) {
        let dt = last == 0 ? 1.0 / 60 : min(0.034, l.timestamp - last)
        last = l.timestamp
        let target = Self.target(places[section] ?? 0, way)
        let following = !turned && (held ?? (CACurrentMediaTime() - movedAt < 0.11))
        let next = Self.step(p, target, dt, following: following)
        if next != p { p = next }
        // Done at an end, or under a finger that rests.
        if next == (following ? target : target >= 0.5 ? 1 : 0), !following || held == true || next == 0 || next == 1 { stop() }
    }

    private func stop() {
        link?.invalidate()
        link = nil
    }
}
