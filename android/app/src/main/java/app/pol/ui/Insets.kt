package app.pol.ui

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowInsets

/** Extra padding for the window's edges: system bars and display cutout, and at the bottom the keyboard when it is
 *  taller than the navigation bar (both sit at the bottom, so they never add up). Left, top, right, bottom. */
fun barPadding(bars: IntArray, imeBottom: Int): IntArray =
    intArrayOf(bars[0], bars[1], bars[2], maxOf(bars[3], imeBottom))

/**
 * Draws [root] edge to edge and pads it by the system bars, the cutout and the keyboard. Android 15+ draws apps
 * with targetSdk 35+ behind the bars, and this app never padded for them, so bottom rows (the conversation's
 * reply row, the composer's send row) sat under the navigation bar (2026-12-06). The client app has fitted its
 * windows this way all along; the same from Android 11 on, so every version behaves alike; Android 10 keeps
 * its own fitting (and adjustResize).
 */
fun Activity.fitSystemBars(root: View) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    window.setDecorFitsSystemWindows(false)
    val base = intArrayOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
    root.setOnApplyWindowInsetsListener { v, insets ->
        val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val p = barPadding(intArrayOf(b.left, b.top, b.right, b.bottom), insets.getInsets(WindowInsets.Type.ime()).bottom)
        v.setPadding(base[0] + p[0], base[1] + p[1], base[2] + p[2], base[3] + p[3])
        WindowInsets.CONSUMED
    }
    root.requestApplyInsets()
}
