package app.pol.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import app.pol.PolApp
import app.pol.R
import app.pol.core.numberKey
import app.pol.data.SmsInbox
import app.pol.telecom.CallRegistry

/**
 * What a tap on a number does on Pol's own screens (Recents, Contacts): call it or text it.
 * Calling goes through the hub's dial path ([CallRegistry.dial]); on a two-SIM phone the owner
 * picks the SIM first — named the way the SIM-labels feature names them, starting from the
 * phone's voice-default SIM, the same resolution the dial path falls back to. Texting opens the
 * number's conversation in the inbox, or the composer prefilled when there is none yet.
 */
object NumberActions {
    private val main = Handler(Looper.getMainLooper())

    /** The two actions, as a small system dialog over the screen the tap came from. */
    fun show(activity: Activity, number: String) {
        if (number.isBlank()) return
        AlertDialog.Builder(activity)
            .setItems(arrayOf(activity.getString(R.string.action_call), activity.getString(R.string.action_sms))) { _, which ->
                if (which == 0) call(activity, number) else openSms(activity, number)
            }
            .show()
    }

    fun call(activity: Activity, number: String) {
        val app = activity.application as PolApp
        Thread {
            val sims = runCatching { app.sims.sims() }.getOrDefault(emptyList())
            main.post {
                if (activity.isFinishing) return@post
                if (sims.size < 2) {
                    dial(activity, number, null)
                    return@post
                }
                val subs = sims.map { it.optInt("sub") }
                val fallback = runCatching { app.sims.resolveSub(null, forSms = false) }.getOrNull()
                var chosen: Int? = fallback ?: subs.firstOrNull()
                val names = sims.map { s ->
                    s.optString("label").takeIf { it.isNotBlank() } ?: s.optString("name")
                }
                AlertDialog.Builder(activity)
                    .setTitle(R.string.call_choose_sim)
                    .setSingleChoiceItems(names.toTypedArray(),
                        subs.indexOf(chosen).coerceAtLeast(0)) { _, which -> chosen = subs[which] }
                    .setPositiveButton(R.string.dial) { _, _ -> dial(activity, number, chosen) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }.start()
    }

    private fun dial(activity: Activity, number: String, sub: Int?) {
        // Off the main thread: dialling now verifies the call materialised (up to a few seconds
        // of polling) before reporting success, and must never freeze this screen.
        Thread {
            val err = CallRegistry.dial(activity, number, sub)
            if (err != null) main.post {
                if (!activity.isFinishing) Toast.makeText(activity, R.string.call_failed, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    fun openSms(activity: Activity, number: String) {
        val app = activity.application as PolApp
        Thread {
            val key = numberKey(number)
            val thread = if (key.isEmpty()) null else runCatching { SmsInbox(app.sms).threads() }
                .getOrDefault(emptyList())
                .firstOrNull { numberKey(it.addr) == key }
            main.post {
                if (activity.isFinishing) return@post
                if (thread != null) {
                    activity.startActivity(Intent(activity, SmsActivity::class.java)
                        .putExtra(SmsActivity.EXTRA_THREAD, thread.thread)
                        .putExtra(SmsActivity.EXTRA_ADDR, thread.addr))
                } else {
                    activity.startActivity(Intent(activity, SmsActivity::class.java)
                        .putExtra(SmsActivity.EXTRA_COMPOSE, true)
                        .putExtra(SmsActivity.EXTRA_TO, number))
                }
            }
        }.start()
    }
}
