import Foundation

/// The natural voices, the same models as on Android, run on the phone with ONNX Runtime and read Turkish: Duru
/// (yazgı-tts-1 by Erkam Kavak) and Ekin (EMA Lightning by Canberk Aslan), both Apache License 2.0.
actor NaturalVoices {
    static let shared = NaturalVoices()

    enum Fault: Error { case model }

    private var ema: Ema?
    private var yazgi: Yazgi?

    static func rate(_ voice: VoiceChoice) -> Double { voice == .ema ? 48_000 : 24_000 }

    /// Mono audio for a piece of text.
    func speak(_ text: String, _ voice: VoiceChoice) throws -> [Float] {
        switch voice {
        case .ema:
            if ema == nil { ema = try Ema(VoicePack.ema.folder) }
            return try ema!.speak(text)
        case .yazgi:
            if yazgi == nil { yazgi = try Yazgi(VoicePack.yazgi.folder) }
            return try yazgi!.speak(text)
        case .phone: throw Fault.model
        }
    }

    /// The models take more than a hundred megabytes; they go when nothing is read any more.
    func unload() {
        ema = nil
        yazgi = nil
    }
}

private func longs(_ list: [Int64], _ shape: Int...) -> Tensor { Tensor(list, GZ_INT64, shape) }
private func floats(_ list: [Float], _ shape: Int...) -> Tensor { Tensor(list, GZ_FLOAT, shape) }
/// A mask that lets everything through.
private func ones(_ n: Int) -> Tensor { Tensor([UInt8](repeating: 1, count: n), GZ_BOOL, [1, n]) }

// MARK: Ekin

/// Letters to durations, then a frame timeline to sound in four steps, then 48 kHz audio (Android's EmaVoice.kt).
private final class Ema {
    private struct Config: Decodable { var vocab: [String]; var times: [Double]; var latent_dim: Int; var hop: Int }
    private let text: OnnxModel, sound: OnnxModel, decoder: OnnxModel
    private let index: [Character: Int64]
    private let vocab: Set<Character>
    private let steps: Int, latent: Int, hop: Int

    init(_ dir: URL) throws {
        let c = try JSONDecoder().decode(Config.self, from: Data(contentsOf: dir.appending(path: "ema.json")))
        var index: [Character: Int64] = [:]
        for (i, v) in c.vocab.enumerated() where v.count == 1 { index[Character(v)] = Int64(i) }
        self.index = index
        vocab = Set(index.keys)
        (steps, latent, hop) = (c.times.count, c.latent_dim, c.hop)
        text = try OnnxModel(dir.appending(path: "text.onnx"))
        sound = try OnnxModel(dir.appending(path: "sound.onnx"))
        decoder = try OnnxModel(dir.appending(path: "decoder.onnx"))
    }

    func speak(_ s: String) throws -> [Float] {
        var out: [Float] = []
        for (piece, pause) in TurkishText.chunks(TurkishText.alphabet(TurkishText.spoken(s), vocab)) {
            out += try speakPiece(Array(piece))
            if pause > 0 { out += [Float](repeating: 0, count: Int(48_000 * pause)) }
        }
        return out
    }

    private func speakPiece(_ t: [Character]) throws -> [Float] {
        let n = t.count
        var word = 0, start = 0
        var words = [Int64](repeating: 0, count: n), starts = words
        for i in 0..<n {
            if t[i] != " ", i == 0 || t[i - 1] == " " {
                if i > 0 { word += 1 }
                start = i
            }
            words[i] = Int64(word)
            starts[i] = Int64(start)
        }
        let r = try text.run(["ids": longs(t.map { index[$0] ?? 1 }, 1, n), "mask": ones(n)], ["h", "dur"])
        let h = r[0]
        let dur = r[1].array(Float.self)
        // Frames per word, then each frame's word and its place inside that word.
        var perWord = [Double](repeating: 0, count: word + 1)
        for i in 0..<n { perWord[Int(words[i])] += Double(dur[i]) }
        let counts = perWord.map { min(250, max(1, Int($0.rounded()))) }
        let total = min(3000, counts.reduce(0, +))
        var fw: [Int64] = [], fp: [Float] = []
        outer: for (w, c) in counts.enumerated() {
            for k in 0..<c {
                if fw.count >= total { break outer }
                fw.append(Int64(w))
                fp.append(Float(Double(k) / Double(c)))
            }
        }
        let noise = gaussian(steps * total * latent)
        let latents = try sound.run([
            "h": h, "dur": r[1], "mask": ones(n), "cw": longs(words, 1, n), "wstart": longs(starts, 1, n),
            "fw": longs(fw, 1, total), "fp": floats(fp, 1, total), "fmask": ones(total), "noise": floats(noise, 1, steps, total, latent),
        ], ["latents"])[0].array(Float.self)
        // [1, T, latent] to [1, latent, T] for the decoder.
        var z = [Float](repeating: 0, count: latents.count)
        for t in 0..<total { for c in 0..<latent { z[c * total + t] = latents[t * latent + c] } }
        let audio = try decoder.run(["z": floats(z, 1, latent, total)], ["audio"])[0].array(Float.self)
        return Array(audio.prefix(total * hop))
    }

