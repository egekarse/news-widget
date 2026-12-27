import QuartzCore
import SwiftUI

/// From the whole logo (0) to the G with the section's name beside it (1), under the finger: "özet" fades where it stands, then the
/// name comes up from under the line and settles in the middle of the screen (Ege's choices, Dec 27; shared drawings:
/// ortak-tasarim/logo-gecisi.md and kategori-basligi.md). Its own object, so that a moving list draws nothing but the logo anew.
@MainActor
final class LogoMotion: ObservableObject {
    /// Where it begins, and the way from the large name's middle in the list to the small one's in the strip at the usual text size.
    nonisolated static let start = 8.0, way = 47.0

    @Published private(set) var p = 0.0 { didSet { if (p >= 0.5) != (oldValue >= 0.5) { crossed(p >= 0.5) } } }
    /// Told when the strip's name takes over from the list's, and back.
    var crossed: (Bool) -> Void = { _ in }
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
        if still { p = s > 38 * way / Self.way ? 1 : 0 } else if once { p = Self.target(s, way) >= 0.5 ? 1 : 0 }
        wake()
    }

    private func wake() {
        if still {
            // Nothing slides or fades: the small name is there when the large one has just gone.
            let s = places[section] ?? 0, more = way / Self.way
            if s > 38 * more, p != 1 { p = 1 } else if s <= 20 * more, p != 0 { p = 0 }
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

/// The small name in the middle of the screen, not of the room that is left; a long one moves off the middle rather than touch the G
/// or the drawings, and is cut only when it fills the room.
struct StripName: Layout {
    /// 10 after the G, and what the order and the bell take at the right.
    static let left: CGFloat = 80.2, right: CGFloat = 96

    static func place(_ name: CGFloat, in screen: CGFloat) -> (x: CGFloat, width: CGFloat) {
        let end = screen - right, w = min(name, end - left)
        return (max(left, min(screen / 2 - w / 2, end - w)), w)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        CGSize(width: proposal.width ?? 0, height: subviews.first?.sizeThatFits(.unspecified).height ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let name = subviews.first else { return }
        let at = Self.place(name.sizeThatFits(.unspecified).width, in: bounds.width)
        name.place(at: CGPoint(x: bounds.minX + at.x, y: bounds.midY), anchor: .leading, proposal: ProposedViewSize(width: at.width, height: nil))
    }
}
