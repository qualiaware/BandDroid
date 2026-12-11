package dev.kb896.airgestures

import android.content.Context

/** How many announced apps get the band's state. */
private const val ANNOUNCED_KEPT = 8

/**
 * The few settings that outlive a connection; the band's own ones ([Bands]) are [slot]'s, the
 * band the home screen shows unless said.
 */
class Prefs(context: Context, val slot: Int = Bands.selected(context)) {
    private val context = context.applicationContext
    private val prefs = context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE)

    /** This band's own setting's name. */
    private fun own(name: String) = Bands.key(slot, name)

    /** Handwriting in text fields: when one has the focus, the band writes into it (one band at most). */
    var writeInFields: Boolean
        get() = prefs.getBoolean(own("write_in_fields"), false)
        set(value) = prefs.edit().apply {
            if (value) for (other in Bands.slots(context)) putBoolean(Bands.key(other, "write_in_fields"), false)
            putBoolean(own("write_in_fields"), value)
        }.apply()

    /** A word's suggestions (swipe up in a text field) show in a popup, else in the field itself. */
    var choicesPopup: Boolean
        get() = prefs.getBoolean("choices_popup", true)
        set(value) = prefs.edit().putBoolean("choices_popup", value).apply()

    /** The firmware an install committed, until the band reconnects and is checked (0: none). */
    var otaExpect: Long
        get() = prefs.getLong(own("ota_expect"), 0)
        set(value) = prefs.edit().putLong(own("ota_expect"), value).apply()

    var paused: Boolean
        get() = prefs.getBoolean(own("paused"), false)
        set(value) = prefs.edit().putBoolean(own("paused"), value).apply()

    /** Let app feedback use the Band's haptics (default on for new installs). */
    var bandVibration: Boolean
        get() = prefs.getBoolean("band.vibration", true)
        set(value) = prefs.edit().putBoolean("band.vibration", value).apply()

    /** BandDroid: the band's colour for the picture on Home, "black" or "sand" (the band doesn't say). */
    var bandColor: String
        get() = prefs.getString("banddroid.band_color", "black") ?: "black"
        set(value) = prefs.edit().putString("banddroid.band_color", value).apply()

    /** BandDroid: on the charger: "rest" (controls off, the band quiet, back when lifted) or "stay" (as usual). */
    var whileCharging: String
        get() = prefs.getString("banddroid.while_charging", "rest") ?: "rest"
        set(value) = prefs.edit().putString("banddroid.while_charging", value).apply()

    /** BandDroid: resting on the charger now, and whether the controls were off before it. */
    var resting: Boolean
        get() = prefs.getBoolean("banddroid.resting", false)
        set(value) = prefs.edit().putBoolean("banddroid.resting", value).apply()
    var restWasPaused: Boolean
        get() = prefs.getBoolean("banddroid.rest_was_paused", false)
        set(value) = prefs.edit().putBoolean("banddroid.rest_was_paused", value).apply()

    /** BandDroid: how the Voice assistant action calls it up (see [Assistant]). */
    var assistant: String
        get() = prefs.getString("banddroid.assistant", Assistant.OVERLAY.key) ?: Assistant.OVERLAY.key
        set(value) = prefs.edit().putString("banddroid.assistant", value).apply()

    /**
     * BandDroid: the index pinch with the mouse on: "drag" (Touch: a finger on the screen while
     * pinched, so it clicks, scrolls, drags and selects) or "click" (its gestures, Mouse mode).
     */
    var mouseIndex: String
        get() = prefs.getString("banddroid.mouse_index", "drag") ?: "drag"
        set(value) = prefs.edit().putString("banddroid.mouse_index", value).apply()

    /** BandDroid: holding the middle pinch with the mouse on: "none", "clutch" (the cursor stays put) or "scroll" (the arm scrolls). */
    var mouseMiddle: String
        get() = prefs.getString("banddroid.mouse_middle", "none") ?: "none"
        set(value) = prefs.edit().putString("banddroid.mouse_middle", value).apply()

    /** BandDroid: the cursor's speed, dp per degree of forearm turn. */
    var mouseSpeed: Float
        get() = prefs.getFloat("banddroid.mouse_speed", 12f)
        set(value) = prefs.edit().putFloat("banddroid.mouse_speed", value).apply()

    /** BandDroid: 0 responsive … 1 steady (Band Lab's steadiness). */
    var mouseSteady: Float
        get() = prefs.getFloat("banddroid.mouse_steady", .5f)
        set(value) = prefs.edit().putFloat("banddroid.mouse_steady", value).apply()

    /** BandDroid: a tick on the band on every pinch, and a bump at the screen's edges. */
    var mouseTicks: Boolean
        get() = prefs.getBoolean("banddroid.mouse_ticks", true)
        set(value) = prefs.edit().putBoolean("banddroid.mouse_ticks", value).apply()

    /**
     * BandDroid: how a thumb swipe (and the mouse's scroll) moves the screen: "page" (Air
     * Gestures' long swipe), "step" (a short slow drag that stops where it ends) or "flick" (a
     * quick flick that keeps going).
     */
    var swipeStyle: String
        get() = prefs.getString("banddroid.swipe_style", "page") ?: "page"
        set(value) = prefs.edit().putString("banddroid.swipe_style", value).apply()

    /**
     * BandDroid: how long a single tap waits for its double tap (seconds). Air Gestures used
     * 0.4; a slower double tap than that ran the single tap too.
     */
    var doubleWait: Float
        get() = prefs.getFloat("banddroid.double_wait", 0.5f)
        set(value) = prefs.edit().putFloat("banddroid.double_wait", value).apply()

    /** BandDroid: the band stops sending motion while the controls are off (default on). */
    var motionSaver: Boolean
        get() = prefs.getBoolean("banddroid.motion_saver", true)
        set(value) = prefs.edit().putBoolean("banddroid.motion_saver", value).apply()

    var notificationVibration: Boolean
        get() = prefs.getBoolean("band.notification_vibration", false)
        set(value) = prefs.edit().putBoolean("band.notification_vibration", value).apply()

    /** "left" or "right" once chosen in the app (the band is set to it on every connection), else "band". */
    var hand: String
        get() = prefs.getString(own("hand"), "band") ?: "band"
        set(value) = prefs.edit().putString(own("hand"), value).apply()

    /** The band's Bluetooth address, as BandLink last connected to it: calibrations are kept per band. */
    var bandAddress: String?
        get() = prefs.getString(own("band.address"), null)
        set(value) = prefs.edit().putString(own("band.address"), value).apply()

    /** The wrist band-core reads gestures for: the band's, else the one it's set to (as the bridge's `Setup::hand_in_use`). */
    fun handInUse(): String? = BandService.stateOf(slot).value.hand ?: hand.takeIf { it != "band" }

    fun setDial(profile: String, dial: String) = Profiles.update(context) { it.withDial(profile, dial) }

    /** This band is kept connected while the service runs (its own power button; on until turned off). */
    var connect: Boolean
        get() = prefs.getBoolean(own("connect"), true)
        set(value) = prefs.edit().putBoolean(own("connect"), value).apply()

    /** The service should keep the bands connected. */
    var running: Boolean
        get() = prefs.getBoolean("running", false)
        set(value) = prefs.edit().putBoolean("running", value).apply()

    /**
     * The action id in force for [gesture] (this band's active profile's), or [profile]'s (any
     * profile, used by this band or not): an [Action]'s id, `app:…` or `tap:…`.
     */
    fun actionId(gesture: Gesture, profile: String? = null): String {
        val chosen = if (profile == null) Bands.profiles(context, slot).active(Profiles.foreground) else Profiles.load(context).profile(profile)
        return chosen?.map?.get(gesture.key) ?: gesture.default.id
    }

    fun setAction(profile: String, gesture: Gesture, id: String) =
        Profiles.update(context) { it.withAction(profile, gesture.key, id) }

    /** The During calls layer: an action id, [Mappings.AS_USUAL] or [Mappings.NOTHING]. */
    fun callActionId(gesture: Gesture): String =
        prefs.getString("call.${gesture.key}", gesture.callDefault) ?: gesture.callDefault

    fun setCallAction(gesture: Gesture, id: String) =
        prefs.edit().putString("call.${gesture.key}", id).apply()

    /** The During calls layer: gesture key → action id, [Mappings.AS_USUAL] or [Mappings.NOTHING]. */
    fun calls() = Gesture.entries.associate { it.key to callActionId(it) }

    /** BandDroid: the Mouse mode layer: an action id, [Mappings.AS_USUAL] or [Mappings.NOTHING]. */
    fun mouseActionId(gesture: Gesture): String =
        prefs.getString("mouse.${gesture.key}", MouseLayer.default(gesture)) ?: MouseLayer.default(gesture)

    fun setMouseAction(gesture: Gesture, id: String) =
        prefs.edit().putString("mouse.${gesture.key}", id).apply()

    /**
     * BandDroid: gestures the mouse's pinches use as they are (the index as a button, the middle
     * hold as clutch or scroll): nothing else runs on them, band controls included.
     */
    fun mouseButtons(): Set<String> = buildSet {
        if (mouseIndex == "drag") addAll(listOf(Gesture.INDEX_TAP, Gesture.INDEX_DOUBLE, Gesture.INDEX_TRIPLE, Gesture.INDEX_HOLD).map { it.key })
        if (mouseMiddle != "none") add(Gesture.MIDDLE_HOLD.key)
    }

    /**
     * BandDroid: while the mouse is on, the gestures it takes over, for every profile (the
     * overlay): its own actions, Nothing as no action; As usual left out. Drags do nothing then.
     */
    fun mouseOverlay(): Map<String, String> = Gesture.entries.mapNotNull { gesture ->
        val id = if (gesture.drag || gesture.key in mouseButtons()) Mappings.NOTHING else mouseActionId(gesture)
        when (id) {
            Mappings.AS_USUAL -> null
            Mappings.NOTHING -> gesture.key to Action.NONE.id
            else -> gesture.key to id
        }
    }.toMap()

    /**
     * Everything the bridge needs to know about gestures, as JSON (see [Mappings.profilesJson]):
     * the profiles this band uses, or [all] of them (the screens' reports, which go by the list's indexes).
     */
    fun profilesJson(all: Boolean = false): String = Mappings.profilesJson(Mappings.Input(
        if (all) Profiles.load(context) else Bands.profiles(context, slot),
        Profiles.band(context),
        calls(),
        Profiles.sharedDrawings(context),
        listOf("left", "right").associateWith { Calibrations.get(context, bandAddress, it) },
        hand,
        Drawings.load(context).drawings.map { it.name }.toSet(),
        // BandDroid: the mouse's layer while it's on, then a text field waiting for Handwriting
        // on/off: that gesture turns it on, on the writing band.
        (if (!all && Mouse.on) mouseOverlay() else emptyMap()) +
            (if (!all && Bands.writer(context) == slot) WriteService.instance?.toggleOverlay().orEmpty() else emptyMap()),
        noDials = !all && Mouse.on,
        freeBand = if (!all && Mouse.on) mouseButtons() else emptySet(),
    ))

    /**
     * Every action id a gesture can run, in any profile (palm overrides and drawings too) and
     * during calls, with the shared drawings' and the steps of the sequences a gesture is set to
     * (one no gesture uses doesn't make Setup ask for anything).
     */
    private fun allIds(): List<String> {
        val ids = Profiles.load(context).profiles.flatMap { profile ->
            Gesture.entries.map { profile.map[it.key] ?: it.default.id } +
                profile.palm.values.flatMap { it.values } + profile.drawings.values
        } + Gesture.entries.map { callActionId(it) } + Profiles.sharedDrawings(context).values
        val used = ids.filter { it.startsWith(Sequences.PREFIX) }.map { it.removePrefix(Sequences.PREFIX) }.toSet()
        return ids + Profiles.sequences(context).sequences.filter { it.id in used }.flatMap { it.steps }
    }

    /** Every profile's dials: the index dial, the middle dial and the sliders' targets (only while a finger's drags are sliders). */
    private fun dials() = Profiles.load(context).profiles.flatMap { profile ->
        val sliders = listOf(profile.indexDrags, profile.middleDrags).filter { it.sliders }.flatMap { it.targets }
        (listOf(profile.dial, profile.middleDial) + sliders).map { DialChoice.of(it) }
    }

    /**
     * Something needs the accessibility service: a screen gesture, a tap, an app or the voice
     * assistant (Android lets the service start those from the background).
     */
    fun usesScreen() = usesAppProfiles() || allIds().any { id ->
        id.startsWith("screen.") || id.startsWith(APP_PREFIX) || id.startsWith(Tap.PREFIX) || id == Action.ASSISTANT.id ||
            id.startsWith(Strokes.SWIPE) || id.startsWith(Strokes.PATH)
    }

    /** An app has its own profile: the accessibility service tells which app is in front. */
    fun usesAppProfiles() = Profiles.load(context).apps.isNotEmpty()

    /** An app is mapped somewhere (on Xiaomi it needs the background-windows permission). */
    fun usesApps() = allIds().any { it.startsWith(APP_PREFIX) }

    /** Brightness is mapped somewhere (it needs Modify system settings). */
    fun usesBrightness() = DialChoice.BRIGHTNESS in dials() || allIds().any { it.startsWith("brightness.") }

    /** Notification access: the seek dial reaches the playing app through it, the notification gestures read or clear. */
    fun usesNotifications() = notificationVibration || DialChoice.SEEK in dials() || usesNotificationGestures()

    /** Some profile's dial seeks. */
    fun usesSeek() = DialChoice.SEEK in dials()

    fun usesNotificationGestures() = allIds().any { it.startsWith("notification.") }

    /** Navigation is mapped somewhere (its own accessibility service, which reads the screen's layout). */
    fun usesNavigation() = DialChoice.NAVIGATE in dials() || allIds().any { it.startsWith("nav.") }

    /** Anything is set in the During calls layer: it needs the phone permissions to know when a call is on. */
    fun usesCalls() = Gesture.entries.any { callActionId(it) != Mappings.AS_USUAL }

    /** The apps that announced themselves ([ProfileReceiver]), newest first: they get the band's state. */
    val announced: List<String>
        get() = prefs.getString("announced", "").orEmpty().split(";").filter { it.isNotEmpty() }

    fun recordAnnounced(pkg: String) {
        val kept = (listOf(pkg) + announced.filter { it != pkg }).take(ANNOUNCED_KEPT)
        prefs.edit().putString("announced", kept.joinToString(";")).apply()
    }

    /**
     * Debug: extra stream flags to ask the band for on each connection (`1,4,5,7`), logging
     * what it sends that the app doesn't know. Empty = off. Set by DebugActions.
     */
    var probe: String
        get() = prefs.getString("probe", "").orEmpty()
        set(value) = prefs.edit().putString("probe", value).apply()

    var associationId: Int
        get() = prefs.getInt(own("association"), -1)
        set(value) = prefs.edit().putInt(own("association"), value).apply()
}
