package app.pol.ui

import android.app.Activity
import android.database.ContentObserver
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.pol.CrashTrap
import app.pol.PolApp
import app.pol.R
import app.pol.core.CallEntry
import app.pol.data.CallDirection
import app.pol.data.CallHistory
import app.pol.data.callDirection
import app.pol.data.formatCallDuration
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * Pol's own Recents: the phone's call log, read from the same CallLog provider the bridge
 * mirrors to the iPhone. A tap on a call offers calling back or texting the number (see
 * [NumberActions]); the list follows the log live through a provider observer, like the inbox
 * follows the message store. Reading only — nothing here writes to the log.
 */
class RecentsActivity : Activity() {
    private lateinit var app: PolApp
    private lateinit var history: CallHistory
    private lateinit var list: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private val names = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var observer: ContentObserver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp
        history = CallHistory(app.callLog)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.background))
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.section_calls)
            textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
            setPadding(dp(16), dp(16), dp(16), dp(8))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        root.addView(ScrollView(this).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        })
        setContentView(root)
        fitSystemBars(root)
    }

    override fun onResume() {
        super.onResume()
        val o = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) { render() }
        }
        observer = o
        runCatching { contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, o) }
        render()
    }

    override fun onPause() {
        observer?.let { contentResolver.unregisterContentObserver(it) }
        observer = null
        super.onPause()
    }

    private fun render() {
        try {
            Thread {
                val rows = history.recent()
                for (e in rows) if (e.name == null) nameOf(e.num)
                val simNames = HashMap<Int, String>()
                runCatching { app.sims.sims() }.getOrDefault(emptyList()).forEach { s ->
                    simNames[s.optInt("sub")] =
                        s.optString("label").takeIf { it.isNotBlank() } ?: s.optString("name")
                }
                main.post {
                    if (isFinishing) return@post
                    list.removeAllViews()
                    if (rows.isEmpty()) {
                        list.addView(label(getString(R.string.calls_empty), R.color.muted, 15f))
                        return@post
                    }
                    for (e in rows) list.addView(callRow(e, simNames))
                }
            }.start()
        } catch (t: Throwable) {
            CrashTrap.record("recentsActivity.render", t)
        }
    }

    private fun callRow(e: CallEntry, simNames: Map<Int, String>): View {
        val dir = callDirection(e.type)
        // The same flat list style as the inbox: a round avatar, then the name/time and detail.
        val display = e.name ?: nameOf(e.num) ?: e.num.ifEmpty { getString(R.string.unknown_caller) }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            if (e.num.isNotBlank()) setOnClickListener { NumberActions.show(this@RecentsActivity, e.num) }
        }
        row.addView(avatarCircle(display, e.num))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = display
            textSize = 16f; setTypeface(typeface, Typeface.BOLD)
            // A missed call is the one row the owner must not skim past: it takes the alarm colour.
            setTextColor(color(if (dir == CallDirection.MISSED) R.color.bad else R.color.text))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        top.addView(TextView(this).apply {
            text = whenText(e.date); textSize = 12f; setTextColor(color(R.color.muted))
        })
        texts.addView(top)
        row.addView(texts)
        val parts = ArrayList<String>()
        parts += getString(when (dir) {
            CallDirection.INCOMING -> R.string.calls_incoming
            CallDirection.OUTGOING -> R.string.calls_outgoing
            CallDirection.MISSED -> R.string.calls_missed
            CallDirection.OTHER -> R.string.calls_other
        })
        if (dir != CallDirection.MISSED && e.dur > 0) parts += formatCallDuration(e.dur)
        e.sub?.let { simNames[it] }?.takeIf { it.isNotBlank() }?.let { parts += it }
        texts.addView(TextView(this).apply {
            text = parts.joinToString(" · ")
            textSize = 13f
            setTextColor(color(if (dir == CallDirection.MISSED) R.color.bad else R.color.muted))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(4), 0, 0)
        })
        return row
    }

    private fun nameOf(number: String): String? {
        if (number.isBlank()) return null
        names[number]?.let { return it }
        val n = app.contacts.nameFor(number) ?: return null
        names[number] = n
        return n
    }

    /** Today: the time; yesterday: «yesterday» and the time; older: date and time. Locale-aware. */
    private fun whenText(t: Long): String {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(t))
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = t }
        fun sameDay(a: Calendar, b: Calendar) =
            a[Calendar.YEAR] == b[Calendar.YEAR] && a[Calendar.DAY_OF_YEAR] == b[Calendar.DAY_OF_YEAR]
        if (sameDay(now, then)) return time
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        if (sameDay(yesterday, then)) return getString(R.string.sms_yesterday) + " " + time
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun color(id: Int) = getColor(id)

    private fun label(t: String, colorId: Int, size: Float = 15f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color(colorId)); setPadding(0, dp(4), 0, dp(4))
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }
}
