import AVFoundation
import SwiftUI

func speedLabel(_ percent: Int) -> String { (Double(percent) / 100).formatted(.number.precision(.fractionLength(0...2))) + "×" }

private func clock(_ seconds: Double) -> String {
    let s = max(0, Int(seconds))
    return String(format: "%d:%02d", s / 60, s % 60)
}

/// The small player at the bottom of every screen while something is read aloud; a tap opens the full one.
struct NowPlayingBar: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var player = Player.shared

    var body: some View {
        if let s = player.state {
            VStack(spacing: 0) {
                HStack(spacing: 0) {
                    Menu {
                        ForEach(Player.speeds, id: \.self) { v in
                            Button { player.setSpeed(v) } label: { if v == player.speed { Label(speedLabel(v), systemImage: "checkmark") } else { Text(verbatim: speedLabel(v)) } }
                        }
                    } label: {
                        Text(verbatim: speedLabel(player.speed)).typo(14.5, 20, .semibold).foregroundStyle(Color("AccentColor"))
                            .frame(minWidth: 50, minHeight: 48).contentShape(Rectangle())
                    }
                    .accessibilityLabel(Text("listen_speed"))
                    .accessibilityValue(Text(verbatim: speedLabel(player.speed)))
                    Button { model.sheet = .player } label: {
                        VStack(alignment: .leading, spacing: 0) {
                            Text(verbatim: s.label).typo(12, 16, .semibold).foregroundStyle(Color("AccentColor")).lineLimit(1)
                            Text(verbatim: s.title).typo(14.5, 20, .medium).foregroundStyle(Color("Ink")).lineLimit(1)
                        }
                        .frame(maxWidth: .infinity, minHeight: 48, alignment: .leading)
                        .padding(.horizontal, 6)
                        .contentShape(Rectangle())
                    }
                    .accessibilityElement(children: .combine)
                    .accessibilityIdentifier("player-open")
                    PlayButton(size: 40, icon: 22, plain: true)
                    if s.seekable {
                        Button { player.seek(by: 15) } label: { SkipIcon(forward: true).frame(width: 44, height: 48).contentShape(Rectangle()) }
                            .accessibilityLabel(Text("ahead15"))
                    }
                    Button { player.stop() } label: { Ico("close", 22).foregroundStyle(Color("Muted")).frame(width: 42, height: 48).contentShape(Rectangle()) }
                        .accessibilityLabel(Text("player_close"))
                        .accessibilityIdentifier("player-close")
                }
                .buttonStyle(.plain)
                .padding(.leading, 6)
                .padding(.trailing, 4)
                .padding(.vertical, 4)
                if s.seekable {
                    GeometryReader { g in
                        Capsule().fill(Color("Track"))
                        Capsule().fill(Color("AccentColor")).frame(width: s.length > 0 ? g.size.width * min(1, s.pos / s.length) : 0)
                    }
                    .frame(height: 3)
                    .padding(.horizontal, 14)
                    .padding(.bottom, 8)
                    .accessibilityHidden(true)
                }
            }
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 18))
            .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(Color("Line"), lineWidth: 1))
            .shadow(color: .black.opacity(0.12), radius: 6, y: 2)
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .accessibilityElement(children: .contain)
        }
    }
}

private struct PlayButton: View {
    @ObservedObject private var player = Player.shared
    let size: CGFloat
    let icon: CGFloat
    /// On the bar it is quieter than on the full player.
    var plain = false

    var body: some View {
        let playing = player.state?.playing == true
        Button { player.toggle() } label: {
            Group {
                if player.state?.loading == true, playing { ProgressView().tint(plain ? Color("OnSelected") : Color("Paper")) } else { Ico(playing ? "pause" : "play", icon) }
            }
            .foregroundStyle(plain ? Color("OnSelected") : Color("Paper"))
            .frame(width: size, height: size)
            .background(plain ? Color("Selected") : Color("AccentColor"), in: Circle())
            .touch(4, 4)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(LocalizedStringKey(playing ? "pause" : "resume")))
        .accessibilityIdentifier("player-toggle")
    }
}

private struct SkipIcon: View {
    let forward: Bool
    var big = false

