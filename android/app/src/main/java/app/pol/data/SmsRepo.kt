package app.pol.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import app.pol.PolApp
import app.pol.core.Sms

/** Reads the SMS provider (read-only) and sends through SmsManager. */
class SmsRepo(private val ctx: Context) {
    private val uri: Uri = Telephony.Sms.CONTENT_URI
    private val prefs = ctx.getSharedPreferences("sms", Context.MODE_PRIVATE)
    private var observer: ContentObserver? = null
    private val thread = HandlerThread("sms-observer").apply { start() }

    /** Highest SMS id already pushed live, so the observer only reports new rows.
     *  Written with commit(), never apply(): this phone's maker kills the app process
     *  aggressively, and an apply() still sitting in memory when the process died let the
     *  watermark regress — the restart then re-emitted old rows, which re-forwarded old
     *  texts to the iPhone and re-posted their notifications (the «ردش می‌کنم دوباره میاد»
     *  bug). The write is synchronous because poll() only ever runs on background threads. */
    private var lastPushed: Long
        get() = prefs.getLong("last_pushed", -1)
        set(v) { prefs.edit().putLong("last_pushed", v).commit() }

    fun maxId(): Long = query("_id > ?", arrayOf("0"), "_id DESC", 1).firstOrNull()?.id ?: 0

    /** Messages with id > [since], oldest first. A full sync (since = 0) is capped to the newest [cap]. */
    fun since(since: Long, cap: Int = 5000): List<Sms> {
        if (since <= 0) return query(null, null, "_id DESC", cap).reversed()
        return query("_id > ?", arrayOf(since.toString()), "_id ASC", cap)
    }

