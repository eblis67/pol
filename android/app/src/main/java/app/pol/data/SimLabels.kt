package app.pol.data

import android.content.Context

/**
 * Owner-chosen names for the SIM slots (panel feature `simLabels`, 1.1), kept in the app prefs by
 * slot index — a slot keeps its name across reboots and SIM swaps of the same line, unlike a
 * subscription id. The names ride to the clients inside the status `sims` entries (SimRepo) and are
 * only *shown* while the panel switch is on; the stored names themselves are just data.
 */
object SimLabels {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("app", Context.MODE_PRIVATE)

    fun get(ctx: Context, slot: Int): String? =
        prefs(ctx).getString("sim_label_$slot", null)?.takeIf { it.isNotBlank() }

    /** A blank label clears the name (the carrier's own name shows again). */
    fun set(ctx: Context, slot: Int, label: String?) {
        val e = prefs(ctx).edit()
        if (label.isNullOrBlank()) e.remove("sim_label_$slot") else e.putString("sim_label_$slot", label.trim())
        e.apply()
    }
}