    private func gaussian(_ n: Int) -> [Float] {
        var out: [Float] = []
        out.reserveCapacity(n + 1)
        while out.count < n {
            let r = (-2 * log(Float.random(in: 1e-10..<1))).squareRoot(), a = 2 * Float.pi * Float.random(in: 0..<1)
            out.append(r * cos(a))
            out.append(r * sin(a))
        }
        return Array(out.prefix(n))
    }
}

// MARK: Duru

/// A talker writes one 80 ms frame at a time, a small predictor fills each frame's codes, and the codec turns the frames into
/// 24 kHz audio (Android's YazgiVoice.kt).
private final class Yazgi {
    private struct Config: Decodable { var chars: String; var silence: [Int64]; var layers: Int; var heads: Int; var head_dim: Int }
    private let prefill: OnnxModel, step: OnnxModel, head: OnnxModel, decoder: OnnxModel
    private let chars: [Character: Int64]
    private let silence: [Int64]
    private let layers: Int, heads: Int, dim: Int
    private let voice: [Float]
    private let slots = 1024

    init(_ dir: URL) throws {
        let c = try JSONDecoder().decode(Config.self, from: Data(contentsOf: dir.appending(path: "yazgi.json")))
        chars = Dictionary(c.chars.enumerated().map { ($1, Int64($0 + 2)) }, uniquingKeysWith: { $1 })
        silence = c.silence
        (layers, heads, dim) = (c.layers, c.heads, c.head_dim)
        prefill = try OnnxModel(dir.appending(path: "prefill-int8.onnx"))
        step = try OnnxModel(dir.appending(path: "step-int8.onnx"))
        head = try OnnxModel(dir.appending(path: "head-int8.onnx"))
        decoder = try OnnxModel(dir.appending(path: "decoder-int8.onnx"))
        let raw = try Data(contentsOf: dir.appending(path: "voices/female-04.bin"))
        var numbers = [Float](repeating: 0, count: raw.count / 4)
        _ = numbers.withUnsafeMutableBytes { raw.copyBytes(to: $0) }
        voice = numbers
    }

