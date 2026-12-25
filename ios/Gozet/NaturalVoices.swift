import Foundation
import OnnxRuntimeBindings

/// The natural voices, the same models as on Android, run on the phone with ONNX Runtime and read Turkish: Duru
/// (yazgı-tts-1 by Erkam Kavak) and Ekin (EMA Lightning by Canberk Aslan), both Apache License 2.0.
actor NaturalVoices {
    static let shared = NaturalVoices()

    enum Fault: Error { case model }

    private var env: ORTEnv?
    private var ema: Ema?
    private var yazgi: Yazgi?

    static func rate(_ voice: VoiceChoice) -> Double { voice == .ema ? 48_000 : 24_000 }

    /// Mono audio for a piece of text.
    func speak(_ text: String, _ voice: VoiceChoice) throws -> [Float] {
        let env = try self.env ?? ORTEnv(loggingLevel: .error)
        self.env = env
        switch voice {
        case .ema:
            if ema == nil { ema = try Ema(env, VoicePack.ema.folder) }
            return try ema!.speak(text)
        case .yazgi:
            if yazgi == nil { yazgi = try Yazgi(env, VoicePack.yazgi.folder) }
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

// MARK: ONNX Runtime

private func session(_ env: ORTEnv, _ file: URL) throws -> ORTSession {
    let o = try ORTSessionOptions()
    try o.setIntraOpNumThreads(Int32(min(4, max(2, ProcessInfo.processInfo.activeProcessorCount))))
    try o.setGraphOptimizationLevel(.all)
    return try ORTSession(env: env, modelPath: file.path, sessionOptions: o)
}

private func value<T>(_ list: [T], _ type: ORTTensorElementDataType, _ shape: Int...) throws -> ORTValue {
    try list.withUnsafeBytes { try ORTValue(tensorData: NSMutableData(data: Data($0)), elementType: type, shape: shape.map(NSNumber.init(value:))) }
}

private func longs(_ list: [Int64], _ shape: Int...) throws -> ORTValue {
    try list.withUnsafeBytes { try ORTValue(tensorData: NSMutableData(data: Data($0)), elementType: .int64, shape: shape.map(NSNumber.init(value:))) }
}

private func floats(_ list: [Float], _ shape: Int...) throws -> ORTValue {
    try list.withUnsafeBytes { try ORTValue(tensorData: NSMutableData(data: Data($0)), elementType: .float, shape: shape.map(NSNumber.init(value:))) }
}

/// A mask that lets everything through.
private func ones(_ n: Int) throws -> ORTValue { try value([UInt8](repeating: 1, count: n), .bool, 1, n) }

private func array<T>(_ data: NSMutableData, _ type: T.Type) -> [T] {
    let n = data.length / MemoryLayout<T>.stride
    return [T](unsafeUninitializedCapacity: n) { buffer, count in
        data.getBytes(buffer.baseAddress!, length: n * MemoryLayout<T>.stride)
        count = n
    }
}

private extension ORTSession {
    func run(_ inputs: [String: ORTValue], _ outputs: [String]) throws -> [ORTValue] {
        let r = try run(withInputs: inputs, outputNames: Set(outputs), runOptions: nil)
        return try outputs.map { name in
            guard let v = r[name] else { throw NaturalVoices.Fault.model }
            return v
        }
    }
}

// MARK: Ekin

/// Letters to durations, then a frame timeline to sound in four steps, then 48 kHz audio (Android's EmaVoice.kt).
private final class Ema {
    private struct Config: Decodable { var vocab: [String]; var times: [Double]; var latent_dim: Int; var hop: Int }
    private let text: ORTSession, sound: ORTSession, decoder: ORTSession
    private let index: [Character: Int64]
    private let vocab: Set<Character>
    private let steps: Int, latent: Int, hop: Int

    init(_ env: ORTEnv, _ dir: URL) throws {
        let c = try JSONDecoder().decode(Config.self, from: Data(contentsOf: dir.appending(path: "ema.json")))
        var index: [Character: Int64] = [:]
        for (i, v) in c.vocab.enumerated() where v.count == 1 { index[Character(v)] = Int64(i) }
        self.index = index
        vocab = Set(index.keys)
        (steps, latent, hop) = (c.times.count, c.latent_dim, c.hop)
        text = try session(env, dir.appending(path: "text.onnx"))
        sound = try session(env, dir.appending(path: "sound.onnx"))
        decoder = try session(env, dir.appending(path: "decoder.onnx"))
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
        let dur = array(try r[1].tensorData(), Float.self)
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
        let latents = array(try sound.run([
            "h": h, "dur": r[1], "mask": ones(n), "cw": longs(words, 1, n), "wstart": longs(starts, 1, n),
            "fw": longs(fw, 1, total), "fp": floats(fp, 1, total), "fmask": ones(total), "noise": floats(noise, 1, steps, total, latent),
        ], ["latents"])[0].tensorData(), Float.self)
        // [1, T, latent] to [1, latent, T] for the decoder.
        var z = [Float](repeating: 0, count: latents.count)
        for t in 0..<total { for c in 0..<latent { z[c * total + t] = latents[t * latent + c] } }
        let audio = array(try decoder.run(["z": floats(z, 1, latent, total)], ["audio"])[0].tensorData(), Float.self)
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
    private let prefill: ORTSession, step: ORTSession, head: ORTSession, decoder: ORTSession
    private let chars: [Character: Int64]
    private let silence: [Int64]
    private let layers: Int, heads: Int, dim: Int
    private let voice: [Float]
    private let slots = 1024

    init(_ env: ORTEnv, _ dir: URL) throws {
        let c = try JSONDecoder().decode(Config.self, from: Data(contentsOf: dir.appending(path: "yazgi.json")))
        chars = Dictionary(c.chars.enumerated().map { ($1, Int64($0 + 2)) }, uniquingKeysWith: { $1 })
        silence = c.silence
        (layers, heads, dim) = (c.layers, c.heads, c.head_dim)
        prefill = try session(env, dir.appending(path: "prefill-int8.onnx"))
        step = try session(env, dir.appending(path: "step-int8.onnx"))
        head = try session(env, dir.appending(path: "head-int8.onnx"))
        decoder = try session(env, dir.appending(path: "decoder-int8.onnx"))
        voice = array(NSMutableData(data: try Data(contentsOf: dir.appending(path: "voices/female-04.bin"))), Float.self)
    }

    private static let spaces = Rx(#"\s+"#)

    private func encode(_ text: String) -> [Int64] {
        TurkishText.lower(Self.spaces.replace(text.precomposedStringWithCanonicalMapping, with: " ").trimmingCharacters(in: .whitespaces)).compactMap { chars[$0] }
    }

    private func gumbel(_ n: Int) -> [Float] { (0..<n).map { _ in -log(-log(Float.random(in: 1e-10..<0.99999994))) } }

    /// The next frame's sixteen codes, or nil at the end of the sentence.
    private func frame(_ h: [Float]) throws -> [Int64]? {
        let r = try head.run(["h": floats(h, 1, h.count), "g1": floats(gumbel(2049), 1, 2049), "g2": floats(gumbel(15 * 2048), 15, 2048)], ["frame", "stop"])
        return array(try r[1].tensorData(), UInt8.self).first == 0 ? array(try r[0].tensorData(), Int64.self) : nil
    }

    func speak(_ text: String) throws -> [Float] {
        let size = layers * heads * slots * dim * MemoryLayout<Float>.stride
        // Shared with ONNX Runtime, which reads what is written here between two runs.
        guard let kBuf = NSMutableData(length: size), let vBuf = NSMutableData(length: size), let keys = NSMutableData(length: slots) else { throw NaturalVoices.Fault.model }
        let shape = [layers, 1, heads, slots, dim].map(NSNumber.init(value:))
        let kc = try ORTValue(tensorData: kBuf, elementType: .float, shape: shape)
        let vc = try ORTValue(tensorData: vBuf, elementType: .float, shape: shape)
        let kt = try ORTValue(tensorData: keys, elementType: .bool, shape: [1, 1, 1, slots].map(NSNumber.init(value:)))
        let vt = try floats(voice, 1, 4, voice.count / 4)
        let line = dim * MemoryLayout<Float>.stride
        func copy(_ from: ORTValue, _ to: NSMutableData, at: Int, count: Int) throws {
            let source = try from.tensorData()
            for r in 0..<layers * heads {
                memcpy(to.mutableBytes + (r * slots + at) * line, source.bytes + r * count * line, count * line)
            }
        }
        let mask = keys.mutableBytes.assumingMemoryBound(to: UInt8.self)

        var joined: [[Int64]] = []
        let pieces = Self.chunks(TurkishText.spoken(text))
        for (i, piece) in pieces.enumerated() {
            let ids = encode(piece)
            if ids.isEmpty { continue }
            let first = try prefill.run(["tokens": longs(ids, 1, ids.count), "voice": vt], ["h", "k", "v"])
            var pos = try first[1].tensorTypeAndShapeInfo().shape[3].intValue
            try copy(first[1], kBuf, at: 0, count: pos)
            try copy(first[2], vBuf, at: 0, count: pos)
            for j in 0..<slots { mask[j] = j < pos ? 1 : 0 }
            let most = min(40 + 2 * ids.count, slots - pos - 1)
            guard var now = try frame(array(try first[0].tensorData(), Float.self)) else { continue }
            var frames = [now]
            while frames.count < most {
                try Task.checkCancellation()
                let next: [Int64]? = try autoreleasepool {
                    let r = try step.run(["prev": longs(now, 1, 16), "pos": longs([Int64(pos)], 1, 1), "kc": kc, "vc": vc, "keys": kt], ["h", "kn", "vn"])
                    try copy(r[1], kBuf, at: pos, count: 1)
                    try copy(r[2], vBuf, at: pos, count: 1)
                    mask[pos] = 1
                    pos += 1
                    return try frame(array(try r[0].tensorData(), Float.self))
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
        let count = try v.tensorTypeAndShapeInfo().shape[2].intValue
        let data = array(try v.tensorData(), Float.self)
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
