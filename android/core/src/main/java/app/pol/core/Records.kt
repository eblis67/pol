package app.pol.core

import java.io.ByteArrayOutputStream

/** Record kinds (protocol §2). */
object Kind {
    const val HELLO = 0x01
    const val HELLO_ACK = 0x02
    const val REJECT = 0x03
    const val SEALED = 0x10
}

object Reject {
    const val BAD_VERSION = 1
    const val UNKNOWN_DEVICE = 2
    const val PAIRING_CLOSED = 3
    const val BUSY = 4
}

class Record(val kind: Int, val body: ByteArray) {
    fun encoded(): ByteArray {
        require(body.size <= 65534) { "record body too large" }
        val len = body.size + 1
        val out = ByteArray(body.size + 3)
        out[0] = (len ushr 8).toByte()
        out[1] = len.toByte()
        out[2] = kind.toByte()
        System.arraycopy(body, 0, out, 3, body.size)
        return out
    }

    override fun equals(other: Any?) = other is Record && other.kind == kind && other.body.contentEquals(body)
    override fun hashCode() = kind * 31 + body.contentHashCode()
    override fun toString() = "Record(kind=$kind, ${body.size}B)"
}

class FramingException(msg: String) : Exception(msg)

/** Accumulates stream bytes and yields complete records. */
class RecordReader {
    private var buf = ByteArray(4096)
    private var start = 0
    private var end = 0

    val pendingBytes get() = end - start

    /**
     * Framing resync (2026-12-08): a zero length can never start a record, yet the radio hands the reader
     * one again and again — always a few stray bytes, then good records (the field's link log shows the
     * same "zero-length record (pending 4 B)" death twenty times in five days, every time killing a healthy
     * session that then took up to a minute to rebuild, and once swallowing a dial made while the link was
     * down). So a bad header no longer kills the session: the reader hunts for the next plausible record
     * instead (a sane length and a known kind). The session still vets whatever comes out — its counter
     * and GCM auth reject a wrong candidate — so a hunt that lands on the wrong bytes ends the session
     * exactly as the framing error would have, only later. Only a hunt that finds no record at all in a
     * whole maximum-size record's worth of bytes gives up ([FramingException]).
     */
    /** Junk discarded by the hunt in progress (one continuous hunt); reset on a successful realignment. */
    private var junkStreak = 0
    /** Bytes the hunt has discarded since the last note was taken, and realignments in that time. */
    private var junkSkipped = 0L
    private var resyncs = 0
    /** True while the head of the buffer is a hunt candidate whose kind has not arrived yet. */
    private var hunting = false

    /** A note for the link log when a session survived a bad chunk ("resynced 1 time, skipped 2 B of junk"),
     *  null when nothing was resynced since the last call. */
    fun takeResyncNote(): String? {
        if (resyncs == 0) return null
        val note = "resynced $resyncs time${if (resyncs == 1) "" else "s"}, skipped $junkSkipped B of junk"
        resyncs = 0; junkSkipped = 0
        return note
    }

    private fun drop(n: Int) {
        junkSkipped += n; junkStreak += n
        start += n
        if (start == end) { start = 0; end = 0 }
        if (junkStreak > MAX_JUNK) throw FramingException("stream desynced: no record in $MAX_JUNK B")
    }

    fun append(data: ByteArray, off: Int = 0, len: Int = data.size) {
        if (end + len > buf.size) {
            val live = end - start
            val nb = if (live + len > buf.size) ByteArray(maxOf(buf.size * 2, live + len)) else buf
            System.arraycopy(buf, start, nb, 0, live)
            buf = nb
            start = 0
            end = live
        }
        System.arraycopy(data, off, buf, end, len)
        end += len
    }

    fun next(): Record? {
        while (true) {
            if (end - start < 2) return null
            val len = ((buf[start].toInt() and 0xff) shl 8) or (buf[start + 1].toInt() and 0xff)
            if (len == 0) {
                // A zero length can never start a record: hunt for the next plausible one (see above).
                hunting = true
                drop(2)
                continue
            }
            if (hunting) {
                // The head is a candidate the hunt aligned on: its shape must check out once it arrives.
                // Kind alone is a weak test (1 in 64 random bytes) — the kinds have fixed shapes (protocol
                // §2/§3: HELLO is 148 B, HELLO_ACK 82 B, REJECT 1 B, a sealed record at least a counter +
                // tag + channel byte), so a candidate must match its kind's shape, not just its kind.
                if (end - start < 3) return null
                val kind = buf[start + 2].toInt() and 0xff
                if (!plausible(len, kind)) { drop(1); continue }
                hunting = false
                junkStreak = 0
                resyncs++
            }
            if (end - start < 2 + len) return null
            val kind = buf[start + 2].toInt() and 0xff
            val body = buf.copyOfRange(start + 3, start + 2 + len)
            start += 2 + len
            if (start == end) { start = 0; end = 0 }
            return Record(kind, body)
        }
    }

    companion object {
        /** A hunt that discards this much without finding a record gives up: the stream is not resyncable. */
        const val MAX_JUNK = 65535

        /** Whether [len] (the record's length field: body + 1) fits [kind]'s fixed shape. A sealed record
         *  holds at least a counter (8 B) + GCM tag (16 B) + channel byte; the handshake records are exact. */
        fun plausible(len: Int, kind: Int) = when (kind) {
            Kind.HELLO -> len == Proto.HELLO_LEN + 1
            Kind.HELLO_ACK -> len == Proto.HELLO_ACK_LEN + 1
            Kind.REJECT -> len == 2
            Kind.SEALED -> len >= 26
            else -> false
        }
    }

    fun drain(): List<Record> {
        val out = ArrayList<Record>()
        while (true) out.add(next() ?: return out)
    }
}

object Bytes {
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    fun concat(vararg parts: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        parts.forEach { o.write(it) }
        return o.toByteArray()
    }
    fun be64(v: Long) = ByteArray(8) { (v ushr (56 - 8 * it)).toByte() }
    fun readBe64(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (b[off + i].toLong() and 0xff)
        return v
    }
    fun b64url(b: ByteArray): String = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    fun unb64url(s: String): ByteArray = java.util.Base64.getUrlDecoder().decode(s)
}
