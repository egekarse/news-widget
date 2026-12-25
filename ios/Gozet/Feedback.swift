import FirebaseCore
import FirebaseFirestore
import SwiftUI

/// Ideas and problem reports, kept in Firestore without a name, an address or anything about the phone (Android's Feedback.kt).
extension Feedback {
    static var available: Bool {
        #if DEBUG
        if StoreDemo.on { return true }
        #endif
        return Services.accounts != nil
    }

    private static func store() -> (any FeedbackStore)? {
        #if DEBUG
        if StoreDemo.on { return DemoFeedback() }
        #endif
        return Services.start().map { FirestoreFeedback(db: Firestore.firestore(app: $0.accounts)) }
    }

    static func send(issue: Bool, _ text: String, id: UUID) async -> Bool {
        guard let store = store() else { return false }
        return await send(issue: issue, text, id: id, store: store)
    }

    private struct FirestoreFeedback: FeedbackStore, @unchecked Sendable {
        let db: Firestore

        private func allowed(_ write: () async throws -> Void) async throws -> Bool {
            do { try await write(); return true } catch let e as NSError
                where e.domain == FirestoreErrorDomain && e.code == FirestoreErrorCode.permissionDenied.rawValue { return false }
        }
        func create(_ id: String, kind: String, message: String) async throws -> Bool {
            try await allowed { try await db.collection("feedback").document(id).setData(["k": kind, "m": message, "at": FieldValue.serverTimestamp()]) }
        }
        func confirm(_ id: String, kind: String, message: String) async throws -> Bool {
            try await allowed { try await db.collection("feedback").document(id).setData(["k": kind, "m": message], merge: true) }
        }
    }

    #if DEBUG
    /// The first try of the word "hata" fails, for the tests.
    private struct DemoFeedback: FeedbackStore {
        nonisolated(unsafe) private static var tries = 0
        func create(_ id: String, kind: String, message: String) async throws -> Bool {
            try? await Task.sleep(for: .milliseconds(600))
            Self.tries += 1
            return !(message.contains("hata") && Self.tries == 1)
        }
        func confirm(_ id: String, kind: String, message: String) async throws -> Bool { false }
    }
    #endif
}

/// Written but not known to have arrived: stays on the phone with its number until it is sent or deleted.
struct FeedbackDraft: Codable {
    var issue: Bool
    var message: String
    var id: UUID
    private static let key = "feedback.draft"

    static var kept: FeedbackDraft? { UserDefaults.standard.data(forKey: key).flatMap { try? JSONDecoder().decode(Self.self, from: $0) } }
    static func keep(_ d: FeedbackDraft?) {
        if let d, let data = try? JSONEncoder().encode(d) { UserDefaults.standard.set(data, forKey: key) } else { UserDefaults.standard.removeObject(forKey: key) }
    }
}

struct FeedbackPage: View {
    private enum Notice { case none, sent, failed }
    @State private var issue = FeedbackDraft.kept?.issue ?? false
    @State private var message = FeedbackDraft.kept?.message ?? ""
    @State private var id = FeedbackDraft.kept?.id
    @State private var kept = FeedbackDraft.kept != nil
    @State private var busy = false
    @State private var notice = Notice.none
    @FocusState private var focused: Bool

    private var length: Int { message.utf16.count }
    private var empty: Bool { message.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    var body: some View {
        GroupsPage(title: "feedback_title") {
            RowGroup {
                Menu {
                    // A changed message is a new one.
                    Picker("feedback_title", selection: Binding(get: { issue }, set: { if $0 != issue { issue = $0; changed() } })) {
                        Label { Text("feedback_idea") } icon: { Image("ic_edit") }.tag(false)
                        Label { Text("feedback_bug") } icon: { Image("ic_feedback") }.tag(true)
                    }
                } label: {
                    HStack(spacing: 12) {
                        Ico(issue ? "feedback" : "edit", 20).foregroundStyle(Color("AccentColor"))
                        Text(issue ? LocalizedStringKey("feedback_bug") : LocalizedStringKey("feedback_idea")).typo(16, 22, .semibold).foregroundStyle(Color("Ink"))
                        Spacer(minLength: 0)
                        Chevron(turned: 90)
                    }
                    .groupRow()
                }
                .buttonStyle(.plain)
                .disabled(busy)
                .accessibilityIdentifier("feedback-kind")
                GroupLine()
                TextField(text: Binding(get: { message }, set: { write($0) }),
                          prompt: Text(issue ? LocalizedStringKey("feedback_bug_prompt") : LocalizedStringKey("feedback_idea_prompt")).foregroundColor(Color("Muted")),
                          axis: .vertical) { Text("feedback_title") }
                    .font(.inter(16)).foregroundStyle(Color("Ink"))
                    .lineLimit(6...10)
                    .focused($focused)
                    .disabled(busy)
                    .padding(16)
                    .accessibilityIdentifier("feedback-text")
            }
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 8) {
                    Text("feedback_privacy").foregroundStyle(Color("Muted"))
                    Spacer(minLength: 0)
                    if length >= Feedback.limit - 100 {
                        Text(verbatim: "\(length)/\(Feedback.limit)").monospacedDigit().foregroundStyle(length >= Feedback.limit ? Color("AccentColor") : Color("Muted"))
                    }
                }
                .typo(13, 18)
                if notice == .failed { Text("feedback_failed").typo(14.5, 20).foregroundStyle(Color("AccentColor")) }
                Button(action: send) {
                    HStack(spacing: 8) {
                        if busy { ProgressView().tint(Color("Paper")) }
                        Text(busy ? LocalizedStringKey("feedback_sending") : notice == .sent ? LocalizedStringKey("feedback_sent") : LocalizedStringKey("feedback_send"))
                    }
                    .frame(maxWidth: .infinity)
                }
                .buttonStyle(InkButton())
                .disabled(busy || empty)
                .accessibilityIdentifier("feedback-send")
                if kept && !busy {
                    Button(action: clear) { Text("feedback_clear").typo(14.5, 20, .semibold).foregroundStyle(Color("AccentColor")).frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle()) }
                        .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 18)
            .padding(.top, 8)
        }
        #if DEBUG
        .onAppear { if ProcessInfo.processInfo.arguments.contains("-draft") { message = "Kayıtlar ekranında kaynağa göre süzme olsa çok işime yarar." } }
        #endif
    }

    private func write(_ text: String) {
        guard text != message else { return }
        // Pasted text is cut at the limit.
        var text = text
        while text.utf16.count > Feedback.limit { text.removeLast(max(1, (text.utf16.count - Feedback.limit) / 12)) }
        message = text
        changed()
    }

    private func changed() { notice = .none; id = nil }

    private func clear() {
        FeedbackDraft.keep(nil)
        kept = false
        issue = false
        message = ""
        changed()
    }

    private func send() {
        guard !busy, !empty else { return }
        focused = false
        // The answer can be lost after the message arrived, so another try keeps the same number, also after leaving this page.
        let number = id ?? UUID()
        id = number
        FeedbackDraft.keep(FeedbackDraft(issue: issue, message: message, id: number))
        kept = true
        busy = true
        notice = .none
        Task {
            let sent = await Feedback.send(issue: issue, message, id: number)
            if sent { clear() }
            busy = false
            notice = sent ? .sent : .failed
            AccessibilityNotification.Announcement(NSLocalizedString(sent ? "feedback_sent" : "feedback_failed", comment: "")).post()
        }
    }
}
