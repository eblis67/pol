package app.pol.core

/**
 * Whether a dial sent at [sentAtMs] (milliseconds since the epoch, stamped by the sender) may still be
 * placed at [nowMs].
 *
 * A dial has no business arriving late: the sender plays ringback from the moment it sends, and the user
 * gives up and hangs up within seconds — yet the op itself carries no expiry, so a request held up in a
 * dead link's buffers (or a transport queue) used to be placed minutes later, on its own, after the user
 * had given up (seen 2026-12-08: a dial placed itself up to ~5 minutes late). A dial older than
 * [MAX_AGE_MS] is refused. A sender that does not stamp its dials (older clients, [sentAtMs] == 0) cannot
 * be judged — it is placed as before. A stamp from the near future (the two phones' clocks differ by a
 * second or two; both sync to network time) is placed: refusing it would break every dial over a small
 * clock skew, and the cancel below covers a dial the user ended.
 */
object DialFreshness {
    /** A dial older than this is never placed. */
    const val MAX_AGE_MS = 30_000L

    fun fresh(sentAtMs: Long, nowMs: Long): Boolean =
        sentAtMs == 0L || sentAtMs > nowMs || nowMs - sentAtMs <= MAX_AGE_MS
}
