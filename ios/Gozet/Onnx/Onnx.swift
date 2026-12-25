import Foundation

/// Numbers with a shape, for the voices' models. The memory belongs to it, also while a model reads it.
final class Tensor {
    let type: GzType
    let shape: [Int64]
    let data: UnsafeMutableRawPointer
    let bytes: Int
    /// Set for what a model gave; its memory goes with it.
    private let value: OpaquePointer?

    init<T>(_ list: [T], _ type: GzType, _ shape: [Int]) {
        self.type = type
        self.shape = shape.map(Int64.init)
        bytes = list.count * MemoryLayout<T>.stride
        let room = UnsafeMutableRawPointer.allocate(byteCount: max(1, bytes), alignment: 16)
        list.withUnsafeBytes { if let from = $0.baseAddress { room.copyMemory(from: from, byteCount: $0.count) } }
        data = room
        value = nil
    }

    /// Room filled with zeros, written to between two runs.
    init(zeros type: GzType, _ shape: [Int]) {
        self.type = type
        self.shape = shape.map(Int64.init)
        bytes = shape.reduce(1, *) * (type == GZ_BOOL ? 1 : type == GZ_INT64 ? 8 : 4)
        data = .allocate(byteCount: bytes, alignment: 16)
        memset(data, 0, bytes)
        value = nil
    }

    fileprivate init(output: OpaquePointer) throws {
        var count = 0, sizes = [Int64](repeating: 0, count: 8)
        let rank = gz_shape(output, &sizes, 8)
        guard let p = gz_data(output, &count) else { gz_free(output); throw OnnxModel.Fault(why: "no data") }
        type = GZ_FLOAT
        shape = Array(sizes.prefix(rank))
        data = UnsafeMutableRawPointer(mutating: p)
        // Counted in values; how long each one is, is what the reader asks for.
        bytes = count
        value = output
    }

    deinit { if let value { gz_free(value) } else { data.deallocate() } }

    func array<T>(_ type: T.Type) -> [T] {
        let n = value == nil ? bytes / MemoryLayout<T>.stride : bytes
        return Array(UnsafeBufferPointer(start: data.assumingMemoryBound(to: T.self), count: n))
    }

    /// A model's own numbers go into the next one as they are.
    fileprivate var size: Int { value == nil ? bytes : bytes * 4 }
}

/// One model file, run on the processor.
final class OnnxModel {
    struct Fault: Error { let why: String }
    private let model: OpaquePointer

    init(_ file: URL) throws {
        var why = [CChar](repeating: 0, count: 300)
        guard let m = gz_open(file.path, Int32(min(4, max(2, ProcessInfo.processInfo.activeProcessorCount))), &why, why.count) else { throw Fault(why: String(cString: why)) }
        model = m
    }

    deinit { gz_close(model) }

    func run(_ inputs: [String: Tensor], _ outputs: [String]) throws -> [Tensor] {
        let names = inputs.keys.map { strdup($0)! }, wanted = outputs.map { strdup($0)! }
        defer { (names + wanted).forEach { free($0) } }
        let tensors = names.map { inputs[String(cString: $0)]! }
        // All shapes in one place that stays where it is until the run ends.
        let shapes = UnsafeMutablePointer<Int64>.allocate(capacity: max(1, tensors.reduce(0) { $0 + $1.shape.count }))
        defer { shapes.deallocate() }
        var at = 0
        let given: [GzInput] = zip(names, tensors).map { name, t in
            let here = shapes + at
            for (i, n) in t.shape.enumerated() { here[i] = n }
            at += t.shape.count
            return GzInput(name: name, type: t.type, data: t.data, bytes: t.size, shape: here, rank: t.shape.count)
        }
        var out = [OpaquePointer?](repeating: nil, count: outputs.count)
        var why = [CChar](repeating: 0, count: 300)
        let ok = withExtendedLifetime(tensors) {
            gz_run(model, given, given.count, wanted.map { UnsafePointer<CChar>($0) as UnsafePointer<CChar>? }, wanted.count, &out, &why, why.count)
        }
        guard ok else { throw Fault(why: String(cString: why)) }
        // One that can't be read frees itself; the others go with their tensors.
        let made = out.map { v in Result { try Tensor(output: v!) } }
        return try made.map { try $0.get() }
    }
}
