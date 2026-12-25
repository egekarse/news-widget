import Foundation

/// The two writes a send makes. Each is false when the rules refuse it, so tests can stand in for Firestore.
protocol FeedbackStore: Sendable {
    /// Creates feedback/{id}.
    func create(_ id: String, kind: String, message: String) async throws -> Bool
    /// Writes the same kind and text again, changing nothing. The rules allow it only when they match.
    func confirm(_ id: String, kind: String, message: String) async throws -> Bool
}

/// Sending an idea or a problem report so that a lost answer never loses it or sends it twice.
enum Feedback {
    static let limit = 1500

    /// True only when the message is known to be there. A create can be refused because an earlier try did arrive and only its
    /// answer was lost: then the same words under the same id are accepted once more, which proves it.
    static func send(issue: Bool, _ text: String, id: UUID, store: any FeedbackStore, limit seconds: Double = 15) async -> Bool {
        let message = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !message.isEmpty, message.utf16.count <= limit else { return false }
        let kind = issue ? "issue" : "idea", key = id.uuidString.lowercased()
        // Firestore waits for a connection for as long as it takes, so the first of the answer and the clock counts.
        return await withCheckedContinuation { c in
            let once = Once(c)
            Task {
                do {
                    if try await store.create(key, kind: kind, message: message) { return once.give(true) }
                    once.give(try await store.confirm(key, kind: kind, message: message))
                } catch { once.give(false) }
            }
            Task {
                try? await Task.sleep(for: .seconds(seconds))
                once.give(false)
            }
        }
    }

    private final class Once: @unchecked Sendable {
        private let lock = NSLock()
        private var waiting: CheckedContinuation<Bool, Never>?
        init(_ c: CheckedContinuation<Bool, Never>) { waiting = c }
        func give(_ value: Bool) {
            let c = lock.withLock { () -> CheckedContinuation<Bool, Never>? in defer { waiting = nil }; return waiting }
            c?.resume(returning: value)
        }
    }
}
