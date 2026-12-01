package app.pol.data

import app.pol.core.numberKey

/** One tappable recipient in the composer's contact picker: a name and one of its numbers. */
data class ContactChoice(val name: String, val number: String)

/**
 * Cleans a typed recipient into what SmsManager accepts: Persian and Arabic digits become Latin,
 * spaces and the usual separators (-, (, ), .) fall away, and a single leading "+" survives (any
 * other "+" is dropped). Letters and anything else make the result empty — a phone number has
 * none — so the composer can refuse before the radio ever sees it.
 */
fun normalizeRecipient(raw: String): String {
    val latin = raw.map { c ->
        when (c) {
            in '۰'..'۹' -> '0' + (c - '۰')
            in '٠'..'٩' -> '0' + (c - '٠')
            else -> c
        }
    }.joinToString("")
    if (latin.any { it.isLetter() }) return ""
    val digits = latin.filter { it in '0'..'9' }
    if (digits.isEmpty()) return ""
    return if (latin.trimStart().startsWith("+")) "+$digits" else digits
}

/**
 * The picker list for a search box: every choice whose name contains the query (case-insensitive)
 * or whose number matches it the way the rest of Pol matches numbers ([numberKey], so a national
 * "0912…" query finds a "+98 912…" contact). A blank query keeps the whole list, in order.
 */
fun filterChoices(choices: List<ContactChoice>, query: String): List<ContactChoice> {
    val q = query.trim()
    if (q.isEmpty()) return choices
    val key = numberKey(q)
    return choices.filter { c ->
        c.name.contains(q, ignoreCase = true) || (key.isNotEmpty() && numberKey(c.number) == key)
    }
}
