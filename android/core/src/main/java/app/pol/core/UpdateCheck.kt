package app.pol.core

/**
 * The update check's judgement (panel feature `updateCheck`, 1.4.2): is the version GitHub
 * calls latest newer than this app's own, and is a check due? Pure, so the hub's copy here
 * and PolCore's Swift copy agree exactly — the panels must not disagree about whether a
 * version is out.
 *
 * The check itself (one HTTPS read of the repo's latest published release) lives in the
 * apps; this file only judges what it brought back. Versions are the repo's own: dotted
 * numbers ("1.4.2"), an optional leading "v" (a tag's shape); a pre-release suffix or any
 * other text is not a version the check compares.
 */
object UpdateCheck {
    /** How often an automatic check may run: at most once a day. */
    const val DAY_MS = 24L * 60 * 60 * 1000

    /** A version's numeric parts ("v1.10.2" → [1, 10, 2]); null when the text is not a version. */
    fun parse(text: String): List<Int>? {
        val t = text.trim().removePrefix("v").removePrefix("V")
        if (t.isEmpty()) return null
        val parts = t.split(".")
        if (parts.any { it.isEmpty() || !it.all { c -> c.isDigit() } }) return null
        return parts.map { it.toIntOrNull() ?: return null }
    }

    /** True when [latest] names a strictly newer version than [current]. Unreadable input is never newer. */
    fun isNewer(latest: String, current: String): Boolean {
        val l = parse(latest) ?: return false
        val c = parse(current) ?: return false
        for (i in 0 until maxOf(l.size, c.size)) {
            val a = l.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** An automatic check is due when none has run yet, or the last one is at least a day old. */
    fun shouldCheck(nowMs: Long, lastCheckMs: Long?): Boolean =
        lastCheckMs == null || nowMs - lastCheckMs >= DAY_MS
}
