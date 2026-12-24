import CryptoKit
import Foundation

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

/// Saved stories, notices, read stories and what Bana Özel learned, as small files only the app reads.
enum LocalFiles {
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

    static var notices: [Notice] {
        get { read("notices.json") ?? [] }
        set { write("notices.json", newValue) }
    }

    /// Stories opened lately, the newest last.
    static var opened: [String] {
        get { read("read.json") ?? [] }
        set { write("read.json", Array(newValue.suffix(600))) }
    }

    static var interests: Interests {
        get {
            var i: Interests = read("interests.json") ?? Interests()
            i.decay()
            return i
        }
        set { write("interests.json", newValue) }
    }

    /// The daily download of earlier versions.
    static func removeDaily() { try? FileManager.default.removeItem(at: root.appendingPathComponent("daily.json")) }
}

enum Offline {
    /// Downloads the texts of saved stories that aren't on the phone yet, three at a time.
    static func fill(_ stories: [Story], home: Region) async {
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
    }
}
