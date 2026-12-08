package app.pol.ui

import android.app.Activity
import app.pol.core.Feature
import app.pol.ext.UpdateChecker
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.pol.R
import app.pol.CrashTrap
import app.pol.PolApp
import app.pol.adb.Adb
import app.pol.adb.ConnectOrder
import app.pol.core.PairingCode
import app.pol.data.SmsRole
import app.pol.helper.CallAudio
import app.pol.helper.LocalMutes
import app.pol.helper.MicPath
import app.pol.link.Hub
import app.pol.link.LinkLog
import app.pol.link.LinkService
import app.pol.report.PhoneReport
import app.pol.report.ReportUi
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

class MainActivity : Activity() {
    private lateinit var app: PolApp
    private lateinit var root: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private var qrUntil = 0L
    private var qrBitmap: Bitmap? = null
    private var qrLegacy = false
    private var wizardOpen = false
    /** What the last «شروع» tap on the audio helper answered: the button used to swallow it
     *  and show nothing at all (2026-12-08), so a helper that would not start looked identical
     *  to one that had never been tried. Shown under the audio card until it starts. */
    private var helperStartError: String? = null
    private val listener: () -> Unit = { main.post { render() } }

    /** Runtime permissions this Android version knows — the list lives in [SetupWizard] so the setup
     *  guide checks exactly what is requested here. */
    private val perms = SetupWizard.requiredPermissions(android.os.Build.VERSION.SDK_INT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(24), dp(16), dp(24)) }
        setContentView(ScrollView(this).apply { addView(root); setBackgroundColor(color(R.color.background)) })
        // The setup guide is drawn into this same root, so it is covered by the same fitting.
        fitSystemBars(root)
        if (missingPerms().isEmpty()) LinkService.start(this) else requestPermissions(missingPerms(), 1)
        // First launch with setup still missing: open the per-brand setup guide once (docs/SETUP-WIZARD.md).
        // It stays re-openable from the Setup card, whose status row keeps count until everything passes.
        // Guarded: the step checks read system state (roles, the helper, adb) — a surprise there must
        // not keep the app from opening; the failure is recorded (CrashTrap) and the guide just stays shut.
        val offerWizard = runCatching {
            !app.prefs.getBoolean(PREF_WIZARD_OFFERED, false) && SetupWizard.remaining(this, app) > 0
        }.getOrElse { CrashTrap.record("mainActivity.wizardCheck", it); false }
        if (offerWizard) {
            wizardOpen = true
            app.prefs.edit().putBoolean(PREF_WIZARD_OFFERED, true).apply()
        }
    }

    override fun onResume() {
        super.onResume()
        app.hub.addListener(listener)
        render()
        // The update check's daily look (it gates itself: switch on, once a day, silent).
        UpdateChecker.maybeAuto(app) { render() }
        tick()
    }

    override fun onPause() {
        app.hub.removeListener(listener)
        main.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        LinkService.start(this)
        render()
    }

    private var tickCount = 0

    private fun tick() {
        main.postDelayed({
            tickCount++
            // While Share VPN is on, re-render every ~15 s so its auto-off countdown stays honest.
            // The link health card re-renders on the same rhythm, so its ages stay honest too.
            if (qrUntil > 0 || (app.hub.share.sharing && tickCount % 15 == 0) ||
                (app.hub.features.isOn(Feature.LINK_HEALTH) && tickCount % 15 == 0)) render()
            tick()
        }, 1000)
    }

    private fun missingPerms() = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

    /** Every screen rebuild goes through here: if building the screen fails, the failure is recorded
     *  (CrashTrap, Pol-crash.txt) and a minimal fallback screen is shown instead of the app dying. */
    private fun render() {
        try { renderAll() }
        catch (t: Throwable) {
            CrashTrap.record("mainActivity.render", t)
            showRenderFallback(t)
        }
    }

    /** The fallback for a screen that could not be built: the error, and the problem report that carries it. */
    private fun showRenderFallback(t: Throwable) {
        try {
            root.removeAllViews()
            root.addView(TextView(this).apply {
                text = getString(R.string.app_name); textSize = 28f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
                setPadding(dp(4), 0, 0, dp(16))
            })
            root.addView(label(getString(R.string.render_failed, t.javaClass.simpleName, t.message ?: ""), R.color.bad, 14f))
            root.addView(button(getString(R.string.report_title)) { ReportUi.send(this) { PhoneReport.build(app) } })
        } catch (_: Throwable) {}
    }

    private fun renderAll() {
        root.removeAllViews()
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name); textSize = 28f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
            setPadding(dp(4), 0, 0, dp(16))
        })

        if (wizardOpen) { renderWizard(); return }

        // The one master off-switch, at the top where it cannot be missed: while Pol runs it mutes
        // the phone for bridged calls, which is good — but turning Pol off brings the sound back to
        // how it was and stops the bridge until it is turned on again. A force-kill gives no shutdown
        // callback, so this button (not closing the app) is the reliable way to get the sound back.
        if (app.isDeactivated) {
            val off = card(getString(R.string.pol_deactivated))
            off.addView(label(getString(R.string.pol_deactivated_hint), R.color.warn, 14f))
            off.addView(button(getString(R.string.action_reactivate)) { Thread { app.reactivatePol(); main.post { render() } }.start() })
        } else {
            val on = card(getString(R.string.pol_active))
            on.addView(label(getString(R.string.pol_deactivate_hint), R.color.muted, 14f))
            on.addView(button(getString(R.string.pol_deactivate), secondary = true) { Thread { app.deactivatePol(); main.post { render() } }.start() })
        }

        // Link
        val link = card(getString(R.string.section_link))
        val svc = LinkService.running
        val conn = app.hub.conn
        // "Connected" only while the session is alive (Hub.linkShown): a session whose iPhone has gone
        // silent is being checked, and the page says so instead of posing as connected over a dead link.
        val (state, stateColor) = when {
            svc?.peripheral?.enabled == false -> getString(R.string.state_bt_off) to R.color.bad
            app.hub.linkShown(conn) == Hub.LinkShown.CONNECTED -> getString(R.string.state_connected) + " · " + conn!!.transport.label to R.color.ok
            app.hub.linkShown(conn) == Hub.LinkShown.CHECKING -> getString(R.string.state_checking) to R.color.warn
            !app.keys.isPaired -> getString(R.string.state_unpaired) to R.color.warn
            else -> getString(R.string.state_waiting) to R.color.muted
        }
        link.addView(label(state, stateColor, 18f))
        // Paired devices: connected ones are marked; each can be removed on its own.
        val live = app.hub.targets()
        for (cl in app.keys.centrals()) {
            val on = live.any { it.peerKey.contentEquals(cl.key) && app.hub.linkShown(it) == Hub.LinkShown.CONNECTED }
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            r.addView(label((if (on) "● " else "○ ") + cl.name + (if (on) " · " + getString(R.string.state_connected) else ""),
                if (on) R.color.ok else R.color.muted).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            r.addView(button(getString(R.string.unpair), secondary = true) {
                AlertDialog.Builder(this).setMessage(getString(R.string.unpair_confirm_named, cl.name))
                    .setPositiveButton(R.string.unpair) { _, _ ->
                        app.keys.removeCentral(cl.key)
                        app.hub.conns.filter { it.peerKey.contentEquals(cl.key) }.forEach { it.close("unpaired") }
                        render()
                    }
                    .setNegativeButton(android.R.string.cancel, null).show()
            })
            link.addView(r)
        }
        val remaining = (qrUntil - System.currentTimeMillis()) / 1000
        if (qrUntil > 0 && remaining > 0 && app.keys.currentToken() != null) {
            link.addView(label(getString(if (qrLegacy) R.string.pair_hint_old else R.string.pair_hint), R.color.text))
            link.addView(ImageView(this).apply {
                setImageBitmap(qrBitmap); adjustViewBounds = true
                layoutParams = LinearLayout.LayoutParams(dp(260), dp(260)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) }
            })
            link.addView(label(getString(R.string.pair_expires, remaining), R.color.muted).apply { gravity = Gravity.CENTER })
            // Cellular 1.1 scans only the tether1: form; the same code (same token) in that form.
            link.addView(button(getString(if (qrLegacy) R.string.pair_new_code else R.string.pair_old_app), secondary = true) {
                qrLegacy = !qrLegacy; drawQr(app.keys.openPairingCurrent() ?: return@button); render()
            })
        } else if (qrUntil > 0) {
            qrUntil = 0
            qrBitmap = null
            qrLegacy = false
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button(getString(R.string.pair_iphone)) { showQr() })
        link.addView(row)

        // Pol's own inbox: reading and answering texts on this phone lives here. Always shown —
        // messages are core, not a panel feature — and it works with or without the SMS role.
        val inboxCard = card(getString(R.string.section_messages))
        inboxCard.addView(label(getString(R.string.sms_inbox_hint), R.color.text, 14f))
        inboxCard.addView(button(getString(R.string.sms_open)) {
            startActivity(Intent(this, SmsActivity::class.java))
        })

        // Pol's own Recents: the phone's call history on this phone, with call-back and texting.
        // Always shown, like the inbox — calls are core, not a panel feature.
        val callsCard = card(getString(R.string.section_calls))
        callsCard.addView(label(getString(R.string.calls_hint), R.color.text, 14f))
        callsCard.addView(button(getString(R.string.calls_open)) {
            startActivity(Intent(this, RecentsActivity::class.java))
        })

        // Pol's own Contacts: the phone's address book on this phone, with call and text actions.
        val contactsCard = card(getString(R.string.section_contacts))
        contactsCard.addView(label(getString(R.string.contacts_hint), R.color.text, 14f))
        contactsCard.addView(button(getString(R.string.contacts_open)) {
            startActivity(Intent(this, ContactsActivity::class.java))
        })

        // Pol as the phone's SMS app (Stage 2): while another app holds the role, say plainly what
        // taking it over means and offer the system's ask. Declining changes nothing — the card
        // simply stays here, and everything keeps working through the other app as before.
        if (!SmsRole.isDefault(this)) {
            val smsCard = card(getString(R.string.section_sms))
            smsCard.addView(label(getString(R.string.sms_role_hint), R.color.text, 14f))
            smsCard.addView(button(getString(R.string.sms_role_action)) { askSmsRole() })
        }

        // Control panel: every feature switch lives on its own screen (ControlPanelActivity,
        // 1.4.11), like the iPhone's panel — home keeps the link status and the core cards, and
        // this card is the way in. The features' own surfaces went with the switches.
        val panelCard = card(getString(R.string.section_panel))
        panelCard.addView(label(getString(R.string.panel_note), R.color.muted, 13f))
        panelCard.addView(button(getString(R.string.panel_open)) {
            startActivity(Intent(this, ControlPanelActivity::class.java))
        })

        // Setup
        val setup = card(getString(R.string.section_setup))
        setup.addView(label(getString(R.string.setup_intro), R.color.muted, 13f))
        val wizLeft = SetupWizard.remaining(this, app)
        setup.addView(label(
            if (wizLeft > 0) getString(R.string.setup_status_left, wizLeft) else getString(R.string.setup_status_done),
            if (wizLeft > 0) R.color.warn else R.color.ok, 14f))
        setup.addView(button(getString(R.string.wizard_reopen), secondary = true) { wizardOpen = true; render() })
        setup.addView(step(getString(R.string.step_n, 1, getString(R.string.step_permissions)), missingPerms().isEmpty(), getString(R.string.action_grant),
            help = getString(R.string.help_permissions)) {
            requestPermissions(missingPerms(), 1)
        })
        setup.addView(step(getString(R.string.step_n, 2, getString(R.string.step_dialer)), app.sims.isDialer(), getString(R.string.action_set),
            help = getString(R.string.help_dialer)) { askDialerRole() })
        setup.addView(step(getString(R.string.step_n, 3, getString(R.string.step_sms)), SmsRole.isDefault(this), getString(R.string.action_set),
            help = getString(R.string.help_sms)) { askSmsRole() })
        val pm = getSystemService(PowerManager::class.java)
        setup.addView(step(getString(R.string.step_n, 4, getString(R.string.step_battery)), pm.isIgnoringBatteryOptimizations(packageName), getString(R.string.action_set),
            help = getString(R.string.help_battery)) { askBatteryExemption() })
        val adbDone = Adb.hasSecureSettings(this) && app.prefs.getBoolean("adb_paired", false)
        // Wireless debugging exists from Android 11; before that only TCP adb (below) can start the helper.
        if (android.os.Build.VERSION.SDK_INT >= 30) setup.addView(step(getString(R.string.step_n, 5, getString(R.string.step_adb)), adbDone, getString(R.string.action_pair),
            help = getString(R.string.help_adb)) { startAdbPairing() })
        // Pairing is re-doable even after it once succeeded: the stored "paired" flag is never
        // re-verified, so a lapsed pairing used to leave no way back in (2026-12-08).
        if (adbDone && android.os.Build.VERSION.SDK_INT >= 30) setup.addView(button(getString(R.string.action_pair_again), secondary = true) { startAdbPairing() })

        // Legacy TCP adb: opt-in, for Android 10 (no Wireless debugging) or a phone without a trusted Wi-Fi network.
        val tcpOn = app.prefs.getBoolean(Adb.PREF_LEGACY, false)
        val tcpPort = app.prefs.getInt(Adb.PREF_LEGACY_PORT, ConnectOrder.DEFAULT_LEGACY_PORT)
        setup.addView(step(getString(R.string.step_adb_tcp), tcpOn && Adb.hasSecureSettings(this), getString(R.string.action_enable),
            if (tcpOn) getString(R.string.adb_tcp_on, tcpPort) else getString(R.string.adb_tcp_off)) { enableTcpAdb(tcpPort) })
        if (tcpOn) setup.addView(button(getString(R.string.action_turn_off), secondary = true) {
            app.prefs.edit().putBoolean(Adb.PREF_LEGACY, false).apply(); Adb.reset(); render()
        })
        if (!app.keys.isPaired && qrUntil == 0L) setup.addView(label(getString(R.string.help_pair_next), R.color.accent, 14f))

        // Audio
        val audio = card(getString(R.string.section_audio))
        // Call audio: interception API on Android 13+, voice-call capture on 11-12, nothing on 10.
        when (app.hub.helper.audioLevel()) {
            "unavailable" -> audio.addView(label(getString(R.string.audio_needs_android11), R.color.warn, 13f))
            "fallback" -> audio.addView(label(getString(R.string.audio_android11_12), R.color.muted, 13f))
            "blocked" -> audio.addView(label(getString(R.string.audio_blocked), R.color.warn, 13f))
        }
        val h = app.hub.audio.helperStatus()
        val running = h.optString("state") == "running"
        if (running) helperStartError = null
        audio.addView(step(getString(R.string.step_helper), running, getString(R.string.action_start),
            if (running) getString(R.string.helper_running, h.optString("method", "auto")) +
                (h.optString("capture").takeIf { it.isNotEmpty() }?.let { " · " + getString(R.string.helper_capture, it) } ?: "") else getString(R.string.helper_stopped)) {
            Thread {
                val err = app.hub.helper.ensureRunning()
                main.post { helperStartError = err; render() }
            }.start()
        })
        // The reason the last start failed, in plain words — and a way back in: pairing is
        // re-doable from here, not a one-time setup (the owner's complaint, 2026-12-08: once
        // set up, it could never be set up again).
        if (!running) {
            helperStartError?.let { audio.addView(label(getString(R.string.helper_last_error, helperErrorFa(it)), R.color.warn, 13f)) }
            audio.addView(button(getString(R.string.action_pair_again), secondary = true) { startAdbPairing() })
        }
        // Without Wi-Fi Android turns Wireless debugging off, and adbd stops with the helper in it (issues #26, #29).
        if (h.optString("why") == "wifi") audio.addView(label(getString(R.string.helper_why_wifi), R.color.warn, 13f))
        if (h.optBoolean("needsWifi")) {
            audio.addView(label(getString(R.string.helper_needs_wifi), R.color.warn, 13f))
            audio.addView(button(getString(R.string.action_usb_debugging), secondary = true) {
                if (!Adb.enableUsbDebugging(this)) runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                Thread { app.hub.pushStatus() }.start()
                render()
            })
        }
        // The phone's own microphone during bridged calls (issue #2): by default a redirect audio mode takes it out of the
        // call where the phone allows it (MicPath); muting it is opt-in, since on some phones that also mutes the iPhone.
        if (app.hub.helper.audioLevel() != "unavailable") {
            val mic = app.hub.audio.mic
            audio.addView(label(getString(R.string.mic_title), R.color.text, 16f))
            val group = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL; setPadding(0, dp(2), 0, dp(2)) }
            for ((choice, text) in listOf(MicPath.Setting.AUTO to R.string.mic_choice_auto, MicPath.Setting.MUTE to R.string.mic_choice_mute,
                    MicPath.Setting.OPEN to R.string.mic_choice_open)) {
                group.addView(RadioButton(this).apply {
                    id = View.generateViewId(); this.text = getString(text); textSize = 15f; setTextColor(color(R.color.text))
                    isChecked = choice == mic
                    // A click sets it; on the one already chosen it also forgets what the redirect modes did here, so they are tried anew.
                    setOnClickListener { Thread { app.hub.audio.setMic(choice); app.hub.pushStatus() }.start() }
                })
            }
            audio.addView(group)
            val autoFailed = mic == MicPath.Setting.AUTO && (android.os.Build.VERSION.SDK_INT < 33 ||
                app.hub.audio.redirectMemory().let { m -> m[MicPath.Redirect.CALL_REDIRECT]?.usable == false &&
                    (m[MicPath.Redirect.CALL_SCREENING]?.usable ?: false) == false })
            val blocked = mic == MicPath.Setting.MUTE && app.hub.audio.memory() == LocalMutes.Memory.BREAKS_UPLINK
            // No mic mute on this phone keeps the iPhone's voice in the call (Qualcomm: Android's mute is the whole Tx path).
            val unsupported = mic == MicPath.Setting.MUTE && !LocalMutes.canMute(CallAudio.silence)
            // Qualcomm: Android's mute keeps the iPhone's voice with the in-call music injection only (LocalMutes).
            val inCallMusic = unsupported && LocalMutes.canMute(CallAudio.silence, "telephony_tx")
            // Without a redirect mode the default setting's next step: the maker's own mic switch, where this phone has one that holds.
            val vendor = autoFailed && LocalMutes.autoPlan(CallAudio.silence, app.hub.audio.memory()).vendorMic
            audio.addView(label(getString(when {
                vendor -> R.string.mic_auto_vendor
                autoFailed -> R.string.mic_auto_unavailable
                mic == MicPath.Setting.AUTO -> R.string.mic_auto_note
                inCallMusic -> R.string.mic_mute_incall_music
                unsupported -> R.string.mic_mute_unsupported
                blocked -> R.string.mic_mute_blocked
                mic == MicPath.Setting.MUTE -> R.string.mic_mute_on
                else -> R.string.mic_open_note
            }), if (blocked || (unsupported && !inCallMusic) || (autoFailed && !vendor)) R.color.warn else R.color.muted, 13f))
            h.optString("micPath").takeIf { it.isNotEmpty() }?.let { p ->
                audio.addView(label(when (p) {
                    "off" -> getString(R.string.mic_now_off, app.hub.helper.lastMic?.optString("mode") ?: "")
                    "muted" -> getString(R.string.mic_now_muted)
                    else -> getString(R.string.mic_now_open)
                }, R.color.muted, 13f))
            }
            h.optString("uplink").takeIf { it.isNotEmpty() }?.let { u ->
                audio.addView(label(getString(R.string.uplink_title) + ": " + getString(when (u) {
                    "ok" -> R.string.uplink_ok
                    "checking" -> R.string.uplink_checking
                    "muted-locally-fixed" -> if (mic == MicPath.Setting.MUTE) R.string.uplink_fixed else R.string.uplink_fixed_redirect
                    "off" -> R.string.uplink_off
                    else -> R.string.uplink_unverified
                }), if (u == "muted-locally-fixed") R.color.warn else R.color.muted, 13f))
            }
        }
        // The phone's own call screen while a client has the call (issue #13): shown unless the owner turns it off.
        audio.addView(android.widget.CheckBox(this).apply {
            text = getString(R.string.call_screen_bridged); textSize = 15f; setTextColor(color(R.color.text))
            isChecked = app.prefs.getBoolean(Hub.PREF_CALL_SCREEN, true)
            setOnCheckedChangeListener { _, on -> app.prefs.edit().putBoolean(Hub.PREF_CALL_SCREEN, on).apply() }
        })
        audio.addView(label(getString(R.string.call_screen_bridged_note), R.color.muted, 13f))
        // Call-audio methods (docs/CALL-AUDIO.md) are the callAudio feature's own settings, so
        // since 1.4.11 they sit in the control panel under that feature, not here.
        app.hub.lastSelftest?.let { st ->
            val methods = st.optJSONArray("methods")
            val txt = (0 until (methods?.length() ?: 0)).joinToString("\n") {
                val m = methods!!.getJSONObject(it); "${if (m.optBoolean("ok")) "✓" else "✗"} ${m.optString("name")}  ${m.optString("note")}"
            }
            audio.addView(label(getString(R.string.selftest_result, st.optString("chosen", "–")) + "\n" + txt, R.color.muted, 13f))
        }
        audio.addView(button(getString(R.string.action_selftest), secondary = true) {
            Thread { app.hub.selftest() }.start()
        })
        audio.addView(button(getString(R.string.link_log), secondary = true) { showLinkLog() })

        // Help: one file with what is needed to find any problem (docs/TROUBLESHOOTING.md, "What to include in a report").
        val help = card(getString(R.string.section_help))
        help.addView(label(getString(R.string.report_hint), R.color.muted, 13f))
        help.addView(button(getString(R.string.report_title)) { ReportUi.send(this) { PhoneReport.build(app) } })
    }

    /** Asks for the SMS role (the banner card and the Setup step share this). The attempt and its
     *  outcome are logged and kept in prefs for the problem report — a failed ask must never be silent. */
    private fun askSmsRole() {
        val at = System.currentTimeMillis()
        val available = SmsRole.roleAvailable(this)
        Log.i("Pol", "sms role request: at=$at available=$available")
        app.prefs.edit()
            .putLong(SmsRole.PREF_ATTEMPT_AT, at)
            .putBoolean(SmsRole.PREF_ATTEMPT_AVAILABLE, available == true)
            .remove(SmsRole.PREF_ATTEMPT_RESULT)
            .apply()
        try {
            startActivityForResult(SmsRole.requestIntent(this), REQ_SMS_ROLE)
        } catch (t: Throwable) {
            Log.w("Pol", "sms role request failed to open", t)
            Toast.makeText(this, R.string.sms_role_failed, Toast.LENGTH_LONG).show()
        }
    }

    /** Asks for the dialer role (the Setup card and the setup guide share this). */
    private fun askDialerRole() {
        startActivityForResult(if (android.os.Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
            else Intent(android.telecom.TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(android.telecom.TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName), 2)
    }

    /** Asks for the battery-optimisation exemption (the Setup card and the setup guide share this). */
    private fun askBatteryExemption() {
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }

    /** Starts Wireless debugging pairing: the code-entry notification, then Developer options to type it in. */
    private fun startAdbPairing() {
        Adb.showPairingNotification(this)
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
    }

    /**
     * The per-brand setup guide (docs/SETUP-WIZARD.md): the Setup card's steps plus the maker steps
     * (auto-start, the maker's battery setting, Samsung's sleeping apps, the Recents lock) for this phone's
     * brand. It replaces the whole screen while open; verified steps re-check themselves on every render,
     * so returning from a settings screen updates them, and maker steps are confirmed with "I did it".
     */
    private fun renderWizard() {
        val brand = SetupWizard.detectBrand()
        val defs = SetupWizard.steps(brand, android.os.Build.VERSION.SDK_INT)
        val wiz = card(getString(R.string.wizard_title))
        wiz.addView(label(getString(R.string.wizard_phone, getString(SetupWizard.brandNameRes(brand))), R.color.text, 16f))
        wiz.addView(label(getString(R.string.wizard_intro), R.color.muted, 13f))
        defs.forEachIndexed { i, def -> wiz.addView(wizardStepRow(i + 1, def)) }
        if (defs.all { SetupWizard.isDone(it, this, app) }) {
            wiz.addView(label(getString(R.string.wizard_all_done), R.color.ok, 14f))
            wiz.addView(button(getString(R.string.wizard_finish)) {
                app.prefs.edit().putBoolean(PREF_WIZARD_DONE, true).apply()
                wizardOpen = false; render()
            })
        } else {
            wiz.addView(button(getString(R.string.wizard_close), secondary = true) { wizardOpen = false; render() })
        }
    }

    private fun wizardStepRow(n: Int, def: SetupWizard.StepDef): View {
        val done = SetupWizard.isDone(def, this, app)
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
        row.addView(label(getString(R.string.step_n, n, getString(def.titleRes)), R.color.text, 16f))
        row.addView(label(getString(if (done) R.string.done else R.string.missing), if (done) R.color.ok else R.color.warn, 13f))
        // The pairing step stays re-doable even when it once passed: its "done" is a stored flag
        // that is never re-verified, so a lapsed pairing used to hide the only way back in.
        if (!done || def.id == SetupWizard.ID_ADB) {
            if (!done) row.addView(label(getString(def.helpRes), R.color.muted, 13f))
            if (def.id == SetupWizard.ID_HELPER) helperStartError?.let {
                row.addView(label(getString(R.string.helper_last_error, helperErrorFa(it)), R.color.warn, 13f))
            }
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            if (def.actionRes != 0) buttons.addView(button(getString(
                if (done && def.id == SetupWizard.ID_ADB) R.string.action_pair_again else def.actionRes)) { wizardAction(def) })
            if (def.confirm) buttons.addView(button(getString(R.string.wizard_i_did_it), secondary = true) {
                SetupWizard.setConfirmed(app, def.id, true); render()
            })
            row.addView(buttons)
        }
        return row
    }

    /** The helper's launch failure in plain words (the raw reasons are adb's English). */
    private fun helperErrorFa(err: String): String = when {
        err.contains("not connected", ignoreCase = true) -> getString(R.string.helper_err_adb)
        err.contains("timed out", ignoreCase = true) -> getString(R.string.helper_err_timeout)
        err.contains("Wi-Fi", ignoreCase = true) || err.contains("wifi", ignoreCase = true) -> getString(R.string.helper_err_wifi)
        err == "starting" -> getString(R.string.helper_err_starting)
        else -> err
    }

    /** What a wizard step's action button does: the verified steps reuse the Setup card's own flows; the
     *  maker steps open their settings screen, falling back to the app details when the maker's
     *  screen is not there (renamed or removed on that build). */
    private fun wizardAction(def: SetupWizard.StepDef) {
        when (def.id) {
            SetupWizard.ID_PERMISSIONS -> requestPermissions(missingPerms(), 1)
            SetupWizard.ID_DIALER -> askDialerRole()
            SetupWizard.ID_BATTERY -> askBatteryExemption()
            SetupWizard.ID_ADB -> startAdbPairing()
            SetupWizard.ID_HELPER -> Thread {
                val err = app.hub.helper.ensureRunning()
                main.post { helperStartError = err; render() }
            }.start()
            else -> {
                val intent = SetupWizard.settingsIntent(def.id, SetupWizard.detectBrand(), packageName)
                if (intent != null && runCatching { startActivity(intent) }.isFailure)
                    runCatching { startActivity(SetupWizard.appDetailsIntent(packageName)) }
            }
        }
    }

    /**
     * The link log (the same lines as `tools/dbg.sh linklog`: link, call-audio and mic events, no message text, no
     * numbers), with Share and Copy, so a bug report needs no computer. A header says which app, phone and Android.
     */
    private fun showLinkLog() {
        LinkLog.init(this)
        val body = LinkLog.tail(600)
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"
        val header = "Pol $version · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · " +
            "Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})"
        val text = header + "\n\n" + body.ifEmpty { getString(R.string.link_log_empty) }
        val view = TextView(this).apply {
            this.text = text; textSize = 11f; typeface = Typeface.MONOSPACE; setTextIsSelectable(true)
            textDirection = View.TEXT_DIRECTION_LTR; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        AlertDialog.Builder(this).setTitle(R.string.link_log).setView(ScrollView(this).apply { addView(view) })
            .setPositiveButton(R.string.action_share) { _, _ ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Pol link log").putExtra(Intent.EXTRA_TEXT, text)
                runCatching { startActivity(Intent.createChooser(send, getString(R.string.link_log))) }
            }
            .setNeutralButton(R.string.action_copy) { _, _ ->
                getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Pol link log", text))
                Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Explains the steps, then (on Enable) connects to adbd's TCP mode, grants what the app needs and starts the helper. */
    private fun enableTcpAdb(port: Int) {
        AlertDialog.Builder(this).setMessage(getString(R.string.adb_tcp_howto))
            .setPositiveButton(R.string.action_enable) { _, _ ->
                app.prefs.edit().putBoolean(Adb.PREF_LEGACY, true).apply()
                Toast.makeText(this, R.string.adb_tcp_connecting, Toast.LENGTH_SHORT).show()
                Thread {
                    Adb.reset()
                    val ok = try { Adb.get(this).ensureConnected() } catch (_: Throwable) { false }
                    if (ok) {
                        runCatching { Adb.bootstrap(this) }
                        app.prefs.edit().putBoolean("adb_paired", true).apply()
                        app.hub.helper.ensureRunning(); app.hub.refresh()
                    }
                    main.post {
                        Toast.makeText(this, if (ok) getString(R.string.adb_tcp_connected) else getString(R.string.adb_tcp_failed, port), Toast.LENGTH_LONG).show()
                        render()
                    }
                }.start()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun showQr() {
        qrLegacy = false
        drawQr(app.keys.openPairing())
        qrUntil = app.keys.pairingExpiry
        render()
    }

    /** The QR code holds the `tether://pair?c=…` link (the iPhone's Camera opens it in Cellular), or for Cellular 1.1
     *  the `tether1:` form of the same code. */
    private fun drawQr(code: PairingCode) {
        qrBitmap = qrImage(if (qrLegacy) code.encode() else code.link())
    }

    /** A QR code bitmap for any payload (pairing link, Share VPN setup link). */
    private fun qrImage(payload: String): Bitmap {
        val size = 720
        val m = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.MARGIN to 1))
        val px = IntArray(size * size) { if (m[it % size, it / size]) Color.BLACK else Color.WHITE }   // theme: ok, a QR code must be black on white
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    // ------------------------------------------------------------------ tiny view helpers

    companion object {
        private const val PREF_WIZARD_OFFERED = "wizard_offered"
        private const val PREF_WIZARD_DONE = "wizard_done"
        const val REQ_SMS_ROLE = 3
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

    private fun step(title: String, done: Boolean, action: String, detail: String? = null, help: String? = null,
                     onClick: () -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        texts.addView(label(title, R.color.text, 16f))
        texts.addView(label(detail ?: getString(if (done) R.string.done else R.string.missing), if (done) R.color.ok else R.color.warn, 13f))
        // What to do, in plain words, until the step is done.
        if (!done && help != null) texts.addView(label(help, R.color.muted, 13f))
        row.addView(texts)
        if (!done) row.addView(button(action) { onClick() })
        return row
    }
}
