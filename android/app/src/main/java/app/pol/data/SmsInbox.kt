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
 *
 * Speed, measured on the owner's phone (2026-12-06, the 1.4.10 coalescing already in place and
 * the screens still slow): the cost was never the repeat loads — it was each load itself. The
 * list summarised the whole store in memory (a 5,000-row scan with full bodies, to keep 200
 * summaries) and a thread loaded up to 1,000 messages whose views were then all built before
 * first paint (a 32 MB GC churn in the problem report, on a weak SoC). So: the list now reads
 * the provider's own conversations table, and a thread paints only its newest page.
 */
class SmsInbox(private val repo: SmsRepo) {

    /**
     * Conversations, newest first: one row per conversation from the provider's conversations
     * table, unread counts from one narrow pass over the unread rows, addresses resolved from
     * canonical-address ids (cached for the process). If the conversations table cannot be
     * read on this phone, the old summarised scan is the fallback, with a smaller cap.
     *
     * The result is cached for the process (see [preload]): the first open after a cold start
     * used to pay the whole query + counts + address resolutions before first paint — over a
     * minute on this phone on 1.4.13, while the second open was instant from the warm caches.
     * A provider change invalidates the cache (wired in Hub's changeListener), so what the
     * list shows is never older than the last change.
     */
    fun threads(limit: Int = 200): List<SmsThread> {
        if (limit == DEFAULT_LIMIT) cachedThreads?.let { return it }
        val convs = repo.conversations(limit)
        val rows = if (convs != null) {
            val counts = repo.unreadThreadCounts() ?: emptyMap()
            convs.map { row ->
                SmsThread(row.thread, addressOf(row.recipientIds), row.snippet, row.date,
                    counts[row.thread] ?: 0, null)
            }
        } else {
            summarizeThreads(repo.query(null, null, "date DESC", 2000), limit)
        }
        if (limit == DEFAULT_LIMIT) cachedThreads = rows
        return rows
    }

    /** The newest [limit] messages of a conversation, oldest first: the thread screen's first
     *  paint. Ask for one more than the page to learn whether older messages exist. */
    fun latest(thread: Long, limit: Int): List<Sms> =
        repo.query("thread_id = ?", arrayOf(thread.toString()), "_id DESC", limit)
            .sortedWith(compareBy({ it.date }, { it.id }))

    /** Up to [limit] messages older than [beforeId] (exclusive), oldest first: one page of
     *  history above what the thread screen already shows. */
    fun pageBefore(thread: Long, beforeId: Long, limit: Int): List<Sms> =
        repo.query("thread_id = ? AND _id < ?", arrayOf(thread.toString(), beforeId.toString()),
            "_id DESC", limit).sortedWith(compareBy({ it.date }, { it.id }))

    /**
     * Everything from [floorId] (the oldest message the thread screen has paged in) to the
     * newest: the already-shown window, refreshed on a provider change. The query takes the
     * newest rows of the window first, so a window grown huge by paging keeps its newest end.
     */
    fun window(thread: Long, floorId: Long): List<Sms> =
        repo.query("thread_id = ? AND _id >= ?", arrayOf(thread.toString(), floorId.toString()),
            "_id DESC", 5000).sortedWith(compareBy({ it.date }, { it.id }))

    /** The display address of a conversation: its first recipient's address (Pol's threads
     *  are one-to-one in practice; a group thread shows its first participant, as the newest
     *  message's own address did before). Resolutions are cached for the process. */
    private fun addressOf(recipientIds: List<Long>): String {
        val id = recipientIds.firstOrNull() ?: return ""
        addressCache[id]?.let { return it }
        val a = repo.canonicalAddress(id) ?: return ""
        if (a.isNotEmpty()) addressCache[id] = a
        return a
    }

    companion object {
        /** Canonical-address resolutions are stable for the life of the process; caching them
         *  keeps repeat inbox opens free of provider round-trips. */
        private val addressCache = java.util.concurrent.ConcurrentHashMap<Long, String>()
        const val DEFAULT_LIMIT = 200
        /** The conversation list as last read (see [threads]): warm before the first open. */
        @Volatile private var cachedThreads: List<SmsThread>? = null

        /** Reads the list once, off the UI thread, so the first open paints from the cache.
         *  Safe to call repeatedly; a provider change (see [invalidate]) is what refreshes it. */
        fun preload(repo: SmsRepo) {
            runCatching { SmsInbox(repo).threads() }
        }

        /** A provider change means the cached list may be stale; the next open re-reads it. */
        fun invalidate() {
            cachedThreads = null
        }
    }
}
