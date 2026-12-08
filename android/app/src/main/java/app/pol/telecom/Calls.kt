package app.pol.telecom

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.util.Log
import app.pol.R
import app.pol.PolApp
import app.pol.core.CallInfo
import app.pol.core.OldAndroid
import app.pol.core.numberKey
import app.pol.ui.CallActivity
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Which call a client's end / reject means: its own id; else, for an id this process never knew (the app
 * restarted mid-call), the only call there is; never another call when the id belongs to a call that ended here.
 */
fun <C> chooseCall(cid: String, calls: Map<String, C>, ended: Set<String>): C? =
    calls[cid] ?: if (cid in ended) null else calls.values.singleOrNull()

/** A line this process has tracked, as [reattachCid] sees it: its id, number and SIM account, whether a
 *  call object is registered under it now, and when its last object was removed (0 while live). */
data class LineMark(val cid: String, val num: String, val accountId: String?, val live: Boolean, val removedAtMs: Long)

/** How long after a line's record vanished a re-discovered call on the same line is still that call. */
const val REATTACH_WINDOW_MS = 120_000L

/**
 * The id a (re)discovered call should carry, or null when it is a genuinely new call that keeps its
 * derived id. A telephony stack can lose a live call's record and re-create it a moment later with
 * fresh details (seen on the owner's Realme: the record came back with a new creation time, claiming
 * to be an incoming ringing call), so the derived id changes and every hang-up addressed to the first
 * id misses the still-running call. When the number and the SIM account match a line this process
 * already knows — still live under another object, this very id re-created after its removal, or lost
 * within [REATTACH_WINDOW_MS] — the call keeps the known line's id: the clients keep talking about the
 * same call, and it is announced as that call, never as a new one.
 */
fun reattachCid(derived: String, num: String, accountId: String?, lines: Collection<LineMark>, nowMs: Long): String? {
    if (num.isEmpty()) return null
    val same = lines.filter { it.num == num && it.accountId == accountId }
    // Still registered under another object: the line never went away, only its record was swapped.
    same.firstOrNull { it.live && it.cid != derived }?.let { return it.cid }
    // This very id, re-created after its record was removed: the same Telecom record, so the same call.
    same.firstOrNull { !it.live && it.cid == derived }?.let { return it.cid }
    // Lost a moment ago and already back, under fresh details (a new derived id): the most recently
    // lost matching line wins when several match.
    return same.filter { !it.live && it.removedAtMs > 0 && nowMs - it.removedAtMs <= REATTACH_WINDOW_MS }
        .maxByOrNull { it.removedAtMs }?.cid
}

/** Tracks live calls (from our InCallService) and executes call actions coming from the iPhone. */
object CallRegistry {
    const val TAG = "Pol"
    private val calls = ConcurrentHashMap<String, Call>()
    private val ids = ConcurrentHashMap<Call, String>()
    private val listeners = CopyOnWriteArrayList<(CallInfo) -> Unit>()
    @Volatile var service: PolInCallService? = null
    private val main = Handler(Looper.getMainLooper())
    lateinit var app: PolApp

    fun addListener(l: (CallInfo) -> Unit) { listeners.add(l) }

