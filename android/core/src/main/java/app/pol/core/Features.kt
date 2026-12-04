package app.pol.core

import org.json.JSONObject

/**
 * The control panel's feature switches (protocol §5.4). The Android phone is the source of truth, like the
 * block / mute lists: a client sends its whole map with `features.set`, the phone answers every client with
 * `features.state`, and a switch flipped on any phone applies on all of them.
 *
 * Every feature is OFF by default (the owner's explicit choice): a fresh install, and a phone that has never
 * seen a `features` message, has everything off. A feature that is off is not shown in the apps and does not
 * run — internet sharing off means the sharing proxy is not even started.
 *
 * Core telephony (bridged calls, SMS, contacts) is the base product and is never a switch. The switches cover
 * the extras: what Stage 3 adds (file transfer, Live Activity, demo mode) joins [Feature.ALL] with an entry in
 * [Feature.AVAILABLE] flipped on — no protocol or panel rework.
 */
object Feature {
    /** Internet sharing: Wi-Fi hotspot, Bluetooth tethering and the "Share VPN" proxy (see §5.3). */
    const val INTERNET = "internet"
    /** Carrier (USSD) codes from a client. */
    const val USSD = "ussd"
    /** "Find my phone": ring the Android phone from a client. Since 1.4.6 a part of [LOCATE]:
     *  kept in the map as the part's own choice, no longer a panel row of its own. */
    const val FIND = "find"
    /** The combined panel switch for finding the Android phone and not leaving it behind (1.4.6):
     *  its parts are [FIND] and [FAR_AWAY_ALERT], each with its own remembered choice inside. */
    const val LOCATE = "locate"
    /** Changing the Android phone's ringer mode from a client. */
    const val RINGER = "ringer"
    /** Wi-Fi file transfer (§7.10, Stage 3). */
    const val FILES = "files"
    /** Connection-status Live Activity on the iPhone (Stage 3: not in this build yet). */
    const val LIVE_ACTIVITY = "liveActivity"
    /** User-facing demo mode (Stage 3: not in this build yet). */
    const val DEMO = "demo"
    /** The call-audio catalogue layer: named methods, per-model memory, picks, the speaker/mic
     *  fallback and test feedback (docs/CALL-AUDIO.md). Off, call audio is exactly the base engine. */
    const val CALL_AUDIO = "callAudio"
    /** One-time codes in incoming texts: the iPhone offers one-tap copy of the code (1.1). */
    const val OTP_COPY = "otpCopy"
    /** Owner-chosen names for the SIMs, shown wherever a SIM is named on both phones (1.1). */
    const val SIM_LABELS = "simLabels"
    /** The link health view on this phone: live state, last-heard age, today's drops (1.1). */
    const val LINK_HEALTH = "linkHealth"
    /** The iPhone's day-6 reminder that its free-signed install expires the next day (1.1). */
    const val RENEWAL = "renewal"
    /** The iPhone is told when this phone's battery runs low or finishes charging (1.4). */
    const val BATTERY_ALERTS = "batteryAlerts"
    /** One notification on the iPhone when the link to this phone is unexpectedly lost (1.4).
     *  Since 1.4.6 a part of [LOCATE]: kept in the map as the part's own choice. */
    const val FAR_AWAY_ALERT = "farAwayAlert"
    /** At night only Favourites ring on the iPhone; other calls arrive silently (1.4). */
    const val NIGHT_RULE = "nightRule"
    /** A call arriving on a SIM rings with that SIM's own tone on the iPhone (1.4). */
    const val SIM_RINGTONES = "simRingtones"
    /** Ready-made texts offered when declining a call; this phone texts the caller (1.4). */
    const val QUICK_REPLIES = "quickReplies"
    /** Asking GitHub, at most once a day, whether a newer Pol is out — and only saying so (1.4.2). */
    const val UPDATE_CHECK = "updateCheck"

    /** Every switch the panel knows, in panel order. [FIND] and [FAR_AWAY_ALERT] are not rows:
     *  since 1.4.6 they are the two parts inside [LOCATE]'s settings. */
    val ALL = listOf(DEMO, INTERNET, USSD, LOCATE, RINGER, FILES, LIVE_ACTIVITY, CALL_AUDIO,
        OTP_COPY, SIM_LABELS, LINK_HEALTH, RENEWAL,
        BATTERY_ALERTS, NIGHT_RULE, SIM_RINGTONES, QUICK_REPLIES, UPDATE_CHECK)

    /** The switches whose feature exists in this build; the panels show only these. */
    val AVAILABLE = setOf(INTERNET, USSD, LOCATE, RINGER, FILES, DEMO, LIVE_ACTIVITY, CALL_AUDIO,
        OTP_COPY, SIM_LABELS, LINK_HEALTH, RENEWAL,
        BATTERY_ALERTS, NIGHT_RULE, SIM_RINGTONES, QUICK_REPLIES, UPDATE_CHECK)
}

