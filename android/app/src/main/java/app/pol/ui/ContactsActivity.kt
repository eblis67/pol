package app.pol.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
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
import app.pol.core.Contact
import app.pol.core.numberKey
import app.pol.core.Phone as PhoneEntry

/**
 * Pol's own Contacts: every name and number on the phone, from the same [app.pol.data.ContactsRepo]
 * the bridge syncs from, searched the way the SMS composer's picker searches (see
 * [app.pol.data.filterChoices]) — one store, so the screens never disagree. A tap offers calling
 * or texting the number (see [NumberActions]) and the contact actions: edit (in
 * [ContactEditActivity]), block / unblock and delete, all writing to the same store, so a change
 * made here lands on the iPhone like a change made anywhere else (the hub re-syncs the clients).
 */
class ContactsActivity : Activity() {
    private lateinit var app: PolApp
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private lateinit var permRow: TextView
    private val main = Handler(Looper.getMainLooper())
    private var all: List<Contact> = emptyList()
    private var blockedKeys: Set<String> = emptySet()
    private var loaded = false

    /** One list row: a contact and the number it was tapped through. */
    private data class Row(val contact: Contact, val phone: PhoneEntry)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.background))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(8))
        }
        header.addView(TextView(this).apply {
            text = getString(R.string.section_contacts)
            textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(color(R.color.text))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        header.addView(Button(this).apply {
            text = getString(R.string.contacts_new)
            setOnClickListener {
                startActivity(Intent(this@ContactsActivity, ContactEditActivity::class.java)
                    .putExtra(ContactEditActivity.EXTRA_ID, -1L))
            }
        })
        root.addView(header)
        permRow = TextView(this).apply {
            text = getString(R.string.contacts_perm_needed)
            textSize = 14f; setTextColor(color(R.color.warn))
            setPadding(dp(16), dp(6), dp(16), dp(6))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            visibility = View.GONE
            setOnClickListener {
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS), 7)
            }
        }
        root.addView(permRow)
        search = EditText(this).apply {
            hint = getString(R.string.sms_search_hint); textSize = 15f
            setTextColor(color(R.color.text)); setHintTextColor(color(R.color.muted))
            background = GradientDrawable().apply { setColor(color(R.color.surface)); cornerRadius = dp(24).toFloat() }
            setPadding(dp(16), dp(12), dp(16), dp(12))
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
        fitSystemBars(root)
    }

    override fun onResume() {
        super.onResume()
        refreshPermRow()
        // Reload every time the screen comes forward: a contact edited elsewhere (or just added)
        // is here when the owner looks, with no observer bookkeeping.
        load()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshPermRow()
    }

    private fun refreshPermRow() {
        permRow.visibility =
            if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) View.VISIBLE else View.GONE
    }

    private fun load() {
        Thread {
            val contacts = runCatching { app.contacts.all(withPhotos = false) }.getOrDefault(emptyList())
            val blocked = runCatching { app.lists.blocked().map { numberKey(it) }.toSet() }.getOrDefault(emptySet())
            main.post {
                if (isFinishing) return@post
                all = contacts
                blockedKeys = blocked
                loaded = true
                renderList()
            }
        }.start()
    }

    /** The composer's filter (filterChoices), over rows that keep their contact. */
    private fun filtered(): List<Row> {
        val q = search.text?.toString().orEmpty().trim()
        val rows = all.flatMap { c -> c.phones.map { p -> Row(c, p) } }
        if (q.isEmpty()) return rows
        val key = numberKey(q)
        return rows.filter { r ->
            r.contact.name.contains(q, ignoreCase = true) || (key.isNotEmpty() && numberKey(r.phone.n) == key)
        }
    }

    private fun renderList() {
        try {
            if (!loaded) return
            list.removeAllViews()
            val rows = filtered()
            if (rows.isEmpty()) {
                list.addView(label(getString(R.string.contacts_empty), R.color.muted, 15f))
                return
            }
            for (r in rows.take(200)) list.addView(contactRow(r))
        } catch (t: Throwable) {
            CrashTrap.record("contactsActivity.render", t)
        }
    }

    private fun contactRow(r: Row): View = LinearLayout(this).apply {
        // The same flat list style as the inbox: a round avatar, then the name and number.
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, dp(8))
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        addView(avatarCircle(r.contact.name, r.phone.n))
        val texts = LinearLayout(this@ContactsActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        texts.addView(TextView(this@ContactsActivity).apply {
            text = r.contact.name; textSize = 15f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.text)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        texts.addView(TextView(this@ContactsActivity).apply {
            text = r.phone.n; textSize = 13f; setTextColor(color(R.color.muted))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        if (numberKey(r.phone.n) in blockedKeys) {
            texts.addView(TextView(this@ContactsActivity).apply {
                text = getString(R.string.contacts_blocked); textSize = 12f; setTextColor(color(R.color.warn))
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            })
        }
        addView(texts)
        setOnClickListener { showActions(r) }
    }

    private fun showActions(r: Row) {
        val c = r.contact
        val blocked = c.phones.any { numberKey(it.n) in blockedKeys }
        val labels = arrayOf(
            getString(R.string.action_call),
            getString(R.string.action_sms),
            getString(R.string.action_edit),
            getString(if (blocked) R.string.contacts_unblock else R.string.contacts_block),
            getString(R.string.contacts_delete),
        )
        AlertDialog.Builder(this).setTitle(c.name).setItems(labels) { _, which ->
            when (which) {
                0 -> NumberActions.call(this, r.phone.n)
                1 -> NumberActions.openSms(this, r.phone.n)
                2 -> startActivity(Intent(this, ContactEditActivity::class.java)
                    .putExtra(ContactEditActivity.EXTRA_ID, c.id))
                3 -> setBlocked(c, !blocked)
                4 -> confirmDelete(c)
            }
        }.show()
    }

    /** Blocks or unblocks every number of the contact, in the same lists the bridge syncs. */
    private fun setBlocked(c: Contact, on: Boolean) {
        Thread {
            runCatching { c.phones.forEach { app.lists.setBlocked(it.n, on) } }
            app.hubOrNull?.notifyListsChanged()
            main.post { if (!isFinishing) load() }
        }.start()
    }

    private fun confirmDelete(c: Contact) {
        AlertDialog.Builder(this)
            .setTitle(c.name)
            .setMessage(R.string.contacts_delete_confirm)
            .setPositiveButton(R.string.contacts_delete_action) { _, _ ->
                Thread {
                    val err = runCatching { app.contacts.delete(c.id) }.getOrElse { it.message ?: "delete refused" }
                    main.post {
                        if (isFinishing) return@post
                        if (err == null) {
                            Toast.makeText(this, R.string.contacts_deleted, Toast.LENGTH_SHORT).show()
                            app.hubOrNull?.notifyContactsChanged()
                            load()
                        } else {
                            Toast.makeText(this, getString(R.string.contacts_not_saved, err), Toast.LENGTH_LONG).show()
                        }
                    }
                }.start()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun color(id: Int) = getColor(id)

    private fun label(t: String, colorId: Int, size: Float = 15f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color(colorId)); setPadding(0, dp(4), 0, dp(4))
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }
}