    var body: some View {
        ZStack {
            Ico(forward ? "forward" : "replay", big ? 34 : 26)
            Text(verbatim: "15").font(.custom("Inter-Bold", fixedSize: big ? 10 : 8)).padding(.top, big ? 4 : 3)
        }
        .foregroundStyle(Color("Ink"))
        .accessibilityHidden(true)
    }
}

/// The full player: where it is in the story, 15-second jumps, speed and a sleep timer.
struct PlayerPanel: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var player = Player.shared
    @ObservedObject private var packs = VoicePacks.shared
    @State private var drag: Double?

    var body: some View {
        Group {
            if let s = player.state { content(s) } else { Color.clear.frame(height: 1).onAppear { model.sheet = nil } }
        }
        .padding(.horizontal, 20)
    }

    private func content(_ s: Player.State) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(verbatim: s.label).typo(14.5, 20, .semibold).foregroundStyle(Color("AccentColor"))
            Text(verbatim: s.title).typo(20, 26, .bold).foregroundStyle(Color("Ink")).lineLimit(3).padding(.top, 6)
                .accessibilityAddTraits(.isHeader)
            if s.seekable { place(s).padding(.top, 10) } else { NoteLine(text: phoneNote).padding(.top, 16) }
            HStack(spacing: 0) {
                control("previous") { player.restart() } icon: { Ico("skip_previous", 30) }
                control("back15") { player.seek(by: -15) } icon: { SkipIcon(forward: false, big: true) }
                PlayButton(size: 72, icon: 36).frame(maxWidth: .infinity)
                control("ahead15") { player.seek(by: 15) } icon: { SkipIcon(forward: true, big: true) }
                // One story is read at a time, so nothing comes after it.
                control("next") {} icon: { Ico("skip_next", 30) }.disabled(true).opacity(0.38)
            }
            .buttonStyle(.plain)
            .foregroundStyle(Color("Ink"))
            .padding(.top, 12)
            GroupTitle("player_speed").padding(.top, 20)
            ChoiceChips(options: Player.speeds, chosen: Binding(get: { player.speed }, set: { player.setSpeed($0) }), name: speedLabel).padding(.top, 8)
            TimelineView(.periodic(from: .now, by: 1)) { t in
                HStack(spacing: 6) {
                    Ico("timer", 18)
                    sleepText(s, t.date).typo(13.5, 20, .semibold)
                }
                .foregroundStyle(Color("Muted"))
            }
            .padding(.top, 18)
            ChoiceChips(options: [0, 15, 30, 60, -1], chosen: Binding(get: { s.sleepEnd ? -1 : s.sleepAt == nil ? 0 : 1 }, set: { player.setSleep($0) })) { m in
                m == 0 ? NSLocalizedString("off", comment: "") : m == -1 ? NSLocalizedString("player_sleep_end", comment: "")
                    : String(format: NSLocalizedString("minutes_short", comment: ""), m)
            }
            .padding(.top, 8)
            Button { player.stop(); model.sheet = nil } label: {
                Text("player_stop").typo(15.5, 22, .semibold).foregroundStyle(Color("AccentColor")).frame(minHeight: 46).padding(.horizontal, 10).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .frame(maxWidth: .infinity, alignment: .trailing)
            .padding(.top, 8)
        }
    }

    private func sleepText(_ s: Player.State, _ now: Date) -> Text {
        if let at = s.sleepAt { return Text(verbatim: String(format: NSLocalizedString("player_sleep_in", comment: ""), clock(at.timeIntervalSince(now)))) }
        return Text(LocalizedStringKey(s.sleepEnd ? "player_sleep_end_on" : "player_sleep"))
    }

    private func control(_ name: LocalizedStringKey, _ act: @escaping () -> Void, @ViewBuilder icon: () -> some View) -> some View {
        Button(action: act) { icon().frame(maxWidth: .infinity, minHeight: 56).contentShape(Rectangle()) }.accessibilityLabel(Text(name))
    }

    private func place(_ s: Player.State) -> some View {
        let length = max(1, s.length)
        let at = drag ?? min(1, s.pos / length)
        return VStack(spacing: 0) {
            GeometryReader { g in
                let room = max(1, g.size.width - 20)
                ZStack(alignment: .leading) {
                    Capsule().fill(Color("Track")).frame(height: 4)
                    Capsule().fill(Color("AccentColor")).frame(width: at * room + 10, height: 4)
                    Circle().fill(Color("AccentColor")).frame(width: 20, height: 20).offset(x: at * room)
                }
                .frame(maxHeight: .infinity)
                .contentShape(Rectangle())
                .gesture(DragGesture(minimumDistance: 0)
                    .onChanged { drag = min(1, max(0, ($0.location.x - 10) / room)) }
                    .onEnded { _ in if let drag { player.seek(to: drag * length) }; drag = nil })
            }
            .frame(height: 44)
            .accessibilityElement()
            .accessibilityLabel(Text(verbatim: s.title))
            .accessibilityValue(Text(verbatim: clock(s.pos)))
            .accessibilityAdjustableAction { player.seek(by: $0 == .increment ? 15 : -15) }
            HStack {
                Text(verbatim: clock(at * length))
                Spacer()
                if s.loading { Text("player_making") } else { Text(verbatim: clock(s.length)) }
            }
            .typo(12, 16).monospacedDigit().foregroundStyle(Color("Muted")).accessibilityHidden(true)
        }
    }

    /// A natural voice was chosen but isn't on the phone yet: why the phone's voice reads.
    private var phoneNote: Text {
        let v = model.settings.voice
        func text(_ key: String) -> Text { Text(verbatim: String(format: NSLocalizedString(key, comment: ""), v.name)) }
        guard v != .phone else { return Text("player_phone_voice") }
        switch packs.status[v] ?? .missing {
        case .ready: return Text("player_phone_voice")
        case .waiting: return text("voice_pending_wifi")
        case .downloading: return text("voice_pending_player")
        case .missing, .failed: return text("voice_missing_player")
        }
    }
}