/**
 * One side's copy of the panel state: a value per feature id (absent = off) plus a revision that grows with
 * every change the side makes or adopts. Unknown ids are kept, so a newer phone's switches survive a round
 * trip through an older one.
 */
class FeatureSettings(val values: Map<String, Boolean> = emptyMap(), val rev: Long = 0) {

    fun isOn(id: String) = values[id] == true

    /** This side flips a switch: the value changes and the revision moves past everything seen so far. */
    fun with(id: String, on: Boolean) = FeatureSettings(values + (id to on), rev + 1)

    /**
     * A flip made on a control panel, as opposed to [with] (which also builds received states in
     * tests and fixtures). Turning the combined [Feature.LOCATE] switch on when neither of its
     * parts has a remembered choice yet turns both parts on with it — the switch means the two
     * together. From then on each part keeps its own choice, and turning the switch back on
     * restores them as they were.
     */
    fun panelFlip(id: String, on: Boolean): FeatureSettings {
        if (id != Feature.LOCATE || !on || Feature.FIND in values || Feature.FAR_AWAY_ALERT in values)
            return with(id, on)
        return FeatureSettings(
            values + mapOf(Feature.LOCATE to true, Feature.FIND to true, Feature.FAR_AWAY_ALERT to true),
            rev + 1)
    }

    /** "Find my phone" actually runs: the combined switch is on and its find part is chosen. */
    fun isFindActive() = isOn(Feature.LOCATE) && isOn(Feature.FIND)

    /** The far-away alert actually runs: the combined switch is on and its alert part is chosen. */
    fun isFarAwayActive() = isOn(Feature.LOCATE) && isOn(Feature.FAR_AWAY_ALERT)

    /**
     * The 1.4.6 panel merge, read into every state that arrives from disk or the wire: a state
     * that predates the merge has no [Feature.LOCATE] key, so if either of its parts was on, the
     * combined switch reads on too — the owner's choices carry over, nothing is reset. A state
     * that names the switch (on or off) is taken as it stands, so a deliberate off stays off.
     */
    fun migrated(): FeatureSettings =
        if (Feature.LOCATE !in values && (isOn(Feature.FIND) || isOn(Feature.FAR_AWAY_ALERT)))
            FeatureSettings(values + (Feature.LOCATE to true), rev) else this

    /**
     * Adopt a state received from the other side. A newer revision wins whole. An older revision loses
     * entirely (the holder of the newer one re-sends it, §5.4, so an offline flip still lands through that
     * path). At the same revision, the one switch the sender says it just flipped ([changedId]) is still
     * taken: two phones flipping two different switches at the same time must not lose either flip, so that
     * single value is taken and the revision moves past both. Returns the state to keep (this, when
     * nothing was adopted).
     */
    fun adopt(incoming: FeatureSettings, changedId: String? = null): FeatureSettings {
        if (incoming.rev > rev) return incoming
        if (incoming.rev == rev && changedId != null && incoming.isOn(changedId) != isOn(changedId))
            return FeatureSettings(values + (changedId to incoming.isOn(changedId)), rev + 1)
        return this
    }

    /** The wire body of `features.set` / `features.state`; [changedId] only on a set that flips one switch. */
    fun json(changedId: String? = null): JSONObject {
        val f = JSONObject()
        for ((k, v) in values) f.put(k, v)
        return JSONObject().put("features", f).put("rev", rev).apply { changedId?.let { put("id", it) } }
    }

    override fun equals(other: Any?) = other is FeatureSettings && other.values == values && other.rev == rev
    override fun hashCode() = 31 * values.hashCode() + rev.hashCode()
    override fun toString() = "FeatureSettings($values, rev=$rev)"

    companion object {
        val DEFAULT = FeatureSettings()

        /** Parses a `features.set` / `features.state` body; a missing body is the default (all off, rev 0).
         *  The parsed state passes through [FeatureSettings.migrated], so a pre-merge state (or an
         *  older phone's) reads with the combined switch already set from its parts. */
        fun of(b: JSONObject?): FeatureSettings {
            if (b == null) return DEFAULT
            val f = b.optJSONObject("features") ?: return FeatureSettings(rev = b.optLong("rev", 0))
            val values = LinkedHashMap<String, Boolean>()
            val keys = f.keys()
            while (keys.hasNext()) { val k = keys.next(); values[k] = f.optBoolean(k) }
            return FeatureSettings(values, b.optLong("rev", 0)).migrated()
        }

        /** The id a `features.set` body says it just flipped, if any. */
        fun changedId(b: JSONObject?) = b?.optString("id")?.takeIf { it.isNotEmpty() }
    }
}
