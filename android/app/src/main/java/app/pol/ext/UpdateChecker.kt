package app.pol.ext

import android.os.Handler
import android.os.Looper
import app.pol.PolApp
import app.pol.core.Feature
import app.pol.core.UpdateCheck
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The update check (panel feature `updateCheck`, 1.4.2): while the switch is on, this phone
 * asks GitHub — at most once a day on its own, and whenever the owner taps «بررسی کن» — whether
 * a newer Pol has been published, and only ever *says* so in the panel. Nothing is downloaded
 * or installed; getting the new version stays the owner's usual way. It is Pol's one deliberate
 * use of the internet: the switch off means no request is ever made.
 *
 * The state lives in the app's prefs; the judgement (what counts as newer, when a check is
 * due) is [UpdateCheck]'s, shared in shape with the iPhone so both panels agree. The answer
 * comes from the repo's latest published release — the same page the panel links to.
 */
object UpdateChecker {
    private const val KEY_LAST = "update_last_check"
    private const val KEY_LATEST = "update_latest"
    private const val KEY_URL = "update_url"
    private const val KEY_OUTCOME = "update_outcome"
    private const val KEY_MANUAL = "update_manual"

    const val OUTCOME_UPDATE = "update"
    const val OUTCOME_CURRENT = "current"
    const val OUTCOME_FAILED = "failed"

    private const val LATEST_URL = "https://api.github.com/repos/eblis67/pol/releases/latest"

    @Volatile private var running = false
    val isRunning: Boolean get() = running

    /** What the panel shows, read from the prefs. */
    class State(val lastCheck: Long, val latest: String?, val url: String?, val outcome: String?, val manual: Boolean)

    fun state(app: PolApp): State = with(app.prefs) {
        State(getLong(KEY_LAST, 0), getString(KEY_LATEST, null), getString(KEY_URL, null),
            getString(KEY_OUTCOME, null), getBoolean(KEY_MANUAL, false))
    }

    /** The version on offer, when the last successful check found one newer than this app. */
    fun available(app: PolApp, ownVersion: String): Pair<String, String?>? {
        val s = state(app)
        val latest = s.latest ?: return null
        if (s.outcome != OUTCOME_UPDATE || !UpdateCheck.isNewer(latest, ownVersion)) return null
        return latest to s.url
    }

    /** The automatic check: due at most once a day, silent whatever happens. */
    fun maybeAuto(app: PolApp, done: () -> Unit) {
        if (running || !app.hub.features.isOn(Feature.UPDATE_CHECK)) return
        val last = state(app).lastCheck
        if (!UpdateCheck.shouldCheck(System.currentTimeMillis(), if (last > 0) last else null)) return
        run(app, manual = false, done)
    }

    /** The owner's own tap on «بررسی کن» (the card is only shown while the switch is on): always runs. */
    fun manual(app: PolApp, done: () -> Unit) {
        if (running) return
        run(app, manual = true, done)
    }

    private fun run(app: PolApp, manual: Boolean, done: () -> Unit) {
        running = true
        // The attempt stamps the daily gate whatever its outcome, and remembers whether it was
        // the owner's tap — only then is a failure worth showing.
        app.prefs.edit()
            .putLong(KEY_LAST, System.currentTimeMillis())
            .putBoolean(KEY_MANUAL, manual)
            .apply()
        val main = Handler(Looper.getMainLooper())
        Thread {
            val found = fetchLatest()
            val own = ownVersion(app)
            app.prefs.edit().apply {
                if (found != null) {
                    putString(KEY_LATEST, found.first)
                    putString(KEY_URL, found.second)
                    putString(KEY_OUTCOME,
                        if (UpdateCheck.isNewer(found.first, own)) OUTCOME_UPDATE else OUTCOME_CURRENT)
                } else {
                    putString(KEY_OUTCOME, OUTCOME_FAILED)
                }
            }.apply()
            running = false
            main.post(done)
        }.start()
    }

    private fun ownVersion(app: PolApp): String =
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"

    /** One read of the repo's latest published release: (version, release page), or null on any failure. */
    private fun fetchLatest(): Pair<String, String?>? = try {
        val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "Pol-Android")
        if (conn.responseCode != 200) null
        else {
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name").removePrefix("v")
            if (UpdateCheck.parse(tag) == null) null
            else tag to json.optString("html_url").takeIf { it.isNotEmpty() }
        }
    } catch (t: Throwable) { null }
}