private struct NoteLine: View {
    let text: Text
    var body: some View { text.typo(13, 18).foregroundStyle(Color("Muted")).fixedSize(horizontal: false, vertical: true) }
}

extension VoiceChoice {
    var name: String { NSLocalizedString("voice_" + rawValue, comment: "") }
}

/// Which voice reads, with a sample of each, and how fast (Android's Dinleme page).
struct VoicePage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        GroupsPage(title: "set_audio") {
            VoiceRows()
            RowGroup {
                PageRow(title: Text("listen_speed"), value: speedLabel(model.settings.speechRate)) { model.sheet = .listenSpeed }
            }
        }
    }
}

/// The voices with their samples and downloads: in Dinleme and in the first steps.
struct VoiceRows: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var packs = VoicePacks.shared
    @StateObject private var sample = VoiceSample()
    @State private var asking: VoiceChoice?

    var body: some View {
        RowGroup("voice_title", note: sample.failed ? "sample_error" : "voice_download_hint") {
            ForEach(VoiceChoice.allCases, id: \.self) { v in
                if v != VoiceChoice.allCases.first { GroupLine(leading: 48) }
                row(v)
            }
        }
        .onDisappear { sample.stop() }
        .alert(Text(verbatim: String(format: NSLocalizedString("voice_mobile_title", comment: ""), asking?.name ?? "")), isPresented: Binding(get: { asking != nil }, set: { if !$0 { asking = nil } }), presenting: asking) { v in
            Button("voice_download_now") { packs.download(v, mobileData: true) }
            Button("voice_wait_wifi", role: .cancel) { packs.download(v, mobileData: false) }
        } message: { v in Text(verbatim: String(format: NSLocalizedString("voice_mobile_text", comment: ""), VoicePack.of(v)?.megabytes ?? 0)) }
    }

    private func download(_ v: VoiceChoice) { if packs.unmetered { packs.download(v, mobileData: false) } else { asking = v } }

    private func row(_ v: VoiceChoice) -> some View {
        let on = model.settings.voice == v
        let status = packs.status[v] ?? .missing
        return HStack(spacing: 0) {
            Button {
                model.settings.voice = v
                packs.download(v, mobileData: false)
            } label: {
                HStack(spacing: 12) {
                    Circle().strokeBorder(on ? Color("AccentColor") : Color("Muted"), lineWidth: 2)
                        .overlay { if on { Circle().fill(Color("AccentColor")).padding(5) } }
                        .frame(width: 20, height: 20)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(verbatim: v.name).typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                        if let pack = VoicePack.of(v) {
                            Text(verbatim: String(format: NSLocalizedString("voice_size", comment: ""), pack.megabytes) + " · " + label(status))
                                .typo(13, 18).foregroundStyle(Color("Muted"))
                        }
                    }
                    Spacer(minLength: 0)
                }
                .frame(minHeight: 60)
                .contentShape(Rectangle())
            }
            .accessibilityAddTraits(on ? .isSelected : [])
            .accessibilityIdentifier("voice-" + v.rawValue)
            if v != .phone {
                switch status {
                case .ready:
                    Ico("check_circle", 24).foregroundStyle(Color("AccentColor")).frame(width: 48).accessibilityLabel(Text("voice_ready"))
                case .downloading(let percent):
                    Circle().stroke(Color("Track"), lineWidth: 3)
                        .overlay { Circle().trim(from: 0, to: Double(percent) / 100).stroke(Color("AccentColor"), style: .init(lineWidth: 3, lineCap: .round)).rotationEffect(.degrees(-90)) }
                        .frame(width: 22, height: 22).frame(width: 48).accessibilityHidden(true)
                default:
                    Button { download(v) } label: { Ico("download", 24).foregroundStyle(Color("Ink")).frame(width: 48, height: 52).contentShape(Rectangle()) }
                        .accessibilityLabel(Text(verbatim: String(format: NSLocalizedString("voice_download", comment: ""), v.name)))
                        .accessibilityIdentifier("download-" + v.rawValue)
                }
            }
            Button { sample.toggle(v) } label: {
                Ico(sample.playing == v ? "stop" : "play", 20).foregroundStyle(Color("OnSelected"))
                    .frame(width: 40, height: 40).background(Color("Selected"), in: Circle()).touch(4, 4)
            }
            .accessibilityLabel(Text(verbatim: String(format: NSLocalizedString(sample.playing == v ? "stop_sample" : "play_sample", comment: ""), v.name)))
        }
        .buttonStyle(.plain)
        .padding(.leading, 16)
        .padding(.trailing, 12)
    }

    private func label(_ s: VoicePacks.Status) -> String {
        switch s {
        case .ready: NSLocalizedString("voice_ready", comment: "")
        case .downloading(let p): String(format: NSLocalizedString("voice_downloading", comment: ""), p)
        case .waiting: NSLocalizedString("voice_waiting_wifi", comment: "")
        case .failed: NSLocalizedString("voice_failed", comment: "")
        case .missing: NSLocalizedString("voice_not_downloaded", comment: "")
        }
    }
}

