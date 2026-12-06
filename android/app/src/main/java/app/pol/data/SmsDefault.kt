package app.pol.data

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.util.Log
import app.pol.PolApp
import app.pol.R
import app.pol.core.Sms
import app.pol.link.TestGuards
import app.pol.ui.SmsActivity

/**
 * Pol as the phone's SMS app (Stage 2): the pieces Android requires of the app holding the SMS role,
 * plus the role check/request and the incoming-text notification that becomes Pol's job with the role.
 *
 * Nothing here runs while another app holds the role: the system delivers SMS_DELIVER only to the
 * default app, and [SmsNotify] checks the role before posting. Declining the role therefore leaves
 * the 1.0.x behaviour exactly as it was — the Messages app stores and notifies, Pol reads and bridges.
 */
object SmsRole {
    /** Prefs keys for the last role request, kept so the problem report can show what happened. */
    const val PREF_ATTEMPT_AT = "sms_role_attempt_at"
    const val PREF_ATTEMPT_AVAILABLE = "sms_role_attempt_available"
    const val PREF_ATTEMPT_RESULT = "sms_role_attempt_result"

    /**
     * Whether Pol currently holds the default SMS role. RoleManager is asked first (Android 10+):
     * some phones' Telephony answer is broken — on the owner's Realme, getDefaultSmsPackage()
     * returns null even while Pol holds the role — so the legacy package check is only the
     * fallback for when RoleManager cannot answer, and the only check before Android 10.
     */
    fun isDefault(ctx: Context): Boolean =
        roleHeld(ctx) ?: (Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName)

    /** RoleManager's view: whether the SMS role exists on this phone (Android 10+); null before that or on error. */
    fun roleAvailable(ctx: Context): Boolean? =
        if (Build.VERSION.SDK_INT >= 29)
            runCatching { ctx.getSystemService(RoleManager::class.java).isRoleAvailable(RoleManager.ROLE_SMS) }.getOrNull()
        else null

    /** RoleManager's view: whether Pol holds the SMS role (Android 10+); null before that or on error. */
    fun roleHeld(ctx: Context): Boolean? =
        if (Build.VERSION.SDK_INT >= 29)
            runCatching { ctx.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS) }.getOrNull()
        else null

    /** The system's own ask: the role dialog from Android 10, the change-default screen before it. */
    fun requestIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= 29)
            ctx.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
        else Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
            .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, ctx.packageName)
}

/**
 * SMS_DELIVER: the system hands each incoming text to the default SMS app alone, and storing it is
 * that app's job. The rows are written to the Telephony provider — exactly where every other part of
 * Pol already reads them — so the observer/poll forwarding to the iPhone works unchanged, and the
 * text is in the phone's history even if the bridge is down when it arrives.
 */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val app = context.applicationContext as PolApp
        val pending = goAsync()
        Thread {
            try {
                store(app, intent)
            } catch (t: Throwable) {
                Log.w("Pol", "sms deliver failed: ${t.message}")
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun store(app: PolApp, intent: Intent) {
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return
        val sub = intent.getIntExtra("subscription", -1).takeIf { it >= 0 }
        // One intent carries one text; a long text arrives as several PDUs of the same message.
        val bySender = LinkedHashMap<String, MutableList<android.telephony.SmsMessage>>()
        for (m in messages) bySender.getOrPut(m.originatingAddress ?: "") { ArrayList() }.add(m)
        var stored = 0
        for ((addr, parts) in bySender) {
            val v = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, addr)
                put(Telephony.Sms.BODY, parts.joinToString("") { it.messageBody ?: "" })
                put(Telephony.Sms.DATE, parts.minOf { it.timestampMillis })
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                sub?.let { put(Telephony.Sms.SUBSCRIPTION_ID, it) }
            }
            if (app.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, v) != null) stored++
        }
        if (stored > 0) {
            Log.i("Pol", "sms deliver: stored $stored incoming text(s) as the default SMS app")
            // The provider observer fires too; the poll is id-based, so this only speeds things up.
            app.hub.pollSms()
        }
    }
}

/**
 * WAP_PUSH_DELIVER: the SMS role demands this receiver exists. MMS itself is out of scope (unused on
 * the owner's carriers): the push is logged and left unhandled — never silently stored as a text.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("Pol", "MMS push received; Pol does not handle MMS")
    }
}

/**
 * RESPOND_VIA_MESSAGE: the "answer with a text" the system offers during a call. Sends the quick text
 * through the same path as every other text (SmsRepo.send), then stops.
 */
