package app.pol.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * SENDTO / VIEW for sms: links — the default-SMS role requires a compose entry point. Pol's composer
 * is the paired phone; a compose link here lands on the main screen (link state, panel, setup).
 */
class ComposeSmsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
