package app.pol.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.pol.PolApp
import app.pol.R
import app.pol.core.Contact
import app.pol.core.Phone as PhoneEntry

/**
 * Pol's own contact editor: a name and its numbers, saved into the same contacts store the
 * bridge syncs from ([app.pol.data.ContactsRepo]) — so an edit made here lands on the iPhone
 * like an edit made anywhere else, and the hub re-syncs the clients when it lands. E-mail
 * addresses are carried through untouched (they are edited from the clients), and a number
 * that stays keeps its kind and custom label.
 */
class ContactEditActivity : Activity() {
    companion object { const val EXTRA_ID = "contact_id" }

    private lateinit var app: PolApp
    private val main = Handler(Looper.getMainLooper())
    private var contact: Contact? = null
    /** The contact being edited (-1: a new one); kept apart from [contact] so a contact that
     *  vanished while this screen was open is never silently re-added as a new one on save. */
    private var editingId = -1L
    private lateinit var nameField: EditText
    private lateinit var rowsBox: LinearLayout

    /** One number row; [original] is the stored entry it came from (its kind and label ride along). */
    private class Row(val original: PhoneEntry?, val field: EditText, val box: LinearLayout)

    private val rows = ArrayList<Row>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PolApp
        val id = intent.getLongExtra(EXTRA_ID, -1)
        editingId = id

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.background))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        root.addView(TextView(this).apply {
            text = getString(if (id < 0) R.string.contacts_new else R.string.action_edit)
            textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(getColor(R.color.text))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, 0, 0, dp(12))
        })
        nameField = EditText(this).apply {
            hint = getString(R.string.contacts_name_hint); textSize = 16f
            setTextColor(getColor(R.color.text)); setHintTextColor(getColor(R.color.muted))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        root.addView(nameField)
        rowsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(rowsBox)
        root.addView(Button(this).apply {
            text = getString(R.string.contacts_add_number)
            setOnClickListener { addRow(null, "") }
        })
        root.addView(Button(this).apply {
            text = getString(R.string.action_save)
            setOnClickListener { save() }
        })
        if (id >= 0) {
            root.addView(Button(this).apply {
                text = getString(R.string.contacts_delete)
                setTextColor(getColor(R.color.warn))
                setOnClickListener { confirmDelete() }
            })
        }
        setContentView(ScrollView(this).apply { addView(root) })
        fitSystemBars(root)

        if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS), 7)
        }
        if (id >= 0) {
            Thread {
                val c = runCatching { app.contacts.all(withPhotos = false).firstOrNull { it.id == id } }.getOrNull()
                main.post {
                    if (isFinishing) return@post
                    contact = c
                    nameField.setText(c?.name ?: "")
                    val phones = c?.phones?.takeIf { it.isNotEmpty() }
                    if (phones != null) phones.forEach { addRow(it, it.n) } else addRow(null, "")
                }
            }.start()
        } else {
            addRow(null, "")
        }
    }

    private fun addRow(original: PhoneEntry?, number: String) {
        val field = EditText(this).apply {
            hint = getString(R.string.contacts_number_hint); textSize = 16f
            inputType = InputType.TYPE_CLASS_PHONE
            setText(number)
            setTextColor(getColor(R.color.text)); setHintTextColor(getColor(R.color.muted))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        lateinit var row: Row
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(field)
            addView(TextView(this@ContactEditActivity).apply {
                text = "✕"; textSize = 16f; setTextColor(getColor(R.color.warn))
                setPadding(dp(12), dp(8), dp(4), dp(8))
                setOnClickListener {
                    rows.remove(row)
                    rowsBox.removeView(row.box)
                    if (rows.isEmpty()) addRow(null, "")
                }
            })
        }
        row = Row(original, field, box)
        rows.add(row)
        rowsBox.addView(box)
    }

    private fun save() {
        val name = nameField.text.toString().trim()
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.contacts_name_required, Toast.LENGTH_LONG).show()
            return
        }
        val phones = rows.mapNotNull { r ->
            val n = r.field.text.toString().trim()
            if (n.isEmpty()) null else PhoneEntry(n, r.original?.type ?: "mobile", r.original?.label)
        }
        val existing = contact
        if (editingId >= 0 && existing == null) {
            Toast.makeText(this, getString(R.string.contacts_not_saved, "contact not found"), Toast.LENGTH_LONG).show()
            return
        }
        Thread {
            val err: String? = if (existing == null) {
                val newId = try { app.contacts.add(name, phones, emptyList()) } catch (t: Throwable) { -1L }
                if (newId >= 0) null else "Android refused the change"
            } else {
                runCatching { app.contacts.update(existing.id, name, phones, existing.emails) }
                    .getOrElse { it.message ?: "Android refused the change" }
            }
            main.post {
                if (isFinishing) return@post
                if (err == null) {
                    Toast.makeText(this, R.string.contacts_saved, Toast.LENGTH_SHORT).show()
                    app.hubOrNull?.notifyContactsChanged()
                    finish()
                } else {
                    Toast.makeText(this, getString(R.string.contacts_not_saved, err), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun confirmDelete() {
        val c = contact ?: return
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
                            finish()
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
}
