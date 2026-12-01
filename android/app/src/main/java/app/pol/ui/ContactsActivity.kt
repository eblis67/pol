package app.pol.ui

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.pol.CrashTrap
import app.pol.PolApp
import app.pol.R
import app.pol.data.ContactChoice
import app.pol.data.filterChoices

/**
 * Pol's own Contacts: every name and number on the phone, from the same [app.pol.data.ContactsRepo]
 * the bridge syncs from, flattened and searched exactly the way the SMS composer's picker does
 * (see [filterChoices]) — one list, so the two never disagree. A tap offers calling or texting
 * the number (see [NumberActions]). Reading only; editing contacts stays with the phone's own
 * Contacts app and the clients.
 */
class ContactsActivity : Activity() {
    private lateinit var app: PolApp
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private val main = Handler(Looper.getMainLooper())
    private var allChoices: List<ContactChoice> = emptyList()
    private var loaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.background))
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.section_contacts)
            textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
            setPadding(dp(16), dp(16), dp(16), dp(8))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        search = EditText(this).apply {
            hint = getString(R.string.sms_search_hint); textSize = 15f
            setTextColor(color(R.color.text)); setHintTextColor(color(R.color.muted))
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(16).toFloat() }
            setPadding(dp(14), dp(10), dp(14), dp(10))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                marginStart = dp(16); marginEnd = dp(16); bottomMargin = dp(4)
            }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { renderList() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        root.addView(search)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        root.addView(ScrollView(this).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        // Reload every time the screen comes forward: a contact edited elsewhere (or just added)
        // is here when the owner looks, with no observer bookkeeping.
        Thread {
            val choices = runCatching {
                app.contacts.all(withPhotos = false)
                    .flatMap { c -> c.phones.map { p -> ContactChoice(c.name, p.n) } }
            }.getOrDefault(emptyList())
            main.post {
                if (isFinishing) return@post
                allChoices = choices
                loaded = true
                renderList()
            }
        }.start()
    }

    private fun renderList() {
        try {
            if (!loaded) return
            list.removeAllViews()
            val rows = filterChoices(allChoices, search.text?.toString().orEmpty())
            if (rows.isEmpty()) {
                list.addView(label(getString(R.string.contacts_empty), R.color.muted, 15f))
                return
            }
            for (c in rows.take(200)) list.addView(contactRow(c))
        } catch (t: Throwable) {
            CrashTrap.record("contactsActivity.render", t)
        }
    }

    private fun contactRow(c: ContactChoice): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(16).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        addView(TextView(this@ContactsActivity).apply {
            text = c.name; textSize = 15f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.text)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        addView(TextView(this@ContactsActivity).apply {
            text = c.number; textSize = 13f; setTextColor(color(R.color.muted))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        setOnClickListener { NumberActions.show(this@ContactsActivity, c.number) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun color(id: Int) = getColor(id)

    private fun label(t: String, colorId: Int, size: Float = 15f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color(colorId)); setPadding(0, dp(4), 0, dp(4))
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }
}
