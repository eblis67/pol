package app.pol.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import app.pol.CrashTrap
import app.pol.PolApp
import app.pol.R
import app.pol.core.Feature
import app.pol.data.SimLabels
import app.pol.ext.FilesFeature
import app.pol.ext.UpdateChecker
import app.pol.ext.digestPicked
import app.pol.helper.AudioMethods
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject

/**
 * The control panel on its own screen (1.4.11), like the iPhone's panel: every feature switch
 * lives here — Demo first, each with the settings surface its feature already had — and the home
 * screen keeps only the link status and the core cards (messages, calls, contacts). Nothing about
 * the features themselves changed: same ids, same defaults (off), same remembered choices, same
 * sync — this screen is where the switches were always drawn, moved out of the home screen.
 */
class ControlPanelActivity : Activity() {
    private lateinit var app: PolApp
    private lateinit var root: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private val listener: () -> Unit = { main.post { render() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(24), dp(16), dp(24)) }
        setContentView(ScrollView(this).apply { addView(root); setBackgroundColor(color(R.color.background)) })
        fitSystemBars(root)
    }

    override fun onResume() {
        super.onResume()
        app.hub.addListener(listener)
        render()
        tick()
    }

    override fun onPause() {
        app.hub.removeListener(listener)
        main.removeCallbacksAndMessages(null)
        super.onPause()
    }

    private var tickCount = 0

    private fun tick() {
        main.postDelayed({
            tickCount++
            // While Share VPN is on, re-render every ~15 s so its auto-off countdown stays honest.
            // The link health card re-renders on the same rhythm, so its ages stay honest too.
            if ((app.hub.share.sharing && tickCount % 15 == 0) ||
                (app.hub.features.isOn(Feature.LINK_HEALTH) && tickCount % 15 == 0)) render()
            tick()
        }, 1000)
    }

    /** Every screen rebuild goes through here: a failure is recorded (CrashTrap) and a minimal
     *  note is shown instead of the app dying, like the home screen's render guard. */
    private fun render() {
        try { renderAll() }
        catch (t: Throwable) {
            CrashTrap.record("controlPanel.render", t)
            try {
                root.removeAllViews()
                root.addView(label(getString(R.string.render_failed, t.javaClass.simpleName, t.message ?: ""), R.color.bad, 14f))
            } catch (_: Throwable) {}
        }
    }

    private fun renderAll() {
        root.removeAllViews()
        root.addView(TextView(this).apply {
            text = getString(R.string.section_panel); textSize = 24f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
            setPadding(dp(4), 0, 0, dp(8))
        })

        // Control panel (protocol §5.4): every extra feature is off until switched on here or from a
        // client; a switch flipped anywhere applies on every phone.
        root.addView(label(getString(R.string.panel_note), R.color.muted, 13f))
        for (id in Feature.ALL.filter { it in Feature.AVAILABLE }) {
            root.addView(Switch(this).apply {
                text = getString(when (id) {
                    Feature.INTERNET -> R.string.feature_internet
                    Feature.USSD -> R.string.feature_ussd
                    Feature.LOCATE -> R.string.feature_locate
                    Feature.FILES -> R.string.feature_files
                    Feature.DEMO -> R.string.feature_demo
                    Feature.LIVE_ACTIVITY -> R.string.feature_live
                    Feature.CALL_AUDIO -> R.string.feature_audio
                    Feature.OTP_COPY -> R.string.feature_otp
                    Feature.SIM_LABELS -> R.string.feature_simlabels
                    Feature.LINK_HEALTH -> R.string.feature_linkhealth
                    Feature.RENEWAL -> R.string.feature_renewal
                    Feature.BATTERY_ALERTS -> R.string.feature_battery
                    Feature.NIGHT_RULE -> R.string.feature_night
                    Feature.SIM_RINGTONES -> R.string.feature_ringtones
                    Feature.QUICK_REPLIES -> R.string.feature_quickreplies
                    Feature.UPDATE_CHECK -> R.string.feature_updatecheck
                    else -> R.string.feature_ringer
                })
                textSize = 16f; setTextColor(color(R.color.text))
                setPadding(0, dp(6), 0, dp(6))
                isChecked = app.hub.features.isOn(id)
                setOnCheckedChangeListener { _, on -> Thread { app.hub.setFeature(id, on) }.start() }
            })
            // The combined locate switch (1.4.6): while it is on, its two parts are chosen right
            // here under it — the same choices its settings page offers on the iPhone.
            if (id == Feature.LOCATE && app.hub.features.isOn(Feature.LOCATE)) {
                for (sub in listOf(Feature.FIND, Feature.FAR_AWAY_ALERT)) {
                    root.addView(Switch(this).apply {
                        text = getString(if (sub == Feature.FIND) R.string.feature_find else R.string.feature_faraway)
                        textSize = 15f; setTextColor(color(R.color.text))
                        setPaddingRelative(dp(28), dp(6), 0, dp(6))
                        isChecked = app.hub.features.isOn(sub)
                        setOnCheckedChangeListener { _, on -> Thread { app.hub.setFeature(sub, on) }.start() }
                    })
                }
            }
        }

        // Each feature's own surface, in panel order, shown only while its switch is on — the
        // same cards the home screen used to grow below the panel.
        if (app.hub.features.isOn(Feature.INTERNET)) renderShare()
        if (app.hub.features.isOn(Feature.FILES)) renderFiles()
        if (app.hub.features.isOn(Feature.CALL_AUDIO) && app.hub.helper.audioLevel() != "unavailable") renderCallAudioMethods()
        if (app.hub.features.isOn(Feature.SIM_LABELS)) renderSimLabels()
        if (app.hub.features.isOn(Feature.LINK_HEALTH)) renderLinkHealth()
        if (app.hub.features.isOn(Feature.UPDATE_CHECK)) renderUpdateCheck()

        // This app's own version, quietly at the very bottom of the panel.
        val appVersion = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"
        root.addView(label("Pol $appVersion", R.color.muted, 12f).apply { textAlignment = View.TEXT_ALIGNMENT_CENTER })
    }

    /** Link health (panel feature): the honest link state, the last-heard age and today's drops. */
    private fun renderLinkHealth() {
        val h = app.hub.linkHealth()
        val health = card(getString(R.string.section_linkhealth))
        val state = h.optString("state")
        health.addView(label(when (state) {
            "connected" -> getString(R.string.state_connected) + (app.hub.conn?.transport?.label?.let { " · $it" } ?: "")
            "checking" -> getString(R.string.state_checking)
            else -> getString(R.string.state_waiting)
        }, when (state) { "connected" -> R.color.ok; "checking" -> R.color.warn; else -> R.color.muted }, 16f))
        val heard = h.optLong("lastHeardSec", -1)
        health.addView(label(getString(R.string.health_heard, when {
            heard < 0 -> getString(R.string.health_no_session)
            heard < 5 -> getString(R.string.health_now)
            else -> getString(R.string.health_sec_ago, heard)
        }), R.color.muted, 13f))
        health.addView(label(getString(R.string.health_drops, h.optInt("dropsToday")), R.color.muted, 13f))
        val lastDrop = h.optLong("lastDropMs", 0)
        health.addView(label(getString(R.string.health_last_drop,
            if (lastDrop > 0) java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(lastDrop))
            else getString(R.string.health_never)), R.color.muted, 13f))
    }

    /** Update check (panel feature): what the last check found, and a button to check again. */
    private fun renderUpdateCheck() {
        val upd = card(getString(R.string.section_updatecheck))
        val own = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"
        val offer = UpdateChecker.available(app, own)
        val s = UpdateChecker.state(app)
        when {
            UpdateChecker.isRunning ->
                upd.addView(label(getString(R.string.update_checking), R.color.muted, 14f))
            offer != null -> {
                upd.addView(label(getString(R.string.update_available, offer.first), R.color.ok, 15f))
                if (offer.second != null) upd.addView(button(getString(R.string.update_open), secondary = true) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(offer.second)))
                })
            }
            s.outcome == UpdateChecker.OUTCOME_CURRENT ->
                upd.addView(label(getString(R.string.update_current), R.color.muted, 14f))
            s.outcome == UpdateChecker.OUTCOME_FAILED && s.manual ->
                upd.addView(label(getString(R.string.update_failed), R.color.warn, 14f))
        }
        upd.addView(label(getString(R.string.update_note), R.color.muted, 13f))
        upd.addView(button(getString(R.string.update_check_now)) {
            UpdateChecker.manual(app) { render() }
            render()
        })
    }

    /** SIM names (panel feature): one row per SIM with the name the paired phones will show for it. */
    private fun renderSimLabels() {
        val labels = card(getString(R.string.section_simlabels))
        labels.addView(label(getString(R.string.simlabels_hint), R.color.muted, 13f))
        val sims = app.sims.sims()
        if (sims.isEmpty()) {
            labels.addView(label(getString(R.string.simlabels_none), R.color.muted, 13f))
            return
        }
        for (sim in sims) {
            val slot = sim.optInt("slot")
            val current = sim.optString("label").takeIf { it.isNotBlank() }
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            r.addView(label(getString(R.string.sim_label_row, slot + 1, sim.optString("name"),
                current ?: getString(R.string.sim_label_none)), R.color.text, 15f)
                .apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            r.addView(button(getString(R.string.action_edit), secondary = true) { editSimLabel(slot, current) })
            labels.addView(r)
        }
    }

    private fun editSimLabel(slot: Int, current: String?) {
        val input = EditText(this).apply {
            setText(current ?: "")
            setSingleLine(true)
            hint = getString(R.string.sim_label_hint)
        }
        AlertDialog.Builder(this).setTitle(getString(R.string.sim_label_title, slot + 1)).setView(input)
            .setPositiveButton(R.string.action_save) { _, _ ->
                SimLabels.set(this, slot, input.text.toString())
                Thread { app.hub.pushStatus() }.start()
                render()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /**
     * Share VPN setup (`ShareProxy`): while sharing is on, this card is the surface iTell shows as a QR code —
     * the iPhone joins the hotspot and scans it. Everything shown is the same state clients get in `net.state`
     * (`Hub.share.json()`), read straight from the hub.
     */
    private fun renderShare() {
        val share = card(getString(R.string.section_share))
        val hub = app.hub
        if (!hub.share.sharing) {
            share.addView(label(getString(R.string.share_off), R.color.muted, 13f))
            return
        }
        val proxy = hub.share.json()
        val addrs = proxy.optJSONArray("addrs")
        var addr: JSONObject? = null
        if (addrs != null) for (i in 0 until addrs.length()) {
            val a = addrs.getJSONObject(i)
            if (addr == null) addr = a
            if (a.optString("kind") == "hotspot") { addr = a; break }
        }
        val chosen = addr
        if (chosen == null) {
            share.addView(label(getString(R.string.share_on_no_addr), R.color.muted, 13f))
        } else {
            share.addView(label(getString(R.string.share_qr_hint), R.color.text, 13f))
            share.addView(ImageView(this).apply {
                setImageBitmap(qrImage(chosen.optString("qr"))); adjustViewBounds = true
                layoutParams = LinearLayout.LayoutParams(dp(260), dp(260)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) }
            })
            share.addView(label(getString(R.string.share_pac_label), R.color.muted, 13f))
            share.addView(label(chosen.optString("pac"), R.color.text, 13f).apply { setTextIsSelectable(true) })
            share.addView(label(getString(R.string.share_telegram_label), R.color.muted, 13f))
            share.addView(label(chosen.optString("tg"), R.color.text, 13f).apply { setTextIsSelectable(true) })
        }
        val bypassN = proxy.optJSONArray("bypass")?.length() ?: 0
        if (bypassN > 0) share.addView(label(getString(R.string.share_bypass_n, bypassN), R.color.muted, 13f))
        val offIn = hub.shareOffIn()
        share.addView(label(if (offIn != null) getString(R.string.share_autooff_in, (offIn + 59) / 60)
            else getString(R.string.share_autooff_note), R.color.muted, 13f))
    }

    /**
     * File transfer (`x.tether.files`): pick and send, answer an incoming offer, watch progress, see what
     * arrived. All state lives in [app.pol.ext.FilesFeature]; this only draws it and starts the picker.
     */
    private fun renderFiles() {
        val f = app.hub.filesFeature
        val files = card(getString(R.string.section_files))
        val session = f.session()
        when {
            f.pending != null -> {
                val p = f.pending!!
                files.addView(label(getString(R.string.files_offer_from, p.peer), R.color.text, 16f))
                for (e in p.entries.take(6)) files.addView(label("${e.name} · ${fmtSize(e.size)}", R.color.muted, 13f))
                if (p.entries.size > 6) files.addView(label(getString(R.string.files_and_more, p.entries.size - 6), R.color.muted, 13f))
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                r.addView(button(getString(R.string.files_accept)) { f.acceptPending() })
                r.addView(button(getString(R.string.files_decline), secondary = true) { f.declinePending() })
                files.addView(r)
            }
            f.active != null -> {
                val a = f.active!!
                files.addView(label(getString(if (a.sending) R.string.files_sending else R.string.files_receiving, a.names.firstOrNull() ?: ""),
                    R.color.text, 16f))
                val pct = if (a.total > 0) (a.done * 100 / a.total).toInt() else 0
                files.addView(label(getString(R.string.files_progress, fmtSize(a.done), fmtSize(a.total), pct), R.color.muted, 13f))
                files.addView(button(getString(R.string.files_cancel), secondary = true) { f.cancelActive() })
            }
            session == null -> files.addView(label(
                getString(if (app.hub.conn?.isUp == true) R.string.files_not_supported else R.string.files_need_link), R.color.muted, 13f))
            else -> {
                files.addView(button(getString(R.string.files_send)) { pickFiles() })
                files.addView(label(getString(R.string.files_same_wifi), R.color.muted, 13f))
            }
        }
        f.note?.let { n ->
            files.addView(label(when (n) {
                FilesFeature.Note.SENT -> getString(R.string.files_note_sent)
                FilesFeature.Note.RECEIVED -> getString(R.string.files_note_received)
                FilesFeature.Note.DECLINED -> getString(R.string.files_note_declined)
                FilesFeature.Note.CANCELLED -> getString(R.string.files_note_cancelled)
                FilesFeature.Note.NO_NETWORK -> getString(R.string.files_no_network)
                FilesFeature.Note.ERROR -> getString(R.string.files_note_error) +
                    (f.noteDetail?.let { " ($it)" } ?: "")
            }, if (n == FilesFeature.Note.ERROR) R.color.warn else R.color.muted, 13f))
        }
        val received = f.receivedFiles()
        if (received.isNotEmpty() && f.pending == null) {
            files.addView(label(getString(R.string.files_received_title), R.color.text, 16f))
            for (file in received.take(5)) files.addView(label("${file.name} · ${fmtSize(file.length())}", R.color.muted, 13f))
        }
    }

    private fun pickFiles() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(intent, REQ_PICK_FILES)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK_FILES || resultCode != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(uris::add) }
        if (uris.isEmpty()) data.data?.let(uris::add)
        if (uris.isEmpty()) return
        for (uri in uris) runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        Toast.makeText(this, R.string.files_preparing, Toast.LENGTH_SHORT).show()
        Thread {
            val picked = digestPicked(contentResolver, uris)
            main.post {
                if (picked.isEmpty() || !app.hub.filesFeature.sendPicked(picked))
                    Toast.makeText(this, R.string.files_note_error, Toast.LENGTH_SHORT).show()
                render()
            }
        }.start()
    }

    private fun fmtSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    }

    /** Call-audio methods (docs/CALL-AUDIO.md): the user's pick per direction and the speaker/microphone
     *  fallback — the same choices the iPhone's panel offers for this feature (audio.set), remembered
     *  per phone model. Part of the callAudio panel feature: not shown at all while it is off. */
    private fun renderCallAudioMethods() {
        val audio = card(getString(R.string.section_audio))
        val ms = app.hub.audio.methodState()
        val fallback = app.hub.audio.fallbackOn()
        val sdk = android.os.Build.VERSION.SDK_INT
        fun methodRow(group: RadioGroup, text: String, checked: Boolean, onClick: () -> Unit) {
            group.addView(RadioButton(this).apply {
                id = View.generateViewId(); this.text = text; textSize = 15f; setTextColor(color(R.color.text))
                isChecked = checked
                setOnClickListener { Thread { onClick(); app.hub.pushStatus() }.start() }
            })
        }
        audio.addView(label(getString(R.string.method_title), R.color.text, 16f))
        audio.addView(label(getString(R.string.method_inject_title), R.color.muted, 13f))
        val injGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL; setPadding(0, dp(2), 0, dp(2)) }
        methodRow(injGroup, getString(R.string.method_choice_auto), !fallback && ms.manualInject == null) {
            app.hub.audio.setFallback(false); app.hub.audio.setManual(AudioMethods.Dir.INJECT, null)
        }
        for (m in AudioMethods.injectLadder(sdk)) methodRow(injGroup, m.id, !fallback && ms.manualInject == m.id) {
            app.hub.audio.setFallback(false); app.hub.audio.setManual(AudioMethods.Dir.INJECT, m.id)
        }
        methodRow(injGroup, getString(R.string.method_choice_phone), fallback) { app.hub.audio.setFallback(true) }
        audio.addView(injGroup)
        audio.addView(label(getString(R.string.method_capture_title), R.color.muted, 13f))
        val capGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL; setPadding(0, dp(2), 0, dp(2)) }
        methodRow(capGroup, getString(R.string.method_choice_auto), ms.manualCapture == null) {
            app.hub.audio.setManual(AudioMethods.Dir.CAPTURE, null)
        }
        for (m in AudioMethods.captureLadder(sdk)) methodRow(capGroup, m.id, ms.manualCapture == m.id) {
            app.hub.audio.setManual(AudioMethods.Dir.CAPTURE, m.id)
        }
        audio.addView(capGroup)
        audio.addView(label(getString(if (fallback) R.string.method_fallback_note else R.string.method_auto_note), R.color.muted, 13f))
    }

    /** A QR code bitmap for any payload (the Share VPN setup link). */
    private fun qrImage(payload: String): Bitmap {
        val size = 720
        val m = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.MARGIN to 1))
        val px = IntArray(size * size) { if (m[it % size, it / size]) Color.BLACK else Color.WHITE }   // theme: ok, a QR code must be black on white
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    // ------------------------------------------------------------------ tiny view helpers

    companion object {
        const val REQ_PICK_FILES = 7
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun color(id: Int) = getColor(id)

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(24).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        }
        c.addView(label(title.uppercase(), R.color.accent, 12f).apply { setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.08f })
        root.addView(c)
        return c
    }

    private fun label(t: String, colorId: Int, size: Float = 15f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color(colorId)); setPadding(0, dp(4), 0, dp(4))
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    private fun button(t: String, secondary: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false
        setTextColor(if (secondary) color(R.color.accent) else color(R.color.background))
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            if (secondary) setStroke(dp(1), color(R.color.accent)) else setColor(color(R.color.accent))
        }
        layoutParams = LinearLayout.LayoutParams(-2, dp(42)).apply { topMargin = dp(8); marginEnd = dp(8) }
        setPadding(dp(18), 0, dp(18), 0)
        setOnClickListener { onClick() }
    }
}
