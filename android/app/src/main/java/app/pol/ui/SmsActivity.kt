package app.pol.ui

import android.app.Activity
import android.content.Intent
import android.database.ContentObserver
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.pol.CrashTrap
import app.pol.PolApp
import app.pol.R
import app.pol.core.Sms
import app.pol.data.SmsInbox
import app.pol.data.SmsNotify
import app.pol.data.SmsThread
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * Pol's own inbox: the conversation list and one conversation's messages, read from the same
 * Telephony provider the bridge syncs from. Pol holding the SMS role makes this the phone's
 * messaging home; without the role the same screens still read (READ_SMS) and send, only the
 * storing of incoming texts stays with the other app, exactly as before.
 *
 * Opening a conversation marks it read in the provider; the provider change reaches the hub's
 * unread mirror through SmsRepo's observer, so the iPhone's badge clears just as if the text had
 * been read on the iPhone itself.
 */
class SmsActivity : Activity() {
    private lateinit var app: PolApp
    private lateinit var inbox: SmsInbox
    private lateinit var scroll: ScrollView
    private lateinit var list: LinearLayout
    private lateinit var title: TextView
    private var input: EditText? = null
    private val main = Handler(Looper.getMainLooper())
    private var threadId: Long = -1
    private var addr: String = ""
    private var replySub: Int? = null
    private val names = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var observer: ContentObserver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp
        inbox = SmsInbox(app.sms)
        readExtras(intent)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.background))
        }
        title = TextView(this).apply {
            textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
            setPadding(dp(16), dp(16), dp(16), dp(8))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        root.addView(title)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        scroll = ScrollView(this).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        root.addView(scroll)
        if (threadId >= 0) root.addView(replyRow())
        setContentView(root)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
        // The reply row is built in onCreate; a notification tap into an already-open list needs
        // the full screen rebuilt for the conversation it names.
        recreate()
    }

    override fun onResume() {
        super.onResume()
        val o = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) { render() }
        }
        observer = o
        contentResolver.registerContentObserver(Uri.parse("content://sms"), true, o)
        render()
    }

    override fun onPause() {
        observer?.let { contentResolver.unregisterContentObserver(it) }
        observer = null
        super.onPause()
    }

    private fun readExtras(i: Intent?) {
        threadId = i?.getLongExtra(EXTRA_THREAD, -1) ?: -1
        addr = i?.getStringExtra(EXTRA_ADDR) ?: ""
    }

    // ------------------------------------------------------------------ rendering

    private fun render() {
        try {
            if (threadId >= 0) renderThread() else renderList()
        } catch (t: Throwable) {
            CrashTrap.record("smsActivity.render", t)
        }
    }

    private fun renderList() {
        title.text = getString(R.string.section_messages)
        Thread {
            val rows = inbox.threads()
            for (r in rows) nameOf(r.addr)
            main.post {
                if (threadId >= 0 || isFinishing) return@post
                list.removeAllViews()
                if (rows.isEmpty()) {
                    list.addView(label(getString(R.string.sms_empty), R.color.muted, 15f))
                    return@post
                }
                for (r in rows) list.addView(threadRow(r))
            }
        }.start()
    }

    private fun threadRow(r: SmsThread): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(16).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
            setOnClickListener {
                startActivity(Intent(this@SmsActivity, SmsActivity::class.java)
                    .putExtra(EXTRA_THREAD, r.thread).putExtra(EXTRA_ADDR, r.addr))
            }
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = nameOf(r.addr) ?: r.addr; textSize = 16f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.text)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        top.addView(TextView(this).apply {
            text = whenText(r.date); textSize = 12f; setTextColor(color(R.color.muted))
        })
        row.addView(top)
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(TextView(this).apply {
            text = r.snippet.replace('\n', ' '); textSize = 14f; setTextColor(color(R.color.muted))
            maxLines = 2; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        if (r.unread > 0) bottom.addView(TextView(this).apply {
            text = r.unread.toString(); textSize = 12f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.background)); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color(R.color.accent)) }
            minWidth = dp(24); minHeight = dp(24); setPadding(dp(6), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) }
        })
        row.addView(bottom)
        return row
    }

    private fun renderThread() {
        title.text = nameOf(addr) ?: addr
        Thread {
            val msgs = inbox.messages(threadId)
            main.post {
                if (threadId < 0 || isFinishing) return@post
                list.removeAllViews()
                replySub = msgs.lastOrNull { it.box == 1 && it.sub != null }?.sub
                    ?: msgs.lastOrNull { it.sub != null }?.sub
                if (msgs.isEmpty()) {
                    list.addView(label(getString(R.string.sms_empty), R.color.muted, 15f))
                    return@post
                }
                for (m in msgs) list.addView(bubble(m))
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                // Reading here is reading, full stop: mark the conversation read in the provider
                // (the hub's mirror then clears the iPhone's badge) and drop its notification.
                val unread = msgs.filter { it.box == 1 && !it.read }
                if (unread.isNotEmpty()) {
                    val upTo = unread.maxOf { it.id }
                    Thread { app.sms.markRead(threadId, upTo) }.start()
                }
                SmsNotify.cancel(app, threadId)
            }
        }.start()
    }

    private fun bubble(m: Sms): View {
        val incoming = m.box == 1
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (incoming) Gravity.START else Gravity.END
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }
        val b = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(color(if (incoming) R.color.surface else R.color.accent))
                cornerRadius = dp(16).toFloat()
            }
        }
        b.addView(TextView(this).apply {
            text = m.body; textSize = 15f
            setTextColor(color(if (incoming) R.color.text else R.color.background))
            maxWidth = (resources.displayMetrics.widthPixels * 0.78).toInt()
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        b.addView(TextView(this).apply {
            text = whenText(m.date); textSize = 11f
            setTextColor(color(if (incoming) R.color.muted else R.color.background))
            setPadding(0, dp(4), 0, 0)
            gravity = Gravity.END
        })
        wrap.addView(b)
        return wrap
    }

    private fun replyRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        val edit = EditText(this).apply {
            hint = getString(R.string.sms_reply_hint); textSize = 15f
            setTextColor(color(R.color.text)); setHintTextColor(color(R.color.muted))
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(20).toFloat() }
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            maxLines = 4
        }
        input = edit
        row.addView(edit)
        row.addView(Button(this).apply {
            text = getString(R.string.sms_send); isAllCaps = false
            setTextColor(color(R.color.background))
            background = GradientDrawable().apply { setColor(color(R.color.accent)); cornerRadius = dp(20).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-2, dp(42)).apply { marginStart = dp(8) }
            setPadding(dp(18), 0, dp(18), 0)
            setOnClickListener { sendReply() }
        })
        return row
    }

    private fun sendReply() {
        val body = input?.text?.toString()?.trim().orEmpty()
        if (body.isEmpty() || addr.isBlank()) return
        val to = addr; val sub = replySub
        Thread {
            val err = app.sms.send(to, body, sub, 0)
            main.post {
                if (err != null) {
                    Toast.makeText(this, R.string.sms_send_failed, Toast.LENGTH_LONG).show()
                } else {
                    input?.setText("")
                    render()
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ helpers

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

    companion object {
        const val EXTRA_THREAD = "sms_thread"
        const val EXTRA_ADDR = "sms_addr"
    }
}
