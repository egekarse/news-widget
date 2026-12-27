import CryptoKit
import Foundation
import Network

/// The files of a natural voice in their own public repository (gozet-sesler), with the SHA-256 the export printed (Android's
/// YazgiFiles.kt and EmaVoice.kt).
struct VoicePack {
    let voice: VoiceChoice
    let base: String
    /// Path, bytes and SHA-256.
    let files: [(name: String, bytes: Int64, sum: String)]

    var bytes: Int64 { files.map(\.bytes).reduce(0, +) }
    var megabytes: Int { Int((bytes + 500_000) / 1_000_000) }
    /// In Application Support, out of the phone's backup: they can always be downloaded again.
    var folder: URL { URL.applicationSupportDirectory.appending(path: "voices/" + voice.rawValue) }
    var ready: Bool { files.allSatisfy { FileManager.default.fileExists(atPath: folder.appending(path: $0.name).path) } }

    static func of(_ v: VoiceChoice) -> VoicePack? {
        switch v { case .yazgi: yazgi; case .ema: ema; case .phone: nil }
    }

    static func ready(_ v: VoiceChoice) -> Bool { of(v)?.ready ?? true }

    static let yazgi = VoicePack(voice: .yazgi, base: "https://raw.githubusercontent.com/egekarse/gozet-sesler/v1/duru/", files: [
        ("decoder-int8.onnx", 38_687_915, "baf30b7520b6be84d73c69a7f6728a4385c3f59d282c3d745bb7e95c02b6bebd"),
        ("head-int8.onnx", 27_788_848, "32617be037dc8d04397cb6a0b722bf353588d57fc294c362bc417bb518173809"),
        ("prefill-int8.onnx", 41_437_006, "50086e26775d380f79c1639e7c492b0639d64cc91c9d02052e0b760ec3d801d8"),
        ("step-int8.onnx", 42_154_171, "581dc58da4ba0947fc3ded084a2720d0722d5ce164031d05991c4e0af50c8370"),
        ("yazgi.json", 399, "78448b48276cfd0d50ba4a7059297f64a266159bde5160d0fd65789007b15c0a"),
        ("voices/female-04.bin", 8_192, "e3d78481e8be21277c4a6007bfb6292cdbef5294cd34d058d7f0b7d1023b40fd"),
    ])

    static let ema = VoicePack(voice: .ema, base: "https://raw.githubusercontent.com/egekarse/gozet-sesler/v1/ekin/", files: [
        ("text.onnx", 4_808_026, "2d132752fe13de5d3238b6979bc1711e1410720095104ca144d6bf05f470265c"),
        ("sound.onnx", 18_134_408, "628f95112fc30b4321eecacea50ea6fdff21540d82b29252579d249f91dccf17"),
        ("decoder.onnx", 12_031_945, "c5a5bce0aa7ece7670aa1a63c98a15e48457031ad03c0f42b9f6d19effe32b46"),
        ("ema.json", 361, "d0eaa3e8d5846f1f11ee2878cc50510c3f8d7c55ec058b4512c83700d808ad74"),
    ])
}

/// Downloads the natural voices, on Wi-Fi unless the reader says yes to mobile data. iOS carries on with them while the app
/// is closed, and a voice that was once asked for comes back by itself when its files are gone.
@MainActor
final class VoicePacks: NSObject, ObservableObject {
    static let shared = VoicePacks()
    nonisolated static let sessionID = "com.aegeanworks.gozet.voices"

    enum Status: Equatable { case ready, missing, waiting, failed, downloading(Int) }

    @Published private(set) var status: [VoiceChoice: Status] = [:]
    /// The phone is on a connection that isn't charged by the megabyte.
    @Published private(set) var unmetered = true
    /// iOS woke the app for the downloads and wants to hear when they are put away.
    var finished: (() -> Void)?

    private let path = NWPathMonitor()
    private var got: [String: Int64] = [:]
    private var mobile: Set<VoiceChoice> = []
    private var bad: Set<VoiceChoice> = []

    private lazy var session: URLSession = {
        let c = URLSessionConfiguration.background(withIdentifier: Self.sessionID)
        c.sessionSendsLaunchEvents = true
        c.isDiscretionary = false
        return URLSession(configuration: c, delegate: self, delegateQueue: nil)
    }()

    private override init() {
        super.init()
        for v in VoiceChoice.allCases { status[v] = VoicePack.ready(v) ? .ready : .missing }
        path.pathUpdateHandler = { p in
            Task { @MainActor in
                self.unmetered = p.status == .satisfied && !p.isExpensive
                self.refresh()
            }
        }
        path.start(queue: .main)
        guard UserDefaults.standard.stringArray(forKey: "voice.wanted")?.isEmpty == false else { return }
        // Downloads that went on without the app.
        session.getAllTasks { tasks in
            let open = tasks.compactMap(\.taskDescription)
            Task { @MainActor in for d in open where self.got[d] == nil { self.got[d] = 0; if d.hasSuffix("|m"), let v = Self.voice(d) { self.mobile.insert(v) } }; self.refresh() }
        }
    }

    private nonisolated static func voice(_ description: String) -> VoiceChoice? { description.split(separator: "|").first.flatMap { VoiceChoice(rawValue: String($0)) } }