    /** The id a call record derives from its own details — its line, the moment Telecom created it
     *  and its SIM account. Pure: registers nothing. */
    private fun deriveCid(d: Call.Details): String {
        val raw = "${d.handle?.schemeSpecificPart.orEmpty()}|${d.creationTimeMillis}|${d.accountHandle?.id.orEmpty()}"
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(4).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    /** The id of a call, derived from the call itself (see [deriveCid]) — never from the Call object.
     *  When the in-call service re-delivers the same call as a new object after a rebind (the app was
     *  frozen, then restarted), the id comes out the same, so a hang-up the client sends for it still
     *  finds the call. A random id per object lost exactly those hang-ups, silently, and the call
     *  stayed live on this phone. A record the stack re-created with fresh details derives a different
     *  id; [added] reconciles those back to the line's known id (see [reattachCid]). */
    fun cidOf(c: Call): String = ids.getOrPut(c) { deriveCid(c.details).also { calls[it] = c } }

    private fun numOf(c: Call): String = c.details.handle?.schemeSpecificPart.orEmpty()

    /** A line this process has tracked: what a re-discovered call is reconciled against in [added]
     *  before anything about it is announced. Kept for [REATTACH_WINDOW_MS] after the removal. */
    private class KnownLine(val cid: String, val num: String, val accountId: String?) {
        @Volatile var removedAtMs: Long = 0
    }
    private val knownLines = ConcurrentHashMap<String, KnownLine>()

    private fun rememberLine(c: Call, cid: String) {
        knownLines[cid] = KnownLine(cid, numOf(c), c.details.accountHandle?.id)
        // Lines lost long ago can no longer be re-attached to; forget them.
        val cutoff = System.currentTimeMillis() - REATTACH_WINDOW_MS
        knownLines.values.removeIf { it.removedAtMs > 0 && it.removedAtMs < cutoff && !calls.containsKey(it.cid) }
    }

    /** Live calls only: a disconnected call whose removal callback never ran (the system froze the
     *  app at that moment) must not be resurrected into every snapshot the clients reconcile from. */
    fun list(): List<CallInfo> = calls.values
        .filter { it.stateCompat() != Call.STATE_DISCONNECTED && it.stateCompat() != Call.STATE_DISCONNECTING }
        .map(::info)

    /** Exactly this call (no "the only call" fallback), and only on Pol's own test line: what a test client may touch. */
    fun isTestCall(ctx: android.content.Context, cid: String): Boolean =
        calls[cid]?.details?.accountHandle == TestConnectionService.handle(ctx)

    fun active(): List<Call> = calls.values.toList()

    fun hasActiveCall() = calls.values.any { it.stateCompat() == Call.STATE_ACTIVE }

    /**
     * Audio is bridged while a call is active or on hold, and also while an outgoing call is dialing,
     * so the iPhone hears the network's ringback.
     */
    fun wantsAudio() = calls.values.any {
        when (it.stateCompat()) {
            Call.STATE_ACTIVE, Call.STATE_HOLDING -> true
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_PULLING_CALL -> it.isOutgoing()
            else -> false
        }
    }

    internal fun added(c: Call) {
        // The in-call service can re-deliver a call as a new object after a rebind. The old object for
        // the same line, already disconnected, is a zombie (its removal was lost, e.g. the app was
        // frozen then): retire it, so snapshots and the one-call fallback in chooseCall stay truthful.
        val uri = c.details.handle?.toString()
        calls.values.filter { old -> old !== c && old.stateCompat() == Call.STATE_DISCONNECTED &&
            old.details.handle?.toString() == uri && old.details.accountHandle == c.details.accountHandle }
            .forEach { removed(it) }
        // Reconcile before anything is announced: a call whose line this process already knows (its
        // Telecom record was lost and re-created, or swapped for a new object) keeps the line's id, so
        // the clients hear about the same call continuing — never a fresh "new incoming" announcement
        // for a call that was already up, and a hang-up addressed to the known id finds it.
        val derived = deriveCid(c.details)
        val marks = knownLines.values.map { LineMark(it.cid, it.num, it.accountId, calls.containsKey(it.cid), it.removedAtMs) }
        val attach = reattachCid(derived, numOf(c), c.details.accountHandle?.id, marks, System.currentTimeMillis())
        if (attach != null) {
            val prev = calls[attach]
            if (prev !== c) {
                // Hand the id over silently, like the same-id swap below: the old object (if any) is
                // unregistered without an "ended" — the call is not over — and its ids entry is gone,
                // so a late removal for it cannot evict this object or end the call.
                ids[c] = attach
                calls[attach] = c
                if (prev != null) {
                    prev.unregisterCallback(callback)
                    ids.remove(prev)
                    firstOutgoing.remove(prev)
                }
            }
            endedIds.remove(attach)
            knownLines[attach]?.removedAtMs = 0
            if (attach != derived) Log.i(TAG, "call $attach: its line came back as a new Telecom record (derived $derived); re-attached under the known id")
            c.registerCallback(callback)
            publish(c)
            return
        }
        val cid = cidOf(c)
        val prev = calls[cid]
        if (prev != null && prev !== c) {
            // The same call re-delivered as a new object (service rebind): hand the id over silently.
            // The old object is unregistered without an "ended" — the call is not over — and its ids
            // entry is gone, so a late removal for it cannot evict this object or end the call.
            prev.unregisterCallback(callback)
            ids.remove(prev)
            firstOutgoing.remove(prev)
        }
        rememberLine(c, cid)
        c.registerCallback(callback)
        publish(c)
    }

    internal fun removed(c: Call) {
        c.unregisterCallback(callback)
        // Calls never registered (blocked callers, other apps' VoIP calls) end without telling anyone.
        val cid = ids.remove(c) ?: run { firstOutgoing.remove(c); return }
        if (calls[cid] === c) calls.remove(cid)
        // The line stays known for a while: if its record was lost while the call is still up and the
        // stack re-creates it, added() re-attaches it to this id (see reattachCid).
        knownLines[cid]?.removedAtMs = System.currentTimeMillis()
        endedIds.add(cid)
        listeners.forEach { it(info(c, cid).copy(state = "ended")) }
        firstOutgoing.remove(c)
    }

    /** Before Android 10: whether each call is outgoing, fixed by the state it was first seen in (see [isOutgoing]). */
    private val firstOutgoing = ConcurrentHashMap<Call, Boolean>()
    internal fun firstSeenOutgoing(c: Call): Boolean = firstOutgoing.getOrPut(c) { OldAndroid.outgoingFromFirstState(c.stateCompat()) }

    /** Ids of calls that ended in this process: a late end / reject for one of them must not hit another call. */
    private val endedIds = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish(call)
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish(call)
    }

