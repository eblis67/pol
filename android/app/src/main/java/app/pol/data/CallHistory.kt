package app.pol.data

import android.provider.CallLog
import app.pol.core.CallEntry

/** Which way a call-log row went; the Recents screen labels and colours rows by it. */
enum class CallDirection { INCOMING, OUTGOING, MISSED, OTHER }

/**
 * Maps a [CallLog.Calls] type to a direction, kept pure so it is unit-testable. A rejected call
 * counts as missed (it never connected, and every dialer shows it with the missed ones); a call
 * answered on another device was still an incoming call that connected.
 */
fun callDirection(type: Int): CallDirection = when (type) {
    CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
    CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> CallDirection.MISSED
    CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> CallDirection.INCOMING
    else -> CallDirection.OTHER
}

/** "0:45", "12:03", "1:02:03" — how the Recents screen shows a call's length. */
fun formatCallDuration(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * Read side of Pol's own Recents screen: the phone's call log through [CallLogRepo] — the same
 * rows the bridge mirrors to the iPhone — newest first. Reading only needs READ_CALL_LOG, which
 * the bridge already holds; nothing here writes to the log.
 */
class CallHistory(private val repo: CallLogRepo) {

    /** The newest [limit] calls, newest first. */
    fun recent(limit: Int = 200): List<CallEntry> = repo.since(0, limit).reversed()
}
