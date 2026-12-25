import FirebaseAILogic
import FirebaseCore
import FirebaseFirestore
import Foundation

/// What the summaries need from outside, so tests and pictures can use a stand-in.
protocol SummaryService: Sendable {
    func read(_ id: String) async -> SummaryLookup
    /// The text that stands for everyone: this one, or the one another phone wrote first. Nil when it couldn't be kept.
    func publish(_ id: String, _ text: String) async -> String?
    /// A headline's sentence, without the bullets.
    func readLine(_ id: String) async -> String?
    func publishLine(_ id: String, _ text: String) async
    func stream(_ prompt: String) throws -> AsyncThrowingStream<SummaryText.Part, Error>
    func ask(_ prompt: String) async throws -> String?
}

/// Android's AiSummary.kt. The free allowance is shared by everyone who uses Gözet, so each story is summarised once: the
/// result goes to a shared store under a key made from the story's address, and every other phone reads it from there.
/// Only the public text of the story goes to Gemini, never anything about the reader.
actor AiSummary {
    static let shared = AiSummary { makeService() }

    private let make: @Sendable () -> (any SummaryService)?
    private var service: (any SummaryService)?
    private var summaries: SharedSummaries?
    /// After the allowance runs out, wait an hour instead of failing every request.
    private var pausedUntil = Date.distantPast

    init(_ make: @escaping @Sendable () -> (any SummaryService)?) { self.make = make }

    private static func makeService() -> (any SummaryService)? {
        #if DEBUG
        if StoreDemo.on { return DemoSummaries() }
        #endif
        return Services.start().map(Gemini.init)
    }

    private func ready() -> (any SummaryService, SharedSummaries)? {
        if let service, let summaries { return (service, summaries) }
        guard let s = make() else { return nil }
        let shared = SharedSummaries(
            read: { id in await within(6) { await s.read(id) } ?? .unavailable },
            publish: { id, text in await within(6) { await s.publish(id, text) } ?? nil })
        service = s
        summaries = shared
        return (s, shared)
    }

    /// `original` is the Google News address the story came with, when its own address was found later.
    func article(_ link: String, title: String, text: String, original: String? = nil, language: SummaryLanguage,
                 preview: @escaping @Sendable (String) async -> Void) async -> String? {
        guard let (service, summaries) = ready() else { return nil }
        return await summaries.resolve(SummaryText.key(link, in: language), other: original.map { SummaryText.key($0, in: language) }) {
            guard text.count >= 400, await !self.paused else { return nil }
            let name = language == .original ? SummaryText.language(of: text) : language.prompt
            let prompt = SummaryText.article(title, text, in: name)
            let raw = await within(30) { () -> String? in
                do { return try await SummaryText.assemble(service.stream(prompt), preview: preview) } catch { await self.failed(error); return nil }
            }
            return (raw ?? nil).flatMap(SummaryText.formatted)
        }
    }

    private var paused: Bool { Date() < pausedUntil }

    private func failed(_ error: Error) {
        if SummaryText.isQuota(error) { pausedUntil = Date().addingTimeInterval(3600) }
    }

    // MARK: A sentence for a headline that says nothing (Editorial.kt)

    private static let none = "-"
    private var headlines: [String: String] = [:]
    private var choosing: Task<Void, Never>?

    /// One choice per story for everyone, and at most three new ones a day from this phone.
    func headline(_ a: Article) async -> String? {
        guard Gundem.vague(a.title), let (service, _) = ready() else { return nil }
        let id = a.link + "|" + a.title
        // One story at a time.
        let before = choosing
        let task = Task { () -> String? in
            await before?.value
            if let kept = headlines[id] { return kept }
            let key = SummaryText.key("h", a.link)
            if let line = await within(6, { await service.readLine(key) }) ?? nil { return keep(id, line) }
            guard Budget.left, !paused, !Task.isCancelled else { return nil }
            guard let link = GoogleLinks.isGoogle(a.link) ? await GoogleLinks.decode(a.link) : a.link, Editorial.allowed(link) else { return nil }
            var own = a
            own.link = link
            guard case .text(let blocks) = await Reader.original(own) else { return nil }
            let body = String(blocks.compactMap { if case .para(let t) = $0 { t } else { nil } }.joined(separator: "\n").prefix(6000))
            let options = Editorial.candidates(a, body)
            guard !options.isEmpty else { return nil }
            Budget.spend()
            let prompt = Editorial.prompt(body, options)
            let answer = await within(20) { () -> String? in
                do { return try await service.ask(prompt) } catch { await self.failed(error); return nil }
            }
            guard let line = Editorial.choice(answer ?? nil, options) else { return nil }
            _ = await within(6) { await service.publishLine(key, line.isEmpty ? Self.none : line) }
            return keep(id, line.isEmpty ? Self.none : line)
        }
        choosing = Task { _ = await task.value }
        let line = await task.value
        return line == Self.none ? nil : line
    }

    private func keep(_ id: String, _ line: String) -> String {
        if headlines.count >= 100 { headlines = [:] }
        headlines[id] = line
        return line
    }

    private enum Budget {
        private static let key = "headline.budget"
        private static var today: Int { Int(Date().timeIntervalSince1970 / 86_400) }
        private static var used: Int {
            let kept = UserDefaults.standard.array(forKey: key) as? [Int] ?? []
            return kept.count == 2 && kept[0] == today ? kept[1] : 0
        }
        static var left: Bool { used < 3 }
        static func spend() { UserDefaults.standard.set([today, used + 1], forKey: key) }
    }
}