    private fun publish(c: Call) {
        val i = info(c)
        listeners.forEach { it(i) }
    }

    fun stateName(s: Int) = when (s) {
        Call.STATE_RINGING -> "ringing"
        Call.STATE_DIALING, Call.STATE_PULLING_CALL -> "dialing"
        Call.STATE_ACTIVE -> "active"
        Call.STATE_HOLDING -> "holding"
        Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> "ended"
        else -> "connecting"
    }

    fun info(c: Call, cid: String = cidOf(c)): CallInfo {
        val d = c.details
        val num = d.handle?.schemeSpecificPart ?: ""
        // No contacts query here: this runs on the ring path. The iPhone resolves names from its synced contacts.
        val name = (if (Build.VERSION.SDK_INT >= 30) d.contactDisplayName else null)?.takeIf { it.isNotBlank() } ?: d.callerDisplayName?.takeIf { it.isNotBlank() }
        val dir = if (c.isOutgoing()) "out" else "in"
        return CallInfo(cid, num, name, stateName(c.stateCompat()), dir, app.sims.subFor(d.accountHandle),
            d.connectTimeMillis.takeIf { it > 0 }, d.disconnectCause?.reason?.takeIf { it.isNotBlank() },
            d.can(Call.Details.CAPABILITY_HOLD))
    }

    fun answer(cid: String) = calls[cid]?.answer(VideoProfile.STATE_AUDIO_ONLY) != null
    /** The call for an id from a client; if the id is unknown (e.g. the Android phone app restarted) but only one call exists, that one. */
    private fun callFor(cid: String): Call? {
        // Retire zombies first: a disconnected call whose removal was lost (the app was frozen at
        // that moment) must not block the one-call fallback below — the client asking does not know
        // its id, and with the zombie counted there are "two" calls, so nothing would be ended.
        calls.values.filter { it.stateCompat() == Call.STATE_DISCONNECTED }.forEach { removed(it) }
        val chosen = chooseCall(cid, calls, endedIds)
        if (chosen != null) {
            if (calls[cid] == null) Log.w(TAG, "call $cid unknown, using the only call")
            return chosen
        }
        // The id belongs to a call that ended here, so chooseCall will not fall back — a late end
        // must never hit a different call. But when the only live call is on the SAME line (same
        // number), it is that call: its record was the one that was lost and re-created, under an id
        // the re-attach in added() could not match (its details came back in another form). The
        // client's end means this call; a live call on any other line is never touched.
        val line = knownLines[cid] ?: return null
        val only = calls.values.singleOrNull() ?: return null
        val key = numberKey(line.num)
        if (key.isEmpty() || numberKey(numOf(only)) != key) return null
        Log.w(TAG, "call $cid ended here, but the only live call is on the same line; ending it")
        return only
    }

