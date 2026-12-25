import AVFoundation
import MediaPlayer
import NaturalLanguage
import UIKit

/// Reads stories aloud (Android's Briefing.kt). It goes on when the reader leaves the story or locks the phone, with controls
/// in the app's bar, on the lock screen, on headphones and in the car. A natural voice reads Turkish once it is on the
/// phone; anything else goes to the phone's own voice.
@MainActor
final class Player: NSObject, ObservableObject {
    static let shared = Player()
    static let speeds = [75, 100, 125, 150, 175, 200]

    struct State: Equatable {
        var title: String
        /// The outlet.
        var label: String
        var link: String
        var playing = true
        /// Waiting for the voice to make the next sentence.
        var loading = false
        var pos = 0.0
        var length = 0.0
        /// The natural voices know where they are; the phone's voice only knows the word it says.
        var seekable = false
        var sleepAt: Date?
        var sleepEnd = false
    }

    @Published private(set) var state: State?
    @Published private(set) var speed = 100
    /// Playback could not start; the app says so once.
    var failed: () -> Void = {}
    /// The speed is a setting of its own.
    var speedChanged: (Int) -> Void = { _ in }

    private var paragraphs: [String] = []
    private var sleep: Task<Void, Never>?
    private var ready = false

    func isReading(_ link: String) -> Bool { state?.link == link }

    // MARK: Commands

    func read(_ a: Article, title: String, link: String, _ text: [String], _ s: AppSettings) {
        stop()
        speed = s.speechRate
        var head = Breaking.cleanTitle(title)
        while head.hasSuffix(".") { head.removeLast() }
        paragraphs = ([head + "."] + text).filter { !$0.allSatisfy(\.isWhitespace) }
        state = State(title: title, label: a.source.isEmpty ? NSLocalizedString("reader_listen", comment: "") : a.source, link: link, loading: true)
        setUp()
        // World stories can be in another language.
        let language = NLLanguageRecognizer.dominantLanguage(for: paragraphs.prefix(4).joined(separator: " "))?.rawValue ?? "tr"
        VoicePacks.shared.resume(s.voice)
        // Without Duru, Ekin reads if it is here.
        let voice = [s.voice, s.voice == .yazgi ? .ema : .phone].first { $0 != .phone && VoicePack.ready($0) }
        guard claim() else { return fail() }
        if language == "tr", let voice { startNatural(voice) } else { startPhone(language, from: 0) }
        publish()
    }

    func toggle() { state?.playing == true ? pause() : play() }

    func pause() {
        guard state?.playing == true else { return }
        state?.playing = false
        if natural != nil { node.pause() } else { synth.pauseSpeaking(at: .immediate) }
        publish()
    }

    func play() {
        guard state?.playing == false, claim() else { return }
        state?.playing = true
        if natural != nil {
            if engine.isRunning || (try? engine.start()) != nil { if state?.loading == false { node.play() } } else { return fail() }
        } else if synth.isPaused {
            synth.continueSpeaking()
        } else {
            startPhone(language, from: spoken)
        }
        publish()
    }

    /// Back to the start of the story.
    func restart() {
        if natural != nil { jump(to: 0) } else if state != nil { startPhone(language, from: 0) }
    }

    func seek(by seconds: Double) {
        guard let state else { return }
        if natural != nil { return jump(to: state.pos + seconds) }
        // The phone's voice has no clock: it moves by the letters it says in that time.
        let to = spoken + Int(seconds * 14 * Double(speed) / 100)
        if to >= length { stop() } else { startPhone(language, from: max(0, to)) }
    }

    func seek(to seconds: Double) { if natural != nil { jump(to: seconds) } }

    func setSpeed(_ v: Int) {
        guard (50...300).contains(v), v != speed else { return }
        speed = v
        speedChanged(v)
        pitch.rate = Float(v) / 100
        if state != nil, natural == nil { startPhone(language, from: spoken) }
        publish()
    }

