import BackgroundTasks
import CryptoKit
import Foundation
import Network

/// Article texts kept on the phone (Android's TextCache): every opened story for three days, saved ones until removed.
enum TextCache {
    private struct Entry: Codable {
        var shown: Article
        var blocks: [Block]
    }

    private static let dir: URL = {
        var d = LocalFiles.root.appendingPathComponent("texts", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        // The texts can be downloaded again, so they stay out of the phone's backup.
        var v = URLResourceValues()
        v.isExcludedFromBackup = true
        try? d.setResourceValues(v)
        return d
    }()

    private static func file(_ link: String) -> URL {
        let name = SHA256.hash(data: Data(link.utf8)).map { String(format: "%02x", $0) }.joined()
        return dir.appendingPathComponent(name + ".json")
    }

    static func has(_ link: String) -> Bool { FileManager.default.fileExists(atPath: file(link).path) }

    static func get(_ link: String) -> (Article, ReadResult)? {
        guard let data = try? Data(contentsOf: file(link)), let e = try? JSONDecoder().decode(Entry.self, from: data),
              ReadResult.text(e.blocks).length > 0 else { return nil }
        return (e.shown, .text(e.blocks))
    }

    static func put(_ link: String, shown: Article, _ blocks: [Block]) {
        guard let data = try? JSONEncoder().encode(Entry(shown: shown, blocks: blocks)) else { return }
        try? data.write(to: file(link), options: .atomic)
    }

    static func cleanup(keep: [String], now: Date = Date()) {
        let names = Set(keep.map { file($0).lastPathComponent })
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: [.contentModificationDateKey])) ?? []
        for f in files where !names.contains(f.lastPathComponent) {
            let at = (try? f.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate ?? .distantPast
            if now.timeIntervalSince(at) > 3 * 86_400 { try? FileManager.default.removeItem(at: f) }
        }
    }
}

/// Saved stories and the last daily download, as small files only the app reads.
enum LocalFiles {
    struct Daily: Codable, Equatable {
        var at: Date
        var stories: [Article]
    }

    static let root: URL = {
        let d = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }()

    private static func read<T: Decodable>(_ name: String) -> T? {
        (try? Data(contentsOf: root.appendingPathComponent(name))).flatMap { try? JSONDecoder().decode(T.self, from: $0) }
    }

    private static func write<T: Encodable>(_ name: String, _ value: T) {
        if let data = try? JSONEncoder().encode(value) { try? data.write(to: root.appendingPathComponent(name), options: .atomic) }
    }

    static var saved: [Article] {
        get { read("saved.json") ?? [] }
        set { write("saved.json", newValue) }
    }

    static var daily: Daily? {
        get { read("daily.json") }
        set {
            if let newValue { write("daily.json", newValue) } else { try? FileManager.default.removeItem(at: root.appendingPathComponent("daily.json")) }
        }
    }
}

enum Offline {
    static let taskID = "com.aegeanworks.gozet.daily"
    /// The download is for the morning, so a new one is due from this hour.
    static let hour = 5

    /// Downloads the texts that aren't on the phone yet, three at a time. Returns the stories that can be read offline.
    @discardableResult
    static func fill(_ stories: [Story], home: Region) async -> [Article] {
        await withTaskGroup(of: Void.self) { group in
            var queue = stories.filter { !TextCache.has($0.lead.link) }.makeIterator()
            func add() {
                guard !Task.isCancelled, let st = queue.next() else { return }
                group.addTask {
                    let (shown, r) = await Reader.loadBest(st.lead, alternatives: Array(st.items.dropFirst()), home: home)
                    if case .text(let blocks) = r { TextCache.put(st.lead.link, shown: shown, blocks) }
                }
            }
            for _ in 0..<3 { add() }
            while await group.next() != nil { add() }
        }
        return stories.map(\.lead).filter { TextCache.has($0.link) }
    }

    static func lastDue(_ now: Date = Date()) -> Date {
        let cal = Calendar.current
        let today = cal.date(bySettingHour: hour, minute: 0, second: 0, of: now) ?? now
        return today <= now ? today : cal.date(byAdding: .day, value: -1, to: today) ?? today
    }

    private static let running = Flag()

    /// The day's ten top stories, once a day and only on Wi-Fi. Called in background passes and when the app opens.
    static func daily() async {
        let s = Store.load()
        guard s.hasAccepted, s.offlineDaily, (LocalFiles.daily?.at ?? .distantPast) < lastDue(), await running.take() else { return }
        await download(s)
        await running.release()
    }

    private static func download(_ s: AppSettings) async {
        guard await onWiFi() else { return }
        Feeds.use(s)
        guard let all = try? await Feeds.gundem(s.home) else { return }
        let ready = await fill(Array(StoryFilter(s).apply(all).prefix(10)), home: s.home)
        // Turned off meanwhile, or nothing arrived: the next pass tries again.
        guard !ready.isEmpty, !Task.isCancelled, Store.load().offlineDaily else { return }
        LocalFiles.daily = .init(at: Date(), stories: ready)
        TextCache.cleanup(keep: LocalFiles.saved.map(\.link) + ready.map(\.link))
        await MainActor.run { NotificationCenter.default.post(name: .gozetDaily, object: nil) }
    }

    static func onWiFi() async -> Bool {
        #if targetEnvironment(simulator)
        return !Feeds.offline
        #else
        await withCheckedContinuation { c in
            let monitor = NWPathMonitor()
            monitor.pathUpdateHandler = { path in
                // Only the first answer counts, and a continuation may resume only once.
                monitor.pathUpdateHandler = nil
                monitor.cancel()
                c.resume(returning: path.status == .satisfied && !path.isExpensive && !path.isConstrained)
            }
            monitor.start(queue: DispatchQueue(label: "gozet.network"))
        }
        #endif
    }

    // MARK: Background

    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: taskID, using: nil) { task in
            schedule()
            let work = Task { await daily(); task.setTaskCompleted(success: !Task.isCancelled) }
            task.expirationHandler = { work.cancel() }
        }
    }

    static func schedule() {
        guard Store.load().offlineDaily else {
            BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: taskID)
            return
        }
        let r = BGProcessingTaskRequest(identifier: taskID)
        r.requiresNetworkConnectivity = true
        let due = (LocalFiles.daily?.at ?? .distantPast) < lastDue()
        r.earliestBeginDate = due ? nil : Calendar.current.date(byAdding: .day, value: 1, to: lastDue())
        try? BGTaskScheduler.shared.submit(r)
    }
}

private actor Flag {
    private var on = false
    func take() -> Bool { if on { return false }; on = true; return true }
    func release() { on = false }
}

extension Notification.Name {
    static let gozetDaily = Notification.Name("gozet.daily")
}
