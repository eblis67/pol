package app.pol.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import app.pol.data.normalizeRecipient

/**
 * SENDTO / VIEW for sms: links — the default-SMS role requires a compose entry point. The link
 * lands in Pol's own composer ([SmsActivity] in compose mode), prefilled with the address in the
 * link and the text, wherever the sender put it: the `body` query of an smsto: link, the
 * `sms_body` extra, or EXTRA_TEXT.
 */
class ComposeSmsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (to, body) = parse(intent)
        startActivity(Intent(this, SmsActivity::class.java)
            .putExtra(SmsActivity.EXTRA_COMPOSE, true)
            .putExtra(SmsActivity.EXTRA_TO, to)
            .putExtra(SmsActivity.EXTRA_BODY, body))
        finish()
    }

    private fun parse(i: Intent?): Pair<String, String> {
        if (i == null) return "" to ""
        var to = ""
        var body = ""
        val data: Uri? = i.data
        if (data != null && (data.scheme == "sms" || data.scheme == "smsto" || data.scheme == "mms" || data.scheme == "mmsto")) {
            // An opaque URI: schemeSpecificPart is "number?body=text", still percent-encoded —
            // getQueryParameter does not work on opaque URIs, so split it by hand.
            val ssp = data.schemeSpecificPart ?: ""
            to = normalizeRecipient(Uri.decode(ssp.substringBefore('?')))
            val query = ssp.substringAfter('?', "")
            body = query.split('&').firstOrNull { it.startsWith("body=") }
                ?.substringAfter('=')?.let { Uri.decode(it) } ?: ""
        }
        if (body.isBlank()) body = i.getStringExtra("sms_body") ?: ""
        if (body.isBlank()) body = i.getStringExtra(Intent.EXTRA_TEXT) ?: ""
        return to to body
    }
}