    /// Pauses after so many minutes; -1 stops at the end of the story, 0 turns it off.
    func setSleep(_ minutes: Int) {
        sleep?.cancel()
        sleep = nil
        state?.sleepEnd = minutes == -1
        state?.sleepAt = minutes > 0 ? Date().addingTimeInterval(Double(minutes) * 60) : nil
        guard minutes > 0 else { return }
        sleep = Task {
            try? await Task.sleep(for: .seconds(minutes * 60))
            guard !Task.isCancelled else { return }
            state?.sleepAt = nil
            pause()
        }
    }

    func stop() {
        guard state != nil else { return }
        maker?.cancel()
        clock?.cancel()
        sleep?.cancel()
        natural = nil
        if node.engine != nil { node.stop() }
        engine.stop()
        utterances = []
        synth.stopSpeaking(at: .immediate)
        state = nil
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        Task { if self.state == nil { await NaturalVoices.shared.unload() } }
    }

    private func fail() {
        stop()
        failed()
    }

    private func claim() -> Bool {
        let s = AVAudioSession.sharedInstance()
        do {
            try s.setCategory(.playback, mode: .spokenAudio)
            try s.setActive(true)
            return true
        } catch { return false }
    }

    // MARK: The phone's own voice

    private let synth = AVSpeechSynthesizer()
    /// Each utterance and where its text begins in the whole story.
    private var utterances: [(u: AVSpeechUtterance, start: Int)] = []
    private var language = "tr"
    private var spoken = 0
    private var length: Int { paragraphs.reduce(0) { $0 + ($1 as NSString).length + 1 } }

    /// AVSpeechUtterance's own scale, measured with iOS's Turkish voice (VoiceTests prints it): 0.5 is normal, it climbs steeply
    /// above that and falls slowly below.
    static func rate(_ speed: Int) -> Float {
        let v = Float(speed) / 100
        return v <= 1 ? max(0.05, 0.5 - (1 - v) * 1.39) : 0.5 + (v - 1) * 0.165
    }

    private func startPhone(_ language: String, from: Int) {
        utterances = []
        synth.stopSpeaking(at: .immediate)
        (self.language, spoken) = (language, from)
        let voice = AVSpeechSynthesisVoice(language: language == "tr" ? "tr-TR" : language) ?? AVSpeechSynthesisVoice(language: "tr-TR")
        var at = 0
        for p in paragraphs {
            let n = (p as NSString).length
            defer { at += n + 1 }
            guard at + n > from else { continue }
            let skip = max(0, from - at)
            let rest = (p as NSString).substring(from: skip)
            let u = AVSpeechUtterance(string: rest)
            u.voice = voice
            u.rate = Self.rate(speed)
            u.postUtteranceDelay = 0.25
            utterances.append((u, at + skip))
            synth.speak(u)
        }
        state?.playing = true
        state?.loading = false
        if utterances.isEmpty { ended() }
        publish()
    }

    // MARK: A natural voice

    /// The audio made so far.
    private final class Track {
        let voice: VoiceChoice
        let rate: Double
        var samples: [Float] = []
        var done = false
        var lettersDone = 0
        var letters = 1
        init(_ v: VoiceChoice) { (voice, rate) = (v, NaturalVoices.rate(v)) }
        /// The whole length, guessed from the letters still to come.
        var length: Double { Double(done || lettersDone == 0 ? samples.count : samples.count * letters / lettersDone) / rate }
    }

    private let engine = AVAudioEngine()
    private let node = AVAudioPlayerNode()
    private let pitch = AVAudioUnitTimePitch()
    private var natural: Track?
    private var maker: Task<Void, Never>?
    private var clock: Task<Void, Never>?
    /// The node counts from its last stop: there it stood in the story, and up to here it has been given audio.
    private var base = 0
    private var given = 0

