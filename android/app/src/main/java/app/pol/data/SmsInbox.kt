package app.pol.data

import app.pol.core.Sms

/** One row of Pol's own inbox: a conversation, its newest text and its unread count. */
data class SmsThread(
    val thread: Long,
    val addr: String,
    val snippet: String,
    val date: Long,
    val unread: Int,
    val sub: Int?,
)

/**
 * The grouping behind the inbox list, kept pure so it is unit-testable: [rowsNewestFirst] (the
 * provider's messages, newest first) collapses to one [SmsThread] per conversation — the newest
 * text gives the snippet, time, address and SIM — with unread incoming texts counted across the
 * whole conversation. Conversations keep their newest-first order; at most [limit] are returned.
 */
fun summarizeThreads(rowsNewestFirst: List<Sms>, limit: Int = 200): List<SmsThread> {
    val newest = LinkedHashMap<Long, Sms>()
    val unread = HashMap<Long, Int>()
    for (m in rowsNewestFirst) {
        if (m.thread !in newest) newest[m.thread] = m
        if (m.box == 1 && !m.read) unread[m.thread] = (unread[m.thread] ?: 0) + 1
    }
    return newest.values.take(limit).map { m ->
        SmsThread(m.thread, m.addr, m.body, m.date, unread[m.thread] ?: 0, m.sub)
    }
}

/**
 * Read side of Pol's own inbox screen: conversation list and one conversation's messages, all from
 * the Telephony provider through [SmsRepo]'s queries — the same store the bridge syncs from, so
 * what is read here is what the iPhone sees. Works whether or not Pol holds the SMS role (reading
 * only needs READ_SMS); sending goes through [SmsRepo.send] as everywhere else.
 */
class SmsInbox(private val repo: SmsRepo) {

    /** Conversations, newest first. The provider read is capped so a huge store stays fast. */
    fun threads(limit: Int = 200): List<SmsThread> =
        summarizeThreads(repo.query(null, null, "date DESC", 5000), limit)

    /** One conversation's messages, oldest first (the screen scrolls to the newest). */
    fun messages(thread: Long): List<Sms> =
        repo.query("thread_id = ?", arrayOf(thread.toString()), "date ASC", 1000)
}
