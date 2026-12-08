package app.pol

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import app.pol.data.CallLogRepo
import app.pol.data.ContactsRepo
import app.pol.data.SimRepo
import app.pol.data.SmsRepo
import app.pol.link.Hub
import app.pol.link.Keys
import app.pol.telecom.CallRegistry

class PolApp : Application() {
    lateinit var keys: Keys; private set
    lateinit var sms: SmsRepo; private set
    lateinit var contacts: ContactsRepo; private set
    lateinit var sims: SimRepo; private set
    lateinit var callLog: CallLogRepo; private set
    lateinit var lists: app.pol.data.Lists; private set
    lateinit var hub: Hub; private set
    /** The hub once created (extensions ask for session key material before they may assume it exists). */
    val hubOrNull: Hub? get() = if (::hub.isInitialized) hub else null
    val prefs by lazy { getSharedPreferences("app", Context.MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        // First of all: if anything in this process dies, its stack trace lands in Pol-crash.txt
        // (Download folder / app files), readable without opening the app (see CrashTrap).
        CrashTrap.install(this)
        keys = Keys(this)
        sms = SmsRepo(this)
        contacts = ContactsRepo(this)
        sims = SimRepo(this)
        callLog = CallLogRepo(this, sims)
        lists = app.pol.data.Lists(this)
        CallRegistry.app = this
        hub = Hub(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_LINK, getString(R.string.channel_link), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_CALLS, getString(R.string.channel_calls), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SETUP, getString(R.string.channel_setup), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_FIND, getString(R.string.channel_find), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_FILES, getString(R.string.channel_files), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SMS, getString(R.string.channel_sms), NotificationManager.IMPORTANCE_HIGH))
        ensureLinkService()
    }

    /**
     * Whatever started this process (a call, a notification action, a debug hook, a late boot or update broadcast),
     * the link service should be running once the app is set up: Samsung sometimes holds back MY_PACKAGE_REPLACED
     * after an update, and until then nothing would start it, so the iPhone could not link and calls were not bridged.
     * An app exempt from battery optimisation (part of setup) may start it from the background; refusals are logged.
     */
    private fun ensureLinkService() {
        if (isDeactivated) return   // turned off by the user: it stays off until turned on again
        if (app.pol.link.LinkService.running != null) return
        val bt = if (android.os.Build.VERSION.SDK_INT >= 31) android.Manifest.permission.BLUETOOTH_ADVERTISE else android.Manifest.permission.BLUETOOTH
        if (checkSelfPermission(bt) != android.content.pm.PackageManager.PERMISSION_GRANTED) return   // not set up yet
        try { app.pol.link.LinkService.start(this) }
        catch (t: Throwable) { android.util.Log.w("Pol", "link service not started at process start: ${t.javaClass.simpleName}") }
    }

    /** Whether the user turned Pol off (hub home): the bridge stays stopped until turned on again. */
    val isDeactivated: Boolean get() = prefs.getBoolean(PREF_DEACTIVATED, false)

    /**
     * Turns Pol off. The sound comes back first (see [Hub.restoreAudioForDeactivate]), then the
     * link service stops and stays stopped — no auto-restart at process start or boot — until the
     * user turns it on again. Settings are kept: reactivation brings the bridge back as it was.
     * Call off the main thread: restoring the sound can relaunch the helper, which takes seconds.
     */
    fun deactivatePol() {
        hub.restoreAudioForDeactivate()
        prefs.edit().putBoolean(PREF_DEACTIVATED, true).apply()
        app.pol.link.LinkService.running?.stopSelf()
        hub.refresh()
    }

    /** Turns Pol on again after [deactivatePol]: the bridge starts back up with its settings kept. */
    fun reactivatePol() {
        prefs.edit().remove(PREF_DEACTIVATED).apply()
        app.pol.link.LinkService.start(this)
        hub.refresh()
    }

    companion object {
        /** Set while Pol is turned off by the user (hub home). */
        const val PREF_DEACTIVATED = "pol_deactivated"
    }

    /** Same path as the notification's RemoteInput: pair with adbd, grant ourselves what we need, start the helper. */
    fun adbPairAndBootstrap(code: String): String {
        app.pol.adb.Adb.get(this).pairWithCode(code)
        prefs.edit().putBoolean("adb_paired", true).apply()
        val grants = app.pol.adb.Adb.bootstrap(this)
        val helper = hub.helper.ensureRunning() ?: "helper running"
        hub.refresh()
        return "paired; grants: ${grants.trim().ifEmpty { "ok" }}; $helper"
    }

    fun adbShell(cmd: String): String = app.pol.adb.Adb.get(this).shell(cmd)

    companion object {
        const val CH_LINK = "link"
        const val CH_CALLS = "calls"
        const val CH_SETUP = "setup"
        const val CH_FIND = "find"
        const val CH_FILES = "files"
        const val CH_SMS = "sms"
    }
}