/// Gemini through the separate, unbilled project, and the shared store in the accounts' project. App Check lets only the
/// real app in, so no account is needed.
private struct Gemini: SummaryService, @unchecked Sendable {
    private let model: GenerativeModel
    private let store: Firestore

    init(_ apps: (accounts: FirebaseApp, gemini: FirebaseApp)) {
        model = FirebaseAI.firebaseAI(app: apps.gemini, backend: .googleAI()).generativeModel(modelName: "gemini-3.5-flash-lite")
        store = Firestore.firestore(app: apps.accounts)
    }

    private func ref(_ id: String) -> DocumentReference { store.collection("summaries").document(id) }

    /// The phone's copy first, then the server's. Throws when neither can say.
    private func entry(_ id: String) async throws -> DocumentSnapshot {
        if let kept = try? await ref(id).getDocument(source: .cache), kept.exists { return kept }
        return try await ref(id).getDocument(source: .server)
    }

    func read(_ id: String) async -> SummaryLookup {
        guard let e = try? await entry(id) else { return .unavailable }
        guard e.exists else { return .missing }
        return (e.get("t") as? String).flatMap(SummaryText.formatted).map(SummaryLookup.hit) ?? .unavailable
    }

    func publish(_ id: String, _ text: String) async -> String? {
        let ref = ref(id)
        let kept = try? await store.runTransaction { t, failure -> Any? in
            do {
                let before = try t.getDocument(ref)
                if before.exists { return (before.get("t") as? String).flatMap(SummaryText.formatted) ?? text }
                t.setData(["t": text, "at": FieldValue.serverTimestamp()], forDocument: ref)
                return text
            } catch {
                failure?.pointee = error as NSError
                return nil
            }
        }
        return kept as? String
    }

    func readLine(_ id: String) async -> String? {
        guard let e = try? await entry(id), e.exists else { return nil }
        return e.get("t") as? String
    }

    func publishLine(_ id: String, _ text: String) async {
        try? await ref(id).setData(["t": text, "at": FieldValue.serverTimestamp()])
    }

    func stream(_ prompt: String) throws -> AsyncThrowingStream<SummaryText.Part, Error> {
        let answers = try model.generateContentStream(prompt)
        return AsyncThrowingStream { c in
            let task = Task {
                do {
                    for try await a in answers {
                        let end = a.candidates.first?.finishReason
                        c.yield(.init(text: a.text ?? "", end: end.map { $0 == .stop ? .stop : .other }))
                    }
                    c.finish()
                } catch { c.finish(throwing: error) }
            }
            c.onTermination = { _ in task.cancel() }
        }
    }

    func ask(_ prompt: String) async throws -> String? { try await model.generateContent(prompt).text }
}

/// The work's answer, or nil when it takes longer. The work is cancelled then, and when the caller is.
func within<T: Sendable>(_ seconds: Double, _ work: @escaping @Sendable () async -> T) async -> T? {
    let first = First<T>()
    let task = Task { await work() }
    return await withTaskCancellationHandler {
        await withCheckedContinuation { c in
            first.wait(c)
            Task { first.give(await task.value) }
            Task { try? await Task.sleep(for: .seconds(seconds)); task.cancel(); first.give(nil) }
        }
    } onCancel: {
        task.cancel()
        first.give(nil)
    }
}

/// Keeps the first answer; the others are dropped.
private final class First<T: Sendable>: @unchecked Sendable {
    private let lock = NSLock()
    private var waiting: CheckedContinuation<T?, Never>?
    private var answer: T??

    func wait(_ c: CheckedContinuation<T?, Never>) {
        lock.lock()
        let early = answer
        if early == nil { waiting = c }
        lock.unlock()
        if let early { c.resume(returning: early) }
    }

    func give(_ value: T?) {
        lock.lock()
        let c = answer == nil ? waiting : nil
        if answer == nil { answer = .some(value) }
        waiting = nil
        lock.unlock()
        c?.resume(returning: value)
    }
}

#if DEBUG
/// The stand-in of the tests and pictures: an invented summary that comes in pieces, like Gemini's. -noquota: none is left.
struct DemoSummaries: SummaryService {
    struct Full: Error, CustomStringConvertible { var description: String { "429 RESOURCE_EXHAUSTED" } }
    private var full: Bool { ProcessInfo.processInfo.arguments.contains("-noquota") }

    func read(_ id: String) async -> SummaryLookup { .missing }
    func publish(_ id: String, _ text: String) async -> String? { text }
    func readLine(_ id: String) async -> String? { nil }
    func publishLine(_ id: String, _ text: String) async {}
    func ask(_ prompt: String) async throws -> String? { "1" }

    func stream(_ prompt: String) throws -> AsyncThrowingStream<SummaryText.Part, Error> {
        if full { throw Full() }
        let words = StoreDemo.summary.split(separator: " ", omittingEmptySubsequences: false)
        return AsyncThrowingStream { c in
            Task {
                for (i, w) in words.enumerated() {
                    try? await Task.sleep(for: .milliseconds(20))
                    c.yield(.init(text: (i == 0 ? "" : " ") + w))
                }
                c.yield(.init(text: "", end: .stop))
                c.finish()
            }
        }
    }
}
#endif