    /** Reject a ringing call; a call that is no longer ringing is ended instead (the client's view was late). */
    fun reject(cid: String): Boolean {
        val c = callFor(cid) ?: return false
        if (c.stateCompat() == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
        return true
    }

    /** End a call; a call still ringing is rejected (disconnect would only silence it on some builds). */
    fun end(cid: String): Boolean {
        val c = callFor(cid) ?: return false
        if (c.stateCompat() == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
        Log.i(TAG, "end requested for $cid (${stateName(c.stateCompat())})")
        return true
    }
    fun hold(cid: String, on: Boolean) = calls[cid]?.let { if (on) it.hold() else it.unhold() } != null

    fun dtmf(cid: String, digit: Char): Boolean {
        val c = calls[cid] ?: calls.values.firstOrNull { it.stateCompat() == Call.STATE_ACTIVE } ?: return false
        if (digit !in "0123456789*#") return false
        c.playDtmfTone(digit)
        main.postDelayed({ c.stopDtmfTone() }, 180)
        return true
    }

    fun mute(on: Boolean) = service?.setMuted(on) != null
    fun isMuted(): Boolean = service?.callAudioState?.isMuted == true

    fun speaker(on: Boolean) =
        service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE) != null

    /**
     * Places a real cellular call. [dryRun] validates without dialing.
     *
     * `placeCall` returns void and can fail without throwing: on this phone (2026-12-08) the hub
     * accepted three dials, `placeCall` threw nothing, and no call ever appeared — the iPhone rang
     * pointlessly for 30 s while the hub believed the dial had succeeded. So placing is not done
     * until a call is seen: `TelecomManager.callState` (independent of our InCallService binding,
     * which can lag a cold start by seconds) and this registry are polled briefly, and when the
     * first attempt leaves the phone idle the dial is tried once more without an explicit account
     * — an account handle this Telecom build will not use is the likeliest silent drop, and the
     * retry only runs when no call exists, so it can never double-dial. Returns null on success,
     * else a short reason (never the number).
     */
    @SuppressLint("MissingPermission")
    fun dial(ctx: Context, number: String, sub: Int?, dryRun: Boolean = false): String? {
        val clean = number.filter { it.isDigit() || it in "+*#," }
        // The error rides back in CALL_DIALED and the iPhone shows it after «تماس ناموفق», so
        // hub-made errors are Persian; a placeCall exception keeps its own (diagnostic) text.
        if (clean.isEmpty()) return "شماره‌ای نیست"
        val tm = ctx.getSystemService(TelecomManager::class.java)
        if (dryRun) return null
        val account = runCatching { app.sims.accountFor(sub) }.getOrNull()
        val before = runCatching { tm.callState }.getOrDefault(TelecomManager.CALL_STATE_IDLE)
        val first = placeOnce(tm, clean, account)
        if (first == null) {
            if (materialized(tm)) return null
            Log.w(TAG, "dial: placeCall returned but no call appeared (sub=$sub account=${account != null} callState=$before); retrying without an account")
        } else {
            Log.w(TAG, "dial: placeCall threw ($first); retrying without an account")
        }
        val second = placeOnce(tm, clean, null)
        if (second == null && materialized(tm)) {
            Log.i(TAG, "dial: retry without an account placed the call (the explicit account was dropped)")
            return null
        }
        val err = second ?: "تماس شروع نشد"
        Log.w(TAG, "dial failed: $err (sub=$sub account=${account != null} callState=$before)")
        return err
    }

    /** One `placeCall`: the number with the given account (or none), catching what Telecom throws. */
    @SuppressLint("MissingPermission")
    private fun placeOnce(tm: TelecomManager, clean: String, account: android.telecom.PhoneAccountHandle?): String? {
        val extras = Bundle()
        account?.let { extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        return try {
            tm.placeCall(Uri.fromParts("tel", clean, null), extras)
            null
        } catch (t: Throwable) {
            t.message ?: t.javaClass.simpleName
        }
    }

    /** True once a call exists: our registry saw it, or Telecom's own state says the phone is in a call.
     *  Waits briefly — the InCallService bind after a cold start lags the call itself. */
    @SuppressLint("MissingPermission")
    private fun materialized(tm: TelecomManager): Boolean {
        repeat(10) {
            if (active().isNotEmpty()) return true
            if (runCatching { tm.callState }.getOrDefault(TelecomManager.CALL_STATE_IDLE) != TelecomManager.CALL_STATE_IDLE) return true
            Thread.sleep(250)
        }
        return active().isNotEmpty() ||
            runCatching { tm.callState }.getOrDefault(TelecomManager.CALL_STATE_IDLE) != TelecomManager.CALL_STATE_IDLE
    }
}

/** Default-dialer in-call service: owns call control and the (minimal) on-device call screen. */
class PolInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        CallRegistry.service = this
    }

