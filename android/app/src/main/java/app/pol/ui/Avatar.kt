package app.pol.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.pol.R

/**
 * The conversation/contact avatar in Google Messages' style: a round pastel tint with the
 * person's initial. The tint is picked by a stable key (the name or number), so the same
 * person keeps the same colour on every screen Pol draws them.
 */
private val AVATAR_TINTS = intArrayOf(
    0xFFF9AB78.toInt(), 0xFFF28B82.toInt(), 0xFFFDD663.toInt(), 0xFF81C995.toInt(),
    0xFF78D9EC.toInt(), 0xFFAECBFA.toInt(), 0xFFD7AEFB.toInt(), 0xFFFDCFE8.toInt(),
)

fun avatarTint(key: String): Int = AVATAR_TINTS[(key.hashCode() and Int.MAX_VALUE) % AVATAR_TINTS.size]

fun Context.avatarCircle(name: String, key: String, sizeDp: Int = 44): View {
    val density = resources.displayMetrics.density
    fun dp(v: Int) = (v * density).toInt()
    return TextView(this).apply {
        text = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"
        gravity = Gravity.CENTER
        textSize = sizeDp / 2.4f
        setTextColor(getColor(R.color.avatar_text))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(avatarTint(key))
        }
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { marginEnd = dp(12) }
    }
}