class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val to = intent?.data?.schemeSpecificPart?.substringBefore('?')?.takeIf { it.isNotBlank() }
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (to != null && !text.isNullOrEmpty()) {
            val app = applicationContext as PolApp
            Thread { runCatching { app.sms.send(to, text, null, 0) } }.start()
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

/**
 * The backlog gate for [SmsNotify]: a text may raise a notification only when it is genuinely
 * new — it landed in the store after the baseline snapshot ([SmsNotify.armBaseline], taken when
 * the link service (re)starts and, lazily, the first time a text is considered after the SMS
 * role becomes Pol's) AND the sender's timestamp is close to now. Everything the bridge loads
 * or replays as history — the from-zero catch-up over a store of hundreds of old texts, a
 * watermark replay after the process was killed — fails at least one of the two checks and is
 * synced silently: no notification storm, no freeze, the texts still reach the inbox and the
 * iPhone. Pure, so the rule itself is unit-tested.
 */
object SmsNotifyGate {
    /** How close to "now" a text's own timestamp must be to count as new. */
    const val WINDOW_MS = 5 * 60_000L

    fun mayNotify(id: Long, dateMs: Long, baselineId: Long, nowMs: Long): Boolean =
        id > baselineId && dateMs >= nowMs - WINDOW_MS
}

/**
 * The incoming-text notification on this phone. While another app holds the SMS role, that app posts
 * it and Pol stays quiet; once Pol IS the messaging app nobody else will post it, so Pol does —
 * one notification per conversation, replaced by the next text in it, gone when tapped.
 */
object SmsNotify {
    private const val NOTIF_BASE = 7100
    private const val PREFS = "sms_notify"
    private const val KEY_BASELINE = "baseline_id"

    /**
     * Snapshot the store's newest id as the notify baseline: everything already in the store
     * at this moment is history and must never raise a notification (see [SmsNotifyGate]).
     * Called when the link service (re)starts, before the SMS observer is registered.
     */
    fun armBaseline(app: PolApp) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_BASELINE, app.sms.maxId()).commit()
    }

    fun incoming(app: PolApp, s: Sms) {
        if (s.box != 1) return   // inbox rows only — never for sent rows or drafts
        if (!SmsRole.isDefault(app)) return
        if (TestGuards.isTestNumber(s.addr)) return
        if (app.lists.isMuted(s.thread)) return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Backlog never notifies: a text counts as new only past the baseline snapshot and
        // with a timestamp close to now. The baseline is armed at service start; arm it here
        // too if it somehow is not (first run after the role became Pol's) — silently,
        // because whatever is already stored at that moment is by definition history.
        var baseline = prefs.getLong(KEY_BASELINE, -1)
        if (baseline < 0) {
            baseline = app.sms.maxId()
            prefs.edit().putLong(KEY_BASELINE, baseline).commit()
        }
        if (!SmsNotifyGate.mayNotify(s.id, s.date, baseline, System.currentTimeMillis())) return
        // At most once per message, ever: the per-thread notified watermark is committed to
        // disk BEFORE the notification is posted, so no replay path (process death, provider
        // re-scan) can ever show the same text again — the «ردش می‌کنم دوباره میاد» bug. A kill
        // between the commit and the post loses one alert; the text itself is in the inbox.
        if (s.id <= prefs.getLong("notified_${s.thread}", -1)) return
        val tracked = (prefs.getStringSet("threads", emptySet()) ?: emptySet()) + s.thread.toString()
        prefs.edit().putLong("notified_${s.thread}", s.id).putStringSet("threads", tracked).commit()
        val nm = app.getSystemService(NotificationManager::class.java)
        val open = Intent(app, SmsActivity::class.java)
            .putExtra(SmsActivity.EXTRA_THREAD, s.thread)
            .putExtra(SmsActivity.EXTRA_ADDR, s.addr)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(app, s.thread.toInt(), open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(NOTIF_BASE + (s.thread % 100_000).toInt(), Notification.Builder(app, PolApp.CH_SMS)
            .setSmallIcon(R.drawable.ic_pol)
            .setContentTitle(app.contacts.nameFor(s.addr) ?: s.addr)
            .setContentText(s.body.take(120))
            .setStyle(Notification.BigTextStyle().bigText(s.body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build())
    }

    /** Drop a conversation's notification once it has been read in Pol's inbox. */
    fun cancel(app: PolApp, thread: Long) {
        app.getSystemService(NotificationManager::class.java)
            .cancel(NOTIF_BASE + (thread % 100_000).toInt())
    }

    /**
     * Cancel the notification of every tracked conversation that no longer has an unread
     * incoming text — read on the iPhone (the read-sync marks the provider rows), read in
     * Pol's inbox, or deleted. Called from the hub's unread-mirror path, which runs a couple
     * of seconds after any provider change; the tracked set is persisted so this still works
     * across process restarts.
     *
     * The unread-thread set is the caller's, from the mirror's own single scan
     * (SmsRepo.unreadIndex): this used to re-scan the same unread rows twice more here —
     * a second id scan plus a 3,000-row query materialising whole messages — on every
     * provider change. The caller only invokes this after a successful scan, so the old
     * caution stands: provider unreadable → the mirror returns early → nothing is cancelled.
     */
    fun cancelRead(app: PolApp, unreadThreads: Set<Long>) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tracked = prefs.getStringSet("threads", emptySet()) ?: emptySet()
        if (tracked.isEmpty()) return
        val nm = app.getSystemService(NotificationManager::class.java)
        val gone = tracked.filter { it.toLongOrNull() !in unreadThreads }
        if (gone.isEmpty()) return
        for (t in gone) nm.cancel(NOTIF_BASE + ((t.toLongOrNull() ?: 0) % 100_000).toInt())
        prefs.edit().putStringSet("threads", tracked - gone.toSet()).apply()
    }
}