    override fun onDestroy() {
        if (CallRegistry.service === this) CallRegistry.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        val d = call.details
        if (d.hasProperty(Call.Details.PROPERTY_SELF_MANAGED) && d.accountHandle?.componentName?.packageName != packageName) {
            return // another app's VoIP call; it has its own UI
        }
        // Last line of defence for blocked callers (screening normally stops them first): no ring, no forwarding.
        if (call.stateCompat() in setOf(Call.STATE_NEW, Call.STATE_RINGING) && !call.isOutgoing() &&
            runCatching { (application as PolApp).lists.isBlocked(d.handle?.schemeSpecificPart ?: "") }.getOrDefault(false)) {
            Log.i(CallRegistry.TAG, "blocked caller: rejected without ringing")
            call.reject(false, null)
            return
        }
        Log.i(CallRegistry.TAG, "call added state=${CallRegistry.stateName(call.stateCompat())} (${call.stateCompat()}) out=${call.isOutgoing()} handle=${d.handle != null}")
        CallRegistry.added(call)
        call.registerCallback(uiCallback)
        showCallUi(call)
    }

    private val uiCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_DISCONNECTED) return
            showCallUi(call)
        }
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(uiCallback)
        CallRegistry.removed(call)
        if (CallRegistry.active().isEmpty()) getSystemService(NotificationManager::class.java).cancel(NOTIF_CALL)
    }

    private fun showCallUi(call: Call) {
        val info = CallRegistry.info(call)
        val open = PendingIntent.getActivity(this, 1, Intent(this, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        // The pop-up: the same screen, marked as opened by itself so it closes again once the call is bridged and the
        // owner chose not to see it. The ongoing call notification (with its buttons) stays either way.
        val popup = PendingIntent.getActivity(this, 5, Intent(this, CallActivity::class.java).putExtra("auto", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val showScreen = runCatching { (application as PolApp).hub.showsCallScreen() }.getOrDefault(true)
        val who = info.name ?: info.num.ifEmpty { getString(R.string.unknown_caller) }
        val b = Notification.Builder(this, PolApp.CH_CALLS)
            .setSmallIcon(R.drawable.ic_pol)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
        if (showScreen) b.setFullScreenIntent(popup, true)
        if (Build.VERSION.SDK_INT >= 31) {
            val person = Person.Builder().setName(who).setImportant(true).build()
            b.setStyle(if (info.state == "ringing") {
                Notification.CallStyle.forIncomingCall(person, action("decline", info.cid, 2), action("answer", info.cid, 3))
            } else {
                Notification.CallStyle.forOngoingCall(person, action("end", info.cid, 4))
            })
        } else {
            // Android 8-11 have no CallStyle: a plain call notification with the same buttons.
            b.setContentTitle(who).setContentText(getString(if (info.state == "ringing") R.string.call_incoming else R.string.call_ongoing))
            val acts = if (info.state == "ringing") listOf("decline" to 2, "answer" to 3) else listOf("end" to 4)
            for ((a, code) in acts) {
                val label = getString(when (a) { "decline" -> R.string.call_decline; "answer" -> R.string.call_answer; else -> R.string.call_end })
                b.addAction(Notification.Action.Builder(null, label, action(a, info.cid, code)).build())
            }
        }
        val n = b.build()
        getSystemService(NotificationManager::class.java).notify(NOTIF_CALL, n)
    }

    private fun action(a: String, cid: String, code: Int) = PendingIntent.getActivity(this, code,
        Intent(this, CallActivity::class.java).putExtra("action", a).putExtra("cid", cid)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object { const val NOTIF_CALL = 20 }
}

/** Whether the call is outgoing: `Call.Details.getCallDirection` from Android 10; before, the state it was first seen in. */
fun Call.isOutgoing(): Boolean =
    if (Build.VERSION.SDK_INT >= 29) details.callDirection == Call.Details.DIRECTION_OUTGOING else CallRegistry.firstSeenOutgoing(this)

/** The call's state: `Call.Details.getState` only exists from Android 12, `Call.getState` is deprecated there. */
fun Call.stateCompat(): Int =
    if (Build.VERSION.SDK_INT >= 31) details.state else @Suppress("DEPRECATION") state