    private func startNatural(_ voice: VoiceChoice) {
        let t = Track(voice)
        natural = t
        (base, given) = (0, 0)
        if node.engine == nil { engine.attach(node); engine.attach(pitch) }
        let format = AVAudioFormat(standardFormatWithSampleRate: t.rate, channels: 1)!
        engine.disconnectNodeOutput(node)
        engine.connect(node, to: pitch, format: format)
        engine.connect(pitch, to: engine.mainMixerNode, format: format)
        pitch.rate = Float(speed) / 100
        guard (try? engine.start()) != nil else { return fail() }
        state?.seekable = true
        let pieces = TurkishText.pieces(paragraphs.joined(separator: " "))
        t.letters = max(1, pieces.reduce(0) { $0 + $1.count })
        maker = Task(priority: .userInitiated) {
            for p in pieces {
                let begun = Date()
                let audio: [Float]
                do { audio = try await NaturalVoices.shared.speak(p, voice) } catch {
                    guard !Task.isCancelled, natural === t else { return }
                    // The natural voice failed: the phone's voice reads the rest.
                    if t.samples.isEmpty { return toPhone() }
                    break
                }
                guard !Task.isCancelled, natural === t else { return }
                Self.learn(voice, Date().timeIntervalSince(begun) * t.rate / Double(max(1, audio.count)))
                t.samples += audio + [Float](repeating: 0, count: Int(t.rate * TurkishText.pause(after: p)))
                t.lettersDone += p.count
                feed()
            }
            guard natural === t else { return }
            t.done = true
            feed()
        }
        clock = Task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .milliseconds(250))
                guard !Task.isCancelled, natural === t else { return }
                tick()
            }
        }
    }

    private func toPhone() {
        natural = nil
        clock?.cancel()
        engine.stop()
        state?.seekable = false
        startPhone("tr", from: 0)
    }

    /// Hands new audio to the node. After a wait the node starts again from where it stood.
    private func feed() {
        guard let t = natural, state != nil else { return }
        if state?.loading == true {
            // A voice slower than speech on this phone gets a head start, so the story plays without stops.
            guard t.done || Double(t.samples.count - given) / t.rate >= headStart(t) else { return }
            node.stop()
            base = given
        }
        if t.samples.count > given {
            let n = t.samples.count - given
            let format = AVAudioFormat(standardFormatWithSampleRate: t.rate, channels: 1)!
            guard let b = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(n)) else { return fail() }
            b.frameLength = AVAudioFrameCount(n)
            t.samples.withUnsafeBufferPointer { b.floatChannelData![0].update(from: $0.baseAddress! + given, count: n) }
            node.scheduleBuffer(b, completionHandler: nil)
            given = t.samples.count
        }
        if state?.loading == true {
            state?.loading = false
            if state?.playing == true { node.play() }
            publish()
        }
    }

    private func jump(to seconds: Double) {
        guard let t = natural else { return }
        node.stop()
        let to = min(t.samples.count, max(0, Int(seconds * t.rate)))
        (base, given) = (to, to)
        state?.pos = Double(to) / t.rate
        state?.loading = true
        // What is made is enough to go on.
        if t.samples.count > to { state?.loading = false }
        feed()
        if state?.loading == false, state?.playing == true { node.play() }
        publish()
    }

    private func position(_ t: Track) -> Int {
        guard state?.loading == false, let now = node.lastRenderTime, let at = node.playerTime(forNodeTime: now) else { return Int((state?.pos ?? 0) * t.rate) }
        return min(given, max(base, base + Int(at.sampleTime)))
    }

    private func tick() {
        guard let t = natural, state != nil else { return }
        let at = position(t)
        state?.length = t.length
        guard state?.playing == true, state?.loading == false else { return }
        state?.pos = Double(at) / t.rate
        guard at >= given else { return }
        if t.done { return ended() }
        state?.loading = true
        publish()
    }

    private func ended() {
        if state?.sleepEnd == true { setSleep(0) }
        stop()
    }

    // MARK: How fast a voice is on this phone, in seconds of work for a second of audio

    private static func learn(_ v: VoiceChoice, _ now: Double) {
        let key = "voice.pace." + v.rawValue
        let old = UserDefaults.standard.object(forKey: key) as? Double ?? now
        UserDefaults.standard.set(old * 0.7 + now * 0.3, forKey: key)
    }

    private func headStart(_ t: Track) -> Double {
        let pace = (UserDefaults.standard.object(forKey: "voice.pace." + t.voice.rawValue) as? Double ?? 0.8) * Double(speed) / 100
        guard pace > 0.95 else { return 0 }
        return min(25, max(0, Double(t.letters) / 14 * (1 - 1 / pace) + 1))
    }

    // MARK: Lock screen, headphones, calls

    private func setUp() {
        if ready { return }
        ready = true
        synth.delegate = self
        let c = MPRemoteCommandCenter.shared()
        func on(_ command: MPRemoteCommand, _ run: @escaping (Player, MPRemoteCommandEvent) -> Void) {
            command.addTarget { [weak self] e in
                guard let self, self.state != nil else { return .noActionableNowPlayingItem }
                run(self, e)
                return .success
            }
        }
        on(c.playCommand) { p, _ in p.play() }
        on(c.pauseCommand) { p, _ in p.pause() }
        on(c.togglePlayPauseCommand) { p, _ in p.toggle() }
        on(c.stopCommand) { p, _ in p.stop() }
        c.skipForwardCommand.preferredIntervals = [15]
        c.skipBackwardCommand.preferredIntervals = [15]
        on(c.skipForwardCommand) { p, _ in p.seek(by: 15) }
        on(c.skipBackwardCommand) { p, _ in p.seek(by: -15) }
        on(c.changePlaybackPositionCommand) { p, e in if let e = e as? MPChangePlaybackPositionCommandEvent { p.seek(to: e.positionTime) } }
        let n = NotificationCenter.default
        n.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { note in
            // A call took the sound. The reader carries on when they like.
            guard (note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt) == AVAudioSession.InterruptionType.began.rawValue else { return }
            MainActor.assumeIsolated { Player.shared.pause() }
        }
        n.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { note in
            // Headphones came off: no reading out loud.
            guard (note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt) == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue else { return }
            MainActor.assumeIsolated { Player.shared.pause() }
        }
        n.addObserver(forName: .AVAudioEngineConfigurationChange, object: engine, queue: .main) { _ in
            // Another output: iOS stopped the engine.
            MainActor.assumeIsolated {
                let p = Player.shared
                guard let state = p.state, p.natural != nil, !p.engine.isRunning else { return }
                guard (try? p.engine.start()) != nil else { return p.pause() }
                p.jump(to: state.pos)
            }
        }
    }

    private func publish() {
        guard let state else { return }
        MPRemoteCommandCenter.shared().changePlaybackPositionCommand.isEnabled = state.seekable
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: state.title, MPMediaItemPropertyArtist: state.label, MPMediaItemPropertyAlbumTitle: "Gözet",
            MPNowPlayingInfoPropertyPlaybackRate: state.playing && !state.loading ? Double(speed) / 100 : 0,
        ]
        if state.seekable {
            info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = state.pos
            if state.length > 0 { info[MPMediaItemPropertyPlaybackDuration] = state.length }
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}

extension Player: AVSpeechSynthesizerDelegate {
    nonisolated func speechSynthesizer(_ s: AVSpeechSynthesizer, willSpeakRangeOfSpeechString r: NSRange, utterance u: AVSpeechUtterance) {
        let id = ObjectIdentifier(u)
        Task { @MainActor in if let now = self.utterances.first(where: { ObjectIdentifier($0.u) == id }) { self.spoken = now.start + r.location } }
    }

    nonisolated func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) {
        let id = ObjectIdentifier(u)
        Task { @MainActor in if let last = self.utterances.last, ObjectIdentifier(last.u) == id { self.ended() } }
    }
}

