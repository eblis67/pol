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
import android.provider.Telephony
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.pol.CrashTrap
import app.pol.PolApp
import app.pol.R
import app.pol.core.Sms
import app.pol.data.ContactChoice
import app.pol.data.SmsInbox
import app.pol.data.SmsNotify
import app.pol.data.SmsThread
import app.pol.data.filterChoices
import app.pol.data.normalizeRecipient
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
 *
 * A third mode composes a brand-new text («پیامک جدید» on the list, and where sms:/smsto: links
 * land): a typed number or a contact pick, the message, and — on a two-SIM phone — the SIM to
 * send from. Sending rides SmsRepo.send like every other text, then opens the conversation.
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
    /** Numbers already known to have no contact, so [nameOf] never re-asks the provider for them. */
    private val nameMisses = java.util.Collections.newSetFromMap(
        java.util.concurrent.ConcurrentHashMap<String, Boolean>())
    private var observer: ContentObserver? = null

    // Thread paging. First paint is only the newest PAGE_SIZE messages: a bulk sender's
    // history is hundreds of messages, and building a view per message for all of them
    // before first paint was the thread screen's long spinner (2026-12-06, second round —
    // the coalescing had already removed the repeat loads; the load itself was the cost).
    // Older pages prepend on demand (the «پیام‌های قدیمی‌تر» button); the window the screen
    // has paged in is what provider-change reloads refresh.
    private var windowFloor = -1L
    private var hasOlder = false
    private var olderLoading = false
    private var shownMsgs: List<Sms> = emptyList()
    private var olderBtn: Button? = null

    // Render coalescing. A provider change used to start a full reload per change, and the
    // screen's own mark-read changed the provider again, so opening a conversation reloaded
    // itself several times over — the list sat blank until one whole cycle ran through, and
    // the phone ran hot doing it (2026-12-06). Now changes within RENDER_DEBOUNCE_MS collapse
    // into one load, a change during a load queues exactly one follow-up, and a load whose
    // data matches what is already on screen (e.g. only the read flags this screen just set)
    // is not rebuilt at all.
    private var firstLoadDone = false
    private var loadInFlight = false
    private var loadQueued = false
    private var renderTimerPending = false
    /** Generation of the load now running: a load whose thread never returns (a provider
     *  query stuck) is abandoned by the watchdog, and its late result must not land on a
     *  newer load's screen — or clear the newer load's in-flight flag. */
    private var loadGen = 0
    private var loadWatchdog: Runnable? = null
    private var scrollOnNextLoad = false
    private var progress: ProgressBar? = null
    /** Highest incoming id this screen has already marked read: its own mark must not re-mark. */
    private var selfMarkedUpTo = -1L
    /** What the thread screen shows, as (id, box) pairs: read flags are not in it, so a load
     *  whose only delta is read flags compares equal and is skipped. */
    private var threadSig: List<Pair<Long, Int>>? = null
    /** What the list screen shows, one string per conversation (id, newest date, unread, address). */
    private var listSig: List<String>? = null
    private val pendingRender = Runnable {
        renderTimerPending = false
        startLoad()
    }

    // Compose mode state.
    private var compose = false
    private var prefillBody = ""
    private var toInput: EditText? = null
    private var chosenSub: Int? = null
    private var pickerBox: LinearLayout? = null
    private var pickerList: LinearLayout? = null
    private var allChoices: List<ContactChoice>? = null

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
        // A conversation's title stands on its own: the labelled "Back" chip the header used
        // to carry is gone (1.4.11, the owner's call). The system Back button is the way back —
        // the list is a separate instance underneath this one (standard launch mode — see the
        // manifest note), so finishing here returns to it.
        root.addView(title)
        if (!compose && threadId < 0) root.addView(newMessageButton())
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        scroll = ScrollView(this).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        root.addView(scroll)
        if (compose) {
            title.text = getString(R.string.sms_new)
            buildComposeForm()
            root.addView(composeSendRow())
        } else if (threadId >= 0) {
            root.addView(replyRow())
        }
        setContentView(root)
        fitSystemBars(root)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
        // The screens are built in onCreate; if an intent is ever re-delivered to a running
        // instance, rebuild the full screen for the conversation (or composer) it names.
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
        main.removeCallbacks(pendingRender)
        renderTimerPending = false
        loadWatchdog?.let { main.removeCallbacks(it); loadWatchdog = null }
        super.onPause()
    }

    private fun readExtras(i: Intent?) {
        threadId = i?.getLongExtra(EXTRA_THREAD, -1) ?: -1
        addr = i?.getStringExtra(EXTRA_ADDR) ?: ""
        compose = i?.getBooleanExtra(EXTRA_COMPOSE, false) ?: false
        if (compose) {
            threadId = -1
            addr = i?.getStringExtra(EXTRA_TO) ?: addr
            prefillBody = i?.getStringExtra(EXTRA_BODY) ?: ""
        }
    }

    // ------------------------------------------------------------------ rendering

    /** Asks for a reload of what is on screen, coalesced (see the fields above): bursts of
     *  provider changes become one load, and a change during a load queues one follow-up. */
    private fun render() {
        // The composer is a form the owner is typing into; a provider change must not rebuild it.
        if (compose) return
        if (loadInFlight) { loadQueued = true; return }
        if (renderTimerPending) return
        renderTimerPending = true
        main.postDelayed(pendingRender, if (firstLoadDone) RENDER_DEBOUNCE_MS else 0L)
    }

    private fun startLoad() {
        if (isFinishing || compose) return
        if (loadInFlight) { loadQueued = true; return }
        loadInFlight = true
        if (!firstLoadDone) showProgress()
        val tid = threadId
        val gen = ++loadGen
        if (tid >= 0) title.text = nameOf(addr) ?: addr else title.text = getString(R.string.section_messages)
        // A load whose thread never returns (a provider query stuck) used to spin for ever:
        // the spinner stayed, every later change queued behind the stuck flag, and nothing
        // ever painted (2026-12-08: over a minute on loading, nothing at all). After
        // LOAD_TIMEOUT_MS the stuck load is abandoned and the screen offers a retry instead.
        loadWatchdog?.let { main.removeCallbacks(it) }
        val w = Runnable {
            if (!loadInFlight || gen != loadGen) return@Runnable
            CrashTrap.record("smsActivity.loadTimeout", RuntimeException("SMS load did not return in 20 s"))
            loadGen++   // the stuck load's late result is stale now
            loadInFlight = false
            hideProgress()
            showLoadRetry()
        }
        loadWatchdog = w
        main.postDelayed(w, LOAD_TIMEOUT_MS)
        Thread {
            try {
                if (tid >= 0) loadThread(tid, gen) else loadList(gen)
            } catch (t: Throwable) {
                CrashTrap.record("smsActivity.load", t)
                main.post { if (gen == loadGen) { hideProgress(); loadDone() } }
            }
        }.start()
    }

    private fun loadDone() {
        loadInFlight = false
        loadWatchdog?.let { main.removeCallbacks(it); loadWatchdog = null }
        if (loadQueued) { loadQueued = false; render() }
    }

    /** What the screen shows when a load never returned: the stall, and a retry — never a spinner for ever. */
    private fun showLoadRetry() {
        list.removeAllViews()
        list.addView(label(getString(R.string.sms_load_slow), R.color.warn, 15f))
        list.addView(Button(this).apply {
            text = getString(R.string.sms_retry); isAllCaps = false
            setTextColor(color(R.color.background))
            background = GradientDrawable().apply { setColor(color(R.color.accent)); cornerRadius = dp(24).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-2, dp(42)).apply { topMargin = dp(8) }
            setOnClickListener { list.removeAllViews(); startLoad() }
        })
    }

    private fun showProgress() {
        if (progress != null || list.childCount > 0) return
        val p = ProgressBar(this).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(48)
            }
        }
        progress = p
        list.addView(p)
    }

    private fun hideProgress() {
        progress?.let { list.removeView(it) }
        progress = null
    }

    private fun loadList(gen: Int) {
        val rows = inbox.threads()
        // Every name the list needs, resolved in ONE pass over the contacts' numbers
        // (ContactsRepo.namesFor). This used to call nameOf per conversation — a separate
        // PhoneLookup provider round-trip each, up to 200 of them before first paint.
        // Misses are remembered too, so the row building below never re-asks either.
        val missing = rows.map { it.addr }
            .filter { it.isNotBlank() && names[it] == null && it !in nameMisses }.distinct()
        if (missing.isNotEmpty()) {
            val found = app.contacts.namesFor(missing)
            for (num in missing) {
                val n = found[num]
                if (n != null) names[num] = n else nameMisses.add(num)
            }
        }
        val sig = rows.map { "${it.thread}|${it.date}|${it.unread}|${it.addr}" }
        main.post {
            if (gen != loadGen) return@post   // abandoned by the watchdog; a newer load owns the screen
            if (threadId >= 0 || compose || isFinishing) { loadDone(); return@post }
            hideProgress()
            firstLoadDone = true
            if (sig != listSig) {
                listSig = sig
                list.removeAllViews()
                if (rows.isEmpty()) {
                    list.addView(label(getString(R.string.sms_empty), R.color.muted, 15f))
                } else {
                    for (r in rows) list.addView(threadRow(r))
                }
            }
            loadDone()
        }
    }

    private fun threadRow(r: SmsThread): View {
        // Google Messages' list style: a flat row on the plain ground — a round avatar, the
        // name and time on top, the snippet under it, and the unread count as a blue badge.
        val display = nameOf(r.addr) ?: r.addr
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            setOnClickListener {
                startActivity(Intent(this@SmsActivity, SmsActivity::class.java)
                    .putExtra(EXTRA_THREAD, r.thread).putExtra(EXTRA_ADDR, r.addr))
            }
        }
        row.addView(avatarCircle(display, r.addr))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = display; textSize = 16f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.text)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        top.addView(TextView(this).apply {
            text = whenText(r.date); textSize = 12f; setTextColor(color(R.color.muted))
        })
        texts.addView(top)
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(TextView(this).apply {
            text = r.snippet.replace('\n', ' '); textSize = 14f
            // An unread conversation stands out the way Google Messages shows it: darker, bold.
            if (r.unread > 0) { setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text)) }
            else setTextColor(color(R.color.muted))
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
        texts.addView(bottom)
        row.addView(texts)
        return row
    }

    private fun loadThread(tid: Long, gen: Int) {
        // The window this screen shows: on the first load only the newest page (one extra
        // row tells whether older history exists); afterwards, everything from the paged-in
        // floor to the newest — so a provider change never shrinks what is on screen, and a
        // history the owner has not asked for is never loaded or built at all.
        val msgs: List<Sms>
        if (windowFloor < 0) {
            val page = inbox.latest(tid, PAGE_SIZE + 1)
            hasOlder = page.size > PAGE_SIZE
            msgs = if (hasOlder) page.drop(1) else page
            if (msgs.isNotEmpty()) windowFloor = msgs.first().id
        } else {
            msgs = inbox.window(tid, windowFloor)
        }
        // Reading here is reading, full stop: mark the conversation read in the provider (the
        // hub's mirror then clears the iPhone's badge). It happens HERE, on the load thread,
        // before the rebuild below is posted: the provider writes notify this screen's own
        // observer, and inside the load's coalescing that costs at most one follow-up load —
        // which then finds nothing unread and a screen already showing this data, and skips
        // its rebuild (read flags are not part of the signature). Marking from the rebuild,
        // as before, started a fresh full reload for every write instead. The mark goes up
        // to the thread's newest id — which the window always includes — so unread rows
        // below the paged-in floor are marked too, exactly as the old full load did.
        val unread = msgs.filter { it.box == 1 && !it.read }
        if (unread.isNotEmpty()) {
            val upTo = msgs.maxOf { it.id }
            if (upTo > selfMarkedUpTo) {
                selfMarkedUpTo = upTo
                app.sms.markRead(tid, upTo)
            }
        }
        val sig = msgs.map { it.id to it.box }
        main.post {
            if (gen != loadGen) return@post   // abandoned by the watchdog; a newer load owns the screen
            if (threadId != tid || isFinishing) { loadDone(); return@post }
            hideProgress()
            val first = !firstLoadDone
            firstLoadDone = true
            replySub = msgs.lastOrNull { it.box == 1 && it.sub != null }?.sub
                ?: msgs.lastOrNull { it.sub != null }?.sub
            if (sig != threadSig) {
                threadSig = sig
                shownMsgs = msgs
                list.removeAllViews()
                olderBtn = null
                if (hasOlder) list.addView(olderButton().also { olderBtn = it })
                if (msgs.isEmpty()) {
                    list.addView(label(getString(R.string.sms_empty), R.color.muted, 15f))
                } else {
                    for (m in msgs) list.addView(bubble(m))
                    // To the newest message when the conversation opens (and after sending
                    // a reply), not on every reload while the owner is reading back.
                    if (first || scrollOnNextLoad) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                }
            }
            scrollOnNextLoad = false
            SmsNotify.cancel(app, tid)
            loadDone()
        }
    }

    /** The «پیام‌های قدیمی‌تر» button at the top of a long conversation: one more page of
     *  history per tap, until the beginning of the thread. */
    private fun olderButton(): Button = Button(this).apply {
        text = getString(R.string.sms_load_older); isAllCaps = false; textSize = 14f
        setTextColor(color(R.color.text))
        background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(20).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(10) }
        setOnClickListener { loadOlder() }
    }

    /**
     * Prepends the next page of older messages above the ones on screen, keeping the
     * reading position: the new rows are inserted under the button, then the scroll offset
     * grows by exactly the height they added above it. The signature is extended to the new
     * window, so the next provider-change reload sees the same data and rebuilds nothing.
     */
    private fun loadOlder() {
        if (olderLoading || !hasOlder || threadId < 0 || windowFloor < 0) return
        olderLoading = true
        olderBtn?.isEnabled = false
        val tid = threadId
        val floor = windowFloor
        Thread {
            val page = try {
                inbox.pageBefore(tid, floor, PAGE_SIZE + 1)
            } catch (t: Throwable) {
                CrashTrap.record("smsActivity.loadOlder", t)
                emptyList()
            }
            main.post {
                olderLoading = false
                if (threadId != tid || isFinishing) return@post
                val more = page.size > PAGE_SIZE
                val older = if (more) page.drop(1) else page
                hasOlder = more
                if (older.isEmpty()) {
                    if (!hasOlder) { olderBtn?.let { list.removeView(it) }; olderBtn = null }
                    else olderBtn?.isEnabled = true
                    return@post
                }
                windowFloor = older.first().id
                shownMsgs = older + shownMsgs
                threadSig = shownMsgs.map { it.id to it.box }
                val btn = olderBtn
                val insertAt = if (btn != null && btn.parent === list) 1 else 0
                val oldY = scroll.scrollY
                val oldH = list.height
                older.forEachIndexed { i, m -> list.addView(bubble(m), insertAt + i) }
                if (!hasOlder && btn != null) { list.removeView(btn); olderBtn = null }
                else btn?.isEnabled = true
                list.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        list.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        scroll.scrollTo(0, oldY + (list.height - oldH))
                    }
                })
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
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                // Google Messages' bubbles: received in the soft grey container, sent in pale
                // blue with dark text (deep blue with pale text at night).
                setColor(color(if (incoming) R.color.surface else R.color.bubble_out))
                cornerRadius = dp(20).toFloat()
            }
        }
        b.addView(TextView(this).apply {
            text = m.body; textSize = 15f
            setTextColor(color(if (incoming) R.color.text else R.color.bubble_out_text))
            maxWidth = (resources.displayMetrics.widthPixels * 0.78).toInt()
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        b.addView(TextView(this).apply {
            text = whenText(m.date); textSize = 11f
            setTextColor(color(if (incoming) R.color.muted else R.color.bubble_out_text))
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
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(24).toFloat() }
            setPadding(dp(16), dp(10), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            maxLines = 4
        }
        input = edit
        row.addView(edit)
        row.addView(Button(this).apply {
            text = getString(R.string.sms_send); isAllCaps = false
            setTextColor(color(R.color.background))
            background = GradientDrawable().apply { setColor(color(R.color.accent)); cornerRadius = dp(24).toFloat() }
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
                    scrollOnNextLoad = true
                    render()
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ compose

    private fun newMessageButton(): View = Button(this).apply {
        text = getString(R.string.sms_new); isAllCaps = false; textSize = 15f
        setTextColor(color(R.color.background))
        background = GradientDrawable().apply { setColor(color(R.color.accent)); cornerRadius = dp(24).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(46)).apply {
            marginStart = dp(16); marginEnd = dp(16); bottomMargin = dp(4)
        }
        setOnClickListener {
            startActivity(Intent(this@SmsActivity, SmsActivity::class.java).putExtra(EXTRA_COMPOSE, true))
        }
    }

    private fun field(hintId: Int, phone: Boolean = false): EditText = EditText(this).apply {
        hint = getString(hintId); textSize = 15f
        setTextColor(color(R.color.text)); setHintTextColor(color(R.color.muted))
        background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(20).toFloat() }
        setPadding(dp(16), dp(12), dp(16), dp(12))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        if (phone) inputType = InputType.TYPE_CLASS_PHONE
    }

    private fun buildComposeForm() {
        val to = field(R.string.sms_to_hint, phone = true)
        if (addr.isNotBlank()) to.setText(addr)
        toInput = to
        list.addView(to)
        list.addView(Button(this).apply {
            text = getString(R.string.sms_pick_contact); isAllCaps = false; textSize = 14f
            setTextColor(color(R.color.text))
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(20).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(10) }
            setOnClickListener { togglePicker() }
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        pickerBox = box
        list.addView(box)
        buildSimPicker()
    }

    private fun togglePicker() {
        val box = pickerBox ?: return
        if (box.visibility == View.VISIBLE) { box.visibility = View.GONE; return }
        box.visibility = View.VISIBLE
        if (box.childCount > 0) return
        val search = field(R.string.sms_search_hint)
        box.addView(search)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pickerList = results
        box.addView(results)
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { renderPicker(s?.toString().orEmpty()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        val cached = allChoices
        if (cached != null) {
            renderPicker("")
        } else Thread {
            val loaded = runCatching {
                app.contacts.all(withPhotos = false)
                    .flatMap { c -> c.phones.map { p -> ContactChoice(c.name, p.n) } }
            }.getOrDefault(emptyList())
            allChoices = loaded
            main.post { if (!isFinishing) renderPicker(search.text?.toString().orEmpty()) }
        }.start()
    }

    private fun renderPicker(query: String) {
        val results = pickerList ?: return
        val choices = allChoices ?: return
        results.removeAllViews()
        for (c in filterChoices(choices, query).take(60)) {
            results.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(20).toFloat() }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
                addView(TextView(this@SmsActivity).apply {
                    text = c.name; textSize = 15f; setTypeface(typeface, Typeface.BOLD)
                    setTextColor(color(R.color.text)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
                addView(TextView(this@SmsActivity).apply {
                    text = c.number; textSize = 13f; setTextColor(color(R.color.muted))
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
                setOnClickListener {
                    toInput?.setText(c.number)
                    pickerBox?.visibility = View.GONE
                }
            })
        }
    }

    /**
     * The SIM to send from, only when the phone has more than one: radio rows named the way the
     * rest of Pol names SIMs (the owner's label while the labels feature is on, else the carrier
     * name), starting from the phone's default SMS SIM — the same resolution SmsRepo.send falls
     * back to when no SIM is chosen here.
     */
    private fun buildSimPicker() {
        Thread {
            val sims = runCatching { app.sims.sims() }.getOrDefault(emptyList())
            if (sims.size < 2) return@Thread
            val subs = sims.map { it.optInt("sub") }
            val fallback = runCatching { app.sims.resolveSub(null, forSms = true) }.getOrNull()
            main.post {
                if (isFinishing || !compose) return@post
                list.addView(label(getString(R.string.sms_send_from), R.color.muted, 13f))
                val group = RadioGroup(this).apply {
                    orientation = RadioGroup.VERTICAL; setPadding(0, dp(2), 0, dp(6))
                }
                sims.forEachIndexed { i, s ->
                    val sub = s.optInt("sub")
                    val name = s.optString("label").takeIf { it.isNotBlank() } ?: s.optString("name")
                    group.addView(RadioButton(this).apply {
                        id = View.generateViewId(); text = name; textSize = 15f; setTextColor(color(R.color.text))
                        isChecked = sub == (fallback ?: subs.firstOrNull())
                        if (isChecked) chosenSub = sub
                        setOnClickListener { chosenSub = sub }
                    })
                    if (i == 0 && fallback == null) chosenSub = sub
                }
                list.addView(group)
            }
        }.start()
    }

    private fun composeSendRow(): View {
        val row = replyRow()
        // replyRow wires its button to sendReply(); the composer's button sends the new text.
        val edit = input
        if (prefillBody.isNotBlank()) edit?.setText(prefillBody)
        val sendBtn = (row as LinearLayout).getChildAt(1) as Button
        sendBtn.setOnClickListener { sendNew() }
        return row
    }

    private fun sendNew() {
        val to = normalizeRecipient(toInput?.text?.toString().orEmpty())
        if (to.isEmpty()) {
            Toast.makeText(this, R.string.sms_need_number, Toast.LENGTH_LONG).show()
            return
        }
        val body = input?.text?.toString()?.trim().orEmpty()
        if (body.isEmpty()) {
            Toast.makeText(this, R.string.sms_need_body, Toast.LENGTH_LONG).show()
            return
        }
        val sub = chosenSub
        Thread {
            val err = app.sms.send(to, body, sub, 0)
            main.post {
                if (err != null) {
                    Toast.makeText(this, R.string.sms_send_failed, Toast.LENGTH_LONG).show()
                } else {
                    openThread(to)
                }
            }
        }.start()
    }

    /** After a successful send, land in the conversation it belongs to. */
    private fun openThread(to: String) {
        Thread {
            val tid = runCatching { Telephony.Threads.getOrCreateThreadId(this, to) }.getOrDefault(-1L)
            main.post {
                if (isFinishing) return@post
                if (tid >= 0) {
                    // The conversation opens as its own instance on top; finish the composer
                    // underneath it, so Back from the conversation lands on the list and not
                    // on this half-written form.
                    startActivity(Intent(this, SmsActivity::class.java)
                        .putExtra(EXTRA_THREAD, tid).putExtra(EXTRA_ADDR, to))
                    finish()
                } else {
                    finish()
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ helpers

    private fun nameOf(number: String): String? {
        if (number.isBlank()) return null
        names[number]?.let { return it }
        if (number in nameMisses) return null
        val n = app.contacts.nameFor(number)
        if (n == null) nameMisses.add(number) else names[number] = n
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
        /** Provider changes closer together than this are loaded as one (see render()). */
        const val RENDER_DEBOUNCE_MS = 300L
        /** Messages per page in a conversation: the first paint, and each «older» tap. */
        const val PAGE_SIZE = 100
        /** A load that has not returned by then is abandoned for a retry (see [startLoad]). */
        const val LOAD_TIMEOUT_MS = 20_000L
        const val EXTRA_THREAD = "sms_thread"
        const val EXTRA_ADDR = "sms_addr"
        const val EXTRA_COMPOSE = "sms_compose"
        const val EXTRA_TO = "sms_to"
        const val EXTRA_BODY = "sms_body"
    }
}