    private static let spaces = Rx(#"\s+"#)

    private func encode(_ text: String) -> [Int64] {
        TurkishText.lower(Self.spaces.replace(text.precomposedStringWithCanonicalMapping, with: " ").trimmingCharacters(in: .whitespaces)).compactMap { chars[$0] }
    }

    private func gumbel(_ n: Int) -> [Float] { (0..<n).map { _ in -log(-log(Float.random(in: 1e-10..<0.99999994))) } }

    /// The next frame's sixteen codes, or nil at the end of the sentence.
    private func frame(_ h: [Float]) throws -> [Int64]? {
        let r = try head.run(["h": floats(h, 1, h.count), "g1": floats(gumbel(2049), 1, 2049), "g2": floats(gumbel(15 * 2048), 15, 2048)], ["frame", "stop"])
        return r[1].array(UInt8.self).first == 0 ? r[0].array(Int64.self) : nil
    }

    func speak(_ text: String) throws -> [Float] {
        // ONNX Runtime reads what is written here between two runs.
        let shape = [layers, 1, heads, slots, dim]
        let kc = Tensor(zeros: GZ_FLOAT, shape), vc = Tensor(zeros: GZ_FLOAT, shape), kt = Tensor(zeros: GZ_BOOL, [1, 1, 1, slots])
        let vt = floats(voice, 1, 4, voice.count / 4)
        let line = dim * MemoryLayout<Float>.stride
        func copy(_ from: Tensor, _ to: Tensor, at: Int, count: Int) {
            for r in 0..<layers * heads {
                memcpy(to.data + (r * slots + at) * line, from.data + r * count * line, count * line)
            }
        }
        let mask = kt.data.assumingMemoryBound(to: UInt8.self)

        var joined: [[Int64]] = []
        let pieces = Self.chunks(TurkishText.spoken(text))
        for (i, piece) in pieces.enumerated() {
            let ids = encode(piece)
            if ids.isEmpty { continue }
            let first = try prefill.run(["tokens": longs(ids, 1, ids.count), "voice": vt], ["h", "k", "v"])
            var pos = Int(first[1].shape[3])
            copy(first[1], kc, at: 0, count: pos)
            copy(first[2], vc, at: 0, count: pos)
            for j in 0..<slots { mask[j] = j < pos ? 1 : 0 }
            let most = min(40 + 2 * ids.count, slots - pos - 1)
            guard var now = try frame(first[0].array(Float.self)) else { continue }
            var frames = [now]
            while frames.count < most {
                try Task.checkCancellation()
                let next: [Int64]? = try autoreleasepool {
                    let r = try step.run(["prev": longs(now, 1, 16), "pos": longs([Int64(pos)], 1, 1), "kc": kc, "vc": vc, "keys": kt], ["h", "kn", "vn"])
                    copy(r[1], kc, at: pos, count: 1)
                    copy(r[2], vc, at: pos, count: 1)
                    mask[pos] = 1
                    pos += 1
                    return try frame(r[0].array(Float.self))
                }
                guard let next else { break }
                now = next
                frames.append(next)
            }
            joined += frames
            if i < pieces.count - 1 {
                joined += [[Int64]](repeating: silence, count: max(1, Int((TurkishText.pause(after: piece) * 12.5).rounded())))
            }
        }
        return joined.isEmpty ? [Float](repeating: 0, count: 2400) : try decode(joined)
    }

    private static let sentence = Rx(#"(?<=[.!?…])\s+"#)

    /// Whole sentences packed into pieces of at most 300 characters, as the model was trained.
    private static func chunks(_ text: String) -> [String] {
        var out: [String] = []
        for p in sentence.split(text.trimmingCharacters(in: .whitespaces)).flatMap({ $0.count > 300 ? TurkishText.pieces($0, max: 300) : [$0] }) where !p.isEmpty {
            if let last = out.last, last.count + 1 + p.count <= 300 { out[out.count - 1] = last + " " + p } else { out.append(p) }
        }
        return out
    }

    /// Codes to audio: the decoder gives windowed frames, joined here by overlap-add.
    private func decode(_ frames: [[Int64]]) throws -> [Float] {
        let (size, hop, t) = (960, 240, frames.count)
        var codes = [Int64](repeating: 0, count: 16 * t)
        for f in 0..<t { for q in 0..<16 { codes[q * t + f] = frames[f][q] } }
        let v = try decoder.run(["codes": longs(codes, 1, 16, t)], ["frames"])[0]
        let count = Int(v.shape[2])
        let data = v.array(Float.self)
        let window = (0..<size).map { 0.5 - 0.5 * cos(2 * Float.pi * Float($0) / Float(size)) }
        var y = [Float](repeating: 0, count: (count - 1) * hop + size), weight = y
        for i in 0..<count {
            for n in 0..<size {
                y[i * hop + n] += data[n * count + i]
                weight[i * hop + n] += window[n] * window[n]
            }
        }
        let pad = (size - hop) / 2
        var audio = (0..<count * hop).map { y[pad + $0] / max(weight[pad + $0], 1e-8) }
        let fadeIn = min(240, audio.count / 2), fadeOut = min(720, audio.count / 2)
        for i in 0..<fadeIn { audio[i] *= Float(i) / Float(fadeIn) }
        for i in 0..<fadeOut { audio[audio.count - 1 - i] *= Float(i) / Float(fadeOut) }
        return audio
    }
}