    /// Which files are still on their way decides what the row says.
    private func refresh() {
        for v in VoiceChoice.allCases where v != .phone {
            let mine = got.filter { Self.voice($0.key) == v }
            let pack = VoicePack.of(v)!
            let now: Status
            if pack.ready { now = .ready }
            else if mine.isEmpty { now = bad.contains(v) ? .failed : .missing }
            else if !unmetered && !mobile.contains(v) { now = .waiting }
            else {
                var come: Int64 = 0
                for n in mine.values { come += Int64(n) }
                for f in pack.files where here(f.name, pack) { come += Int64(f.bytes) }
                now = .downloading(min(99, Int(come * 100 / Int64(pack.bytes))))
            }
            if status[v] != now { status[v] = now }
        }
    }

    private func here(_ name: String, _ pack: VoicePack) -> Bool { FileManager.default.fileExists(atPath: pack.folder.appending(path: name).path) }

    func download(_ v: VoiceChoice, mobileData: Bool) {
        guard let pack = VoicePack.of(v), !pack.ready else { return }
        if got.keys.contains(where: { Self.voice($0) == v }) {
            guard mobileData, !mobile.contains(v) else { return }
            // Yes to mobile data replaces a download that was waiting for Wi-Fi.
            stop(v) { self.start(pack, mobileData: true) }
        } else {
            start(pack, mobileData: mobileData)
        }
    }

    private func start(_ pack: VoicePack, mobileData: Bool) {
        var wanted = UserDefaults.standard.stringArray(forKey: "voice.wanted") ?? []
        if !wanted.contains(pack.voice.rawValue) { wanted.append(pack.voice.rawValue) }
        UserDefaults.standard.set(wanted, forKey: "voice.wanted")
        bad.remove(pack.voice)
        if mobileData { mobile.insert(pack.voice) } else { mobile.remove(pack.voice) }
        for f in pack.files where !here(f.name, pack) {
            var r = URLRequest(url: URL(string: pack.base + f.name)!)
            r.allowsExpensiveNetworkAccess = mobileData
            r.allowsConstrainedNetworkAccess = mobileData
            let t = session.downloadTask(with: r)
            let d = "\(pack.voice.rawValue)|\(f.name)" + (mobileData ? "|m" : "")
            t.taskDescription = d
            t.countOfBytesClientExpectsToReceive = f.bytes
            got[d] = 0
            t.resume()
        }
        refresh()
    }

    private func stop(_ v: VoiceChoice, then: @escaping @MainActor () -> Void = {}) {
        got = got.filter { Self.voice($0.key) != v }
        session.getAllTasks { tasks in
            for t in tasks where t.taskDescription.flatMap(Self.voice) == v { t.cancel() }
            Task { @MainActor in then(); self.refresh() }
        }
    }

    /// A voice the reader downloaded before is missing: it comes again on Wi-Fi. One that is only selected waits for them.
    func resume(_ v: VoiceChoice) {
        guard UserDefaults.standard.stringArray(forKey: "voice.wanted")?.contains(v.rawValue) == true, status[v] != .failed else { return }
        download(v, mobileData: false)
    }

    private func arrived(_ d: String, ok: Bool) {
        guard got.removeValue(forKey: d) != nil else { return }
        if !ok, let v = Self.voice(d) { bad.insert(v); stop(v) }
        refresh()
    }
}

extension VoicePacks: URLSessionDownloadDelegate {
    nonisolated func urlSession(_ s: URLSession, downloadTask t: URLSessionDownloadTask, didWriteData n: Int64, totalBytesWritten done: Int64, totalBytesExpectedToWrite: Int64) {
        guard let d = t.taskDescription else { return }
        Task { @MainActor in if self.got[d] != nil { self.got[d] = done; self.refresh() } }
    }

    nonisolated func urlSession(_ s: URLSession, downloadTask t: URLSessionDownloadTask, didFinishDownloadingTo file: URL) {
        guard let d = t.taskDescription, let pack = Self.voice(d).flatMap(VoicePack.of), let f = pack.files.first(where: { d.split(separator: "|").dropFirst().first == Substring($0.name) }) else { return }
        var ok = false
        if (t.response as? HTTPURLResponse)?.statusCode == 200, let sum = try? Self.sum(of: file), sum == f.sum {
            var to = pack.folder.appending(path: f.name)
            let m = FileManager.default
            try? m.createDirectory(at: to.deletingLastPathComponent(), withIntermediateDirectories: true)
            try? m.removeItem(at: to)
            ok = (try? m.moveItem(at: file, to: to)) != nil
            var v = URLResourceValues()
            v.isExcludedFromBackup = true
            try? to.setResourceValues(v)
        }
        Task { @MainActor [ok] in self.arrived(d, ok: ok) }
    }

    nonisolated func urlSession(_ s: URLSession, task t: URLSessionTask, didCompleteWithError e: Error?) {
        guard let d = t.taskDescription, let e, (e as? URLError)?.code != .cancelled else { return }
        Task { @MainActor in self.arrived(d, ok: false) }
    }

    nonisolated func urlSessionDidFinishEvents(forBackgroundURLSession s: URLSession) {
        Task { @MainActor in self.finished?(); self.finished = nil }
    }

    /// Read in parts: the largest file is bigger than what the app should hold at once.
    private nonisolated static func sum(of file: URL) throws -> String {
        let h = try FileHandle(forReadingFrom: file)
        defer { try? h.close() }
        var sha = SHA256()
        while let part = try h.read(upToCount: 1 << 20), !part.isEmpty { sha.update(data: part) }
        return sha.finalize().map { String(format: "%02x", $0) }.joined()
    }
}
