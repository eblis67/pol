import Foundation

/// Record kinds on the wire (protocol §2).
public enum RecordKind: UInt8, Sendable {
    case hello = 0x01
    case helloAck = 0x02
    case reject = 0x03
    case sealed = 0x10
}

public struct Record: Equatable, Sendable {
    public var kind: UInt8
    public var body: Data

    public init(kind: UInt8, body: Data) {
        self.kind = kind
        self.body = body
    }

    public init(_ kind: RecordKind, _ body: Data) {
        self.init(kind: kind.rawValue, body: body)
    }

    /// `len: u16 ‖ kind ‖ body`.
    public func encoded() -> Data {
        precondition(body.count <= 65534, "record body too large")
        let len = UInt16(body.count + 1)
        var out = Data(capacity: body.count + 3)
        out.append(UInt8(len >> 8))
        out.append(UInt8(len & 0xff))
        out.append(kind)
        out.append(body)
        return out
    }
}

public enum FramingError: Error, Equatable {
    case zeroLength
    /// A hunt for the next record found none in a whole maximum-size record's worth of bytes.
    case desynced
}

/// Accumulates stream bytes and yields complete records. Chunk boundaries carry no meaning.
public struct RecordReader: Sendable {
    private var buffer = Data()

    public init() {}

    public var pendingBytes: Int { buffer.count }

    /// Framing resync (2026-12-08, mirrored from the Android reader): a zero length can never start a
    /// record, yet the radio hands the reader one again and again — always a few stray bytes, then good
    /// records. A bad header no longer fails the stream: the reader hunts for the next plausible record
    /// instead (a sane length and a known kind). The session still vets whatever comes out — its counter
    /// and GCM auth reject a wrong candidate — so a hunt that lands on the wrong bytes ends the session
    /// exactly as this error would have, only later.
    private var hunting = false
    /// Junk discarded by the hunt in progress; reset on a successful realignment.
    private var junkStreak = 0
    /// Bytes the hunt discarded since the last note was taken, and realignments in that time.
    public private(set) var junkSkipped = 0
    public private(set) var resyncs = 0
    /// A hunt that discards this much without finding a record gives up: the stream is not resyncable.
    private static let maxJunk = 65535

    /// Whether `len` (the record's length field: body + 1) fits `kind`'s fixed shape. Kind alone is a
    /// weak test (1 in 64 random bytes) — the kinds have fixed shapes (HELLO is 148 B, HELLO_ACK 82 B,
    /// REJECT 1 B, a sealed record at least a counter + tag + channel byte), so a candidate must match
    /// its kind's shape, not just its kind.
    private static func plausible(len: Int, kind: UInt8) -> Bool {
        switch kind {
        case RecordKind.hello.rawValue: return len == Proto.helloLength + 1
        case RecordKind.helloAck.rawValue: return len == Proto.helloAckLength + 1
        case RecordKind.reject.rawValue: return len == 2
        case RecordKind.sealed.rawValue: return len >= 26
        default: return false
        }
    }

    /// A note for the link log when a session survived a bad chunk, null when nothing was resynced
    /// since the last call.
    public mutating func takeResyncNote() -> String? {
        guard resyncs > 0 else { return nil }
        let note = "resynced \(resyncs) time\(resyncs == 1 ? "" : "s"), skipped \(junkSkipped) B of junk"
        resyncs = 0; junkSkipped = 0
        return note
    }

    private mutating func dropFirst(_ n: Int) throws {
        junkSkipped += n; junkStreak += n
        buffer.removeFirst(n)
        if junkStreak > Self.maxJunk { throw FramingError.desynced }
    }

    public mutating func append(_ data: Data) {
        buffer.append(data)
    }

    /// Returns the next complete record, or nil if more bytes are needed.
    public mutating func next() throws -> Record? {
        while true {
            guard buffer.count >= 2 else { return nil }
            let start = buffer.startIndex
            let len = Int(buffer[start]) << 8 | Int(buffer[start + 1])
            if len == 0 {
                hunting = true
                try dropFirst(2)
                continue
            }
            if hunting {
                // The head is a candidate the hunt aligned on: its shape must check out once it arrives.
                guard buffer.count >= 3 else { return nil }
                if !Self.plausible(len: len, kind: buffer[start + 2]) {
                    try dropFirst(1)
                    continue
                }
                hunting = false
                junkStreak = 0
                resyncs += 1
            }
            guard buffer.count >= 2 + len else { return nil }
            let kind = buffer[start + 2]
            let body = Data(buffer[(start + 3)..<(start + 2 + len)])
            buffer = Data(buffer[(start + 2 + len)...])
            return Record(kind: kind, body: body)
        }
    }

    public mutating func drain() throws -> [Record] {
        var out: [Record] = []
        while let r = try next() { out.append(r) }
        return out
    }
}

extension Data {
    mutating func appendBE(_ v: UInt64) {
        for shift in stride(from: 56, through: 0, by: -8) {
            append(UInt8((v >> UInt64(shift)) & 0xff))
        }
    }

    mutating func appendBE(_ v: UInt16) {
        append(UInt8(v >> 8))
        append(UInt8(v & 0xff))
    }

    func readBE64(at offset: Int) -> UInt64 {
        var v: UInt64 = 0
        for i in 0..<8 { v = v << 8 | UInt64(self[startIndex + offset + i]) }
        return v
    }

    func readBE16(at offset: Int) -> UInt16 {
        UInt16(self[startIndex + offset]) << 8 | UInt16(self[startIndex + offset + 1])
    }

    public var hex: String { map { String(format: "%02x", $0) }.joined() }

    public init?(hex: String) {
        guard hex.count % 2 == 0 else { return nil }
        var out = Data(capacity: hex.count / 2)
        var idx = hex.startIndex
        while idx < hex.endIndex {
            let next = hex.index(idx, offsetBy: 2)
            guard let b = UInt8(hex[idx..<next], radix: 16) else { return nil }
            out.append(b)
            idx = next
        }
        self = out
    }

    public func base64URL() -> String {
        base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    public init?(base64URL s: String) {
        var t = s.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while t.count % 4 != 0 { t += "=" }
        guard let d = Data(base64Encoded: t) else { return nil }
        self = d
    }
}