    @SuppressLint("Range")
    fun query(sel: String?, args: Array<String>?, order: String, limit: Int): List<Sms> {
        val out = ArrayList<Sms>()
        val cols = arrayOf("_id", "thread_id", "address", "body", "date", "type", "read", "sub_id")
        try {
            ctx.contentResolver.query(uri, cols, sel, args, "$order LIMIT $limit")?.use { c ->
                val iSub = c.getColumnIndex("sub_id")
                while (c.moveToNext()) {
                    out.add(Sms(
                        id = c.getLong(0), thread = c.getLong(1), addr = c.getString(2) ?: "",
                        body = c.getString(3) ?: "", date = c.getLong(4), box = c.getInt(5),
                        read = c.getInt(6) != 0, sub = if (iSub >= 0 && !c.isNull(iSub)) c.getInt(iSub) else null,
                    ))
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "no SMS permission")
        }
        return out
    }

    /** Called after any change in the SMS store (read flags too), for the unread mirror. */
    @Volatile var changeListener: (() -> Unit)? = null

    /** Ids of unread incoming texts (newest first, capped): the iPhone marks everything else read.
     *  Null when the provider cannot be read, so nothing is sent (an empty list would mark every text read). */
    fun unreadIds(cap: Int = 3000): List<Long>? = try {
        ctx.contentResolver.query(uri, arrayOf("_id"), "read = 0 AND type = 1", null, "_id DESC LIMIT $cap")
            ?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
    } catch (t: Throwable) { null }

    /** One pass over the unread incoming rows: their ids (newest first) and the set of threads
     *  they belong to. Null when the provider cannot be read (same caution as [unreadIds]).
     *  This is the ONLY scan the unread mirror runs now: it used to take three — the mirror's
     *  own id scan, then the notification cleanup re-scanning the same rows twice more, one of
     *  them materialising whole messages — all on every provider change, in the same process
     *  as the inbox screen, whose own loads then queued behind them on this phone's weak CPU. */
    data class UnreadIndex(val ids: List<Long>, val threads: Set<Long>)

    fun unreadIndex(cap: Int = 3000): UnreadIndex? = try {
        ctx.contentResolver.query(uri, arrayOf("_id", "thread_id"), "read = 0 AND type = 1", null, "_id DESC LIMIT $cap")
            ?.use { c ->
                val ids = ArrayList<Long>(); val threads = HashSet<Long>()
                while (c.moveToNext()) { ids.add(c.getLong(0)); threads.add(c.getLong(1)) }
                UnreadIndex(ids, threads)
            }
    } catch (t: Throwable) { null }

    /** Unread incoming counts per thread, from one narrow pass over the unread rows only
     *  (thread_id alone — no bodies, no other columns). Null when the provider cannot be read.
     *  The inbox list's badges come from here now, not from summarising the whole store. */
    fun unreadThreadCounts(): Map<Long, Int>? = try {
        ctx.contentResolver.query(uri, arrayOf("thread_id"), "read = 0 AND type = 1", null, null)
            ?.use { c ->
                val m = HashMap<Long, Int>()
                while (c.moveToNext()) { val t = c.getLong(0); m[t] = (m[t] ?: 0) + 1 }
                m
            }
    } catch (t: Throwable) { null }

    /** One row of the provider's conversations table. */
    data class ConversationRow(val thread: Long, val date: Long, val snippet: String, val recipientIds: List<Long>)

    /**
     * Conversations from the provider's own conversations table (content://mms-sms/conversations):
     * the provider maintains one row per conversation — newest text as the snippet, its time,
     * its recipients as canonical-address ids — so the inbox list is a small read of at most
     * [limit] short rows instead of a scan of the whole message store. Null when the table
     * cannot be read on this phone (the caller falls back to summarising the store).
     * Dates are the table's own (milliseconds for SMS threads, as in the messages table).
     */
    fun conversations(limit: Int = 200): List<ConversationRow>? = try {
        ctx.contentResolver.query(Telephony.Threads.CONTENT_URI,
            arrayOf(Telephony.Threads._ID, Telephony.Threads.DATE, Telephony.Threads.SNIPPET,
                Telephony.Threads.RECIPIENT_IDS),
            null, null, "${Telephony.Threads.DATE} DESC LIMIT $limit")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val ids = (c.getString(3) ?: "").split(' ').mapNotNull { it.toLongOrNull() }
                    add(ConversationRow(c.getLong(0), c.getLong(1), c.getString(2) ?: "", ids))
                }
            }
        }
    } catch (t: Throwable) { null }

    /** A canonical-address id (from a conversation's recipient ids) → the address itself.
     *  Null when the id is unknown. A one-row indexed read on a tiny table. */
    fun canonicalAddress(id: Long): String? = try {
        ctx.contentResolver.query(Uri.parse("content://mms-sms/canonical-addresses/$id"),
            arrayOf("address"), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (t: Throwable) { null }

    fun observe(onNew: (Sms) -> Unit) {
        if (observer != null) return
        if (lastPushed < 0) lastPushed = maxId()
        val o = object : ContentObserver(Handler(thread.looper)) {
            override fun onChange(selfChange: Boolean) {
                // A provider error must not take the whole app (and the call link) down.
                runCatching { poll(onNew) }.onFailure { Log.w(TAG, "sms poll failed: ${it.message}") }
                changeListener?.invoke()
            }
        }
        observer = o
        ctx.contentResolver.registerContentObserver(Uri.parse("content://sms"), true, o)
    }

    /** Called by the observer and by SmsReceiver (the provider may lag the broadcast). */
    @Synchronized fun poll(onNew: (Sms) -> Unit) {
        val news = since(lastPushed.coerceAtLeast(1), 200)
        for (s in news) {
            // Advance the (now durable) watermark BEFORE handing the row out: a process death
            // after this point must never re-emit the row. Losing a live push to a kill in this
            // exact instant is the safe direction — the text is in the provider and the next
            // connect syncs it — while a duplicate forward/notification is user-visible.
            if (s.id > lastPushed) lastPushed = s.id
            onNew(s)
        }
    }

    /**
     * Marks the incoming messages of [thread] up to id [upTo] as read (and seen), as if the user had opened
     * the conversation on this phone. Android only lets the default SMS app write here; Pol is allowed
     * because the WRITE_SMS app-op is granted through adb (see Adb.allowSmsWrite). Returns rows changed, or
     * -1 when the write was refused.
     *
     * The selection also catches rows already read=1 but still seen=0, and the conversation row itself is
     * marked read too: some Messages apps (Google Messages on this phone, observed 2026-11-29) keep showing
     * a conversation as unread until `seen` and the thread's own read flag are set, even when every message
     * row already says read — a messages-only update left their unread badges untouched.
     */
    fun markRead(thread: Long, upTo: Long): Int = try {
        val v = android.content.ContentValues().apply { put("read", 1); put("seen", 1) }
        var rows = ctx.contentResolver.update(uri, v,
            "thread_id = ? AND _id <= ? AND type = 1 AND (read = 0 OR seen = 0)",
            arrayOf(thread.toString(), upTo.toString()))
        // The conversation row carries its own read flag, which conversation lists consult.
        // Stacks differ in which URI form accepts the write, so try each and log the outcome —
        // a problem report then shows exactly which surface this phone honoured.
        val tv = android.content.ContentValues().apply { put("read", 1) }
        val forms = listOf(
            Uri.parse("content://mms-sms/conversations/$thread"),
            Uri.parse("content://sms/conversations/$thread"),
        )
        for (u in forms) {
            val r = runCatching { ctx.contentResolver.update(u, tv, null, null) }
            Log.i(TAG, "thread read $u -> ${r.getOrElse { "refused: ${it.message}" }}")
        }
        rows
    } catch (t: Throwable) {
        Log.w("Pol", "mark read refused: ${t.message}")
        -1
    }

    fun unreadCount(thread: Long, upTo: Long = Long.MAX_VALUE): Int = try {
        ctx.contentResolver.query(uri, arrayOf("_id"),
            "thread_id = ? AND _id <= ? AND type = 1 AND (read = 0 OR seen = 0)",
            arrayOf(thread.toString(), upTo.toString()), null)
            ?.use { it.count } ?: 0
    } catch (t: Throwable) { -1 }

    /**
     * Deletes messages by id, or a whole conversation (its SMS and MMS) when [thread] is set. Needs the same
     * WRITE_SMS app-op as [markRead]. Returns the ids that are gone afterwards, or null when the write was refused.
     */
    fun delete(ids: List<Long>, thread: Long?): List<Long>? {
        val targets = if (thread != null) idsIn(thread) else ids
        if (targets.isEmpty()) return emptyList()
        return try {
            if (thread != null) {
                // Threads URI removes the conversation (MMS too) the way the Messages app does.
                val n = ctx.contentResolver.delete(Uri.parse("content://mms-sms/conversations/$thread"), null, null)
                if (n <= 0) ctx.contentResolver.delete(uri, "thread_id = ?", arrayOf(thread.toString()))
            } else {
                for (chunk in targets.chunked(200)) {
                    ctx.contentResolver.delete(uri, "_id IN (${chunk.joinToString(",")})", null)
                }
            }
            val left = existing(targets)
            if (left.size == targets.size) null else targets - left.toSet()
        } catch (t: Throwable) {
            Log.w(TAG, "delete refused: ${t.message}")
            null
        }
    }

    fun idsIn(thread: Long): List<Long> = try {
        ctx.contentResolver.query(uri, arrayOf("_id"), "thread_id = ?", arrayOf(thread.toString()), null)
            ?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } } ?: emptyList()
    } catch (t: Throwable) { emptyList() }

    private fun existing(ids: List<Long>): List<Long> = ids.chunked(200).flatMap { chunk ->
        try {
            ctx.contentResolver.query(uri, arrayOf("_id"), "_id IN (${chunk.joinToString(",")})", null, null)
                ?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } } ?: emptyList()
        } catch (t: Throwable) { emptyList() }
    }

    /** Every SMS id on the phone (for sync.ids). */
    fun allIds(): List<Long> = try {
        ctx.contentResolver.query(uri, arrayOf("_id"), null, null, "_id ASC")
            ?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } } ?: emptyList()
    } catch (t: Throwable) { emptyList() }

    /** Debug (adb): writes a throw-away incoming row, to test forwarding / blocking without a real SMS. */
    fun insertTest(addr: String, body: String, type: Int = 1): Long = try {
        val v = android.content.ContentValues().apply {
            put("address", addr); put("body", body); put("type", type); put("read", 1); put("seen", 1)
            put("date", System.currentTimeMillis())
        }
        ctx.contentResolver.insert(uri, v)?.lastPathSegment?.toLongOrNull() ?: -1
    } catch (t: Throwable) { Log.w(TAG, "insert refused: ${t.message}"); -1 }

    fun stop() {
        observer?.let { ctx.contentResolver.unregisterContentObserver(it) }
        observer = null
    }

    /**
     * Sends a text. While Pol is not the SMS app, the system writes the sent message to the provider
     * for us; while Pol IS the SMS app, storing it is our job and is done below. [dryRun] skips the
     * radio entirely (tests).
     */
    fun send(to: String, body: String, sub: Int?, requestId: Int, dryRun: Boolean = false): String? {
        if (to.isBlank() || body.isEmpty()) return "empty recipient or body"
        if (dryRun) return null
        var sentSub = SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val mgr = try {
            val base = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java)
                else @Suppress("DEPRECATION") SmsManager.getDefault()
            val subId = (ctx.applicationContext as PolApp).sims.resolveSub(sub, forSms = true)
                ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
            sentSub = subId
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                if (Build.VERSION.SDK_INT >= 31) base.createForSubscriptionId(subId)
                else @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subId)
            } else base
        } catch (t: Throwable) {
            return "no SmsManager: ${t.message}"
        }
        val parts = mgr.divideMessage(body)
        val sent = ArrayList<PendingIntent>()
        val delivered = ArrayList<PendingIntent>()
        parts.forEachIndexed { i, _ ->
            sent.add(pi(requestId, "sent", parts.size, i))
            delivered.add(pi(requestId, "delivered", parts.size, i))
        }
        return try {
            mgr.sendMultipartTextMessage(to, null, parts, sent, delivered)
            // As the default SMS app, the sent row is ours to store (for any other app the system
            // stores it); without it the text would be missing from the thread on both phones.
            if (SmsRole.isDefault(ctx)) {
                runCatching {
                    val v = android.content.ContentValues().apply {
                        put(Telephony.Sms.ADDRESS, to); put(Telephony.Sms.BODY, body)
                        put(Telephony.Sms.DATE, System.currentTimeMillis())
                        put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1)
                        put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                        if (sentSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID)
                            put(Telephony.Sms.SUBSCRIPTION_ID, sentSub)
                    }
                    ctx.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, v)
                }.onFailure { Log.w(TAG, "sent row store failed: ${it.message}") }
            }
            null
        } catch (t: Throwable) {
            t.message ?: t.javaClass.simpleName
        }
    }

    private fun pi(req: Int, kind: String, count: Int, part: Int): PendingIntent {
        // The data URI makes every part's intent distinct, so no two parts or texts share (and overwrite) one.
        val i = Intent(ctx, SmsStatusReceiver::class.java).setAction("app.pol.SMS_$kind")
            .setData(android.net.Uri.parse("pol-sms://$req/$part"))
            .putExtra("req", req).putExtra("part", part).putExtra("count", count)
        return PendingIntent.getBroadcast(ctx, req * 64 + part * 2 + if (kind == "sent") 0 else 1, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object { const val TAG = "Pol" }
}

/** SMS_RECEIVED: nudge the provider poll (the observer also fires). */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as PolApp
        val pending = goAsync()
        Thread {
            try {
                Thread.sleep(1500) // let the default SMS app store it
                runCatching { app.hub.pollSms() }
            } finally {
                pending.finish()
            }
        }.start()
    }
}

class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val delivery = when (intent.action) {
            "app.pol.SMS_sent" -> false
            "app.pol.SMS_delivered" -> true
            else -> return
        }
        val part = intent.getIntExtra("part", -1)
        val count = intent.getIntExtra("count", 0)
        if (part !in 0 until count) return
        val app = context.applicationContext as PolApp
        app.hub.smsResult(intent.getIntExtra("req", 0), part, count, delivery,
            resultCode.takeUnless { it == android.app.Activity.RESULT_OK })
    }
}