/// The natural samples are short recordings from the models themselves, so they play before a download.
@MainActor
private final class VoiceSample: NSObject, ObservableObject, AVAudioPlayerDelegate, AVSpeechSynthesizerDelegate {
    @Published private(set) var playing: VoiceChoice?
    @Published private(set) var failed = false
    private var recording: AVAudioPlayer?
    private let synth = AVSpeechSynthesizer()

    func toggle(_ v: VoiceChoice) {
        let same = playing == v
        stop()
        failed = false
        if same { return }
        Player.shared.pause()
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        if v == .phone {
            let u = AVSpeechUtterance(string: NSLocalizedString("sample_text", comment: ""))
            u.voice = AVSpeechSynthesisVoice(language: Bundle.main.preferredLocalizations.first == "en" ? "en-US" : "tr-TR")
            synth.delegate = self
            synth.speak(u)
        } else {
            recording = Bundle.main.url(forResource: "sample_" + v.rawValue, withExtension: "mp3").flatMap { try? AVAudioPlayer(contentsOf: $0) }
            recording?.delegate = self
            guard recording?.play() == true else { failed = true; return }
        }
        playing = v
    }

    func stop() {
        playing = nil
        recording?.stop()
        recording = nil
        synth.stopSpeaking(at: .immediate)
    }

    nonisolated func audioPlayerDidFinishPlaying(_ p: AVAudioPlayer, successfully: Bool) { Task { @MainActor in self.playing = nil } }
    nonisolated func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) { Task { @MainActor in if self.playing == .phone { self.playing = nil } } }
}

struct ListenSpeedPanel: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            PanelTitle(text: Text("listen_speed")).padding(.horizontal, 20).padding(.bottom, 6)
            ForEach(Player.speeds, id: \.self) { v in
                ChoiceRow(title: LocalizedStringKey(speedLabel(v)), on: model.settings.speechRate == v) {
                    model.settings.speechRate = v
                    Player.shared.setSpeed(v)
                    model.sheet = nil
                }
                .padding(.horizontal, 4)
            }
        }
    }
}
