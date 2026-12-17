package dev.kb896.airgestures

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout

/** Same Ko-fi pages the websites link: 896kb's for Air Gestures, qualiaware's for this fork. */
private const val KOFI_UPSTREAM = "https://ko-fi.com/88896kb"
private const val KOFI_FORK = "https://ko-fi.com/qualiaware"
private const val UPSTREAM = "https://gitlab.com/896kb/air-gestures-android"
private const val SOURCE = "https://github.com/qualiaware/BandDroid"
private const val CHANGES = "https://github.com/qualiaware/BandDroid#how-banddroid-differs-from-air-gestures"

/**
 * The Settings tab: three short groups, the band, how gestures feel, and the app. Each row opens
 * its page ([SettingsPageActivity], or the band's own screens).
 */
class SettingsActivity : Screen() {
    private lateinit var band: LinearLayout
    private lateinit var gestures: LinearLayout
    private lateinit var app: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        band = list()
        gestures = list()
        app = list()
        showTab(pageColumn().apply {
            addView(card("Band", band))
            addView(card("Gestures", gestures))
            addView(card("App", app))
        }, Tab.SETTINGS, "Settings")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun page(page: SettingsPage) = SettingsPageActivity.open(this, page)

    private fun render() {
        val slot = Bands.selected(this)
        val state = BandService.stateOf(slot).value
        band.removeAllViews()
        band.addView(navRow(R.drawable.ic_bluetooth, "Bands", detail = "${BandRegistry.all(this).size} paired") { open<BandsActivity>() })
        val pending = Setup.pending(this)
        band.addView(navRow(R.drawable.ic_shield_check, "Setup", detail = if (pending > 0) "$pending left" else null) { open<SetupActivity>() })
        band.addView(navRow(R.drawable.ic_battery_medium, "Battery", detail = state.battery?.let { "$it%" }) { page(SettingsPage.BATTERY) })
        band.addView(navRow(R.drawable.ic_zap, "Band firmware", detail = state.firmware?.let { Firmware.name(it) }) { open<FirmwareActivity>() })

        val prefs = Prefs(this)
        gestures.removeAllViews()
        gestures.addView(navRow(R.drawable.ic_hand, "Taps and swipes") { page(SettingsPage.TAPS) })
        gestures.addView(navRow(R.drawable.ic_mouse_pointer_click, "Mouse") { page(SettingsPage.MOUSE) })
        gestures.addView(navRow(R.drawable.ic_activity, "Buzzes", detail = Buzz.label(this, Buzz.defaultChoice(this))) { open<BuzzesActivity>() })
        gestures.addView(navRow(R.drawable.ic_mic, "Voice assistant", detail = Assistant.of(prefs.assistant).label) { page(SettingsPage.VOICE) })

        app.removeAllViews()
        val on = Notice.entries.count { it.on(this) }
        app.addView(navRow(R.drawable.ic_bell, "Notifications", detail = "$on on") { page(SettingsPage.NOTIFICATIONS) })
        app.addView(navRow(R.drawable.ic_sun_dim, "Look", detail = Theme.current(this).label) { page(SettingsPage.LOOK) })
        app.addView(navRow(R.drawable.ic_arrow_down, "Back up and restore") { page(SettingsPage.BACKUP) })
        app.addView(navRow(R.drawable.ic_info, "About", detail = UpdateCheck.version(this)) { page(SettingsPage.ABOUT) })
    }
}

/** BandDroid's light or dark, kept so Look can show which one was picked. */
enum class Theme(val key: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    PHONE("phone", "Phone");

    companion object {
        private const val PREF = "banddroid.theme"

        fun current(context: Context): Theme {
            val stored = context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE).getString(PREF, null)
            entries.firstOrNull { it.key == stored }?.let { return it }
            // Picked with the old sun/moon switch: the app differs from the phone.
            val app = Cb.isNight(context.resources.configuration)
            val phone = Cb.isNight(android.content.res.Resources.getSystem().configuration)
            return if (app == phone) PHONE else if (app) DARK else LIGHT
        }

        fun set(context: Context, theme: Theme) {
            context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE).edit().putString(PREF, theme.key).apply()
            when (theme) {
                DARK -> Cb.setNight(context, true)
                LIGHT -> Cb.setNight(context, false)
                PHONE -> Cb.followSystem(context)
            }
        }
    }
}

enum class SettingsPage(val title: String) {
    TAPS("Taps and swipes"),
    MOUSE("Mouse"),
    VOICE("Voice assistant"),
    BATTERY("Battery"),
    NOTIFICATIONS("Notifications"),
    LOOK("Look"),
    BACKUP("Back up and restore"),
    ABOUT("About"),
}

/** The file pickers' request codes for the settings backup. */
private const val BACKUP = 6
private const val RESTORE = 7

/** One of Settings' pages: each option a title, at most one short line, and its choices. */
class SettingsPageActivity : Screen() {
    private lateinit var which: SettingsPage
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        which = SettingsPage.valueOf(intent.getStringExtra(EXTRA_PAGE) ?: SettingsPage.ABOUT.name)
        body = column(gap = 12f)
        show(pageColumn().apply { addView(body) }, title = if (which == SettingsPage.ABOUT) "About" else which.title)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        body.removeAllViews()
        when (which) {
            SettingsPage.TAPS -> taps()
            SettingsPage.MOUSE -> mouse()
            SettingsPage.VOICE -> voice()
            SettingsPage.BATTERY -> battery()
            SettingsPage.NOTIFICATIONS -> notifications()
            SettingsPage.LOOK -> look()
            SettingsPage.BACKUP -> backupPage()
            SettingsPage.ABOUT -> about()
        }
    }

    private fun openUrl(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    /** An option inside a card: its title, at most one quiet line, then its control at full width. */
    private fun option(title: String, hint: String?, control: View) = column(gap = 8f).apply {
        setPadding(0, dpi(8f), 0, dpi(10f))
        addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = title })
        addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (hint != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
            text = hint
            setLineSpacing(0f, 1.25f)
        })
    }

    /** A segmented control over [values], the [chosen] one lit; picking one runs [pick] and redraws. */
    private fun <T> choices(values: List<Pair<String, T>>, chosen: (T) -> Boolean, pick: (T) -> Unit): LinearLayout {
        val segments = values.map { (label, value) ->
            segment(label) {
                if (!chosen(value)) {
                    pick(value)
                    render()
                }
            }.also { markSegment(it, chosen(value)) }
        }
        return segmented(*segments.toTypedArray())
    }

    /** Tiles: a glyph, a label and a line each, the chosen one outlined with the fringe. */
    private fun <T> tiles(values: List<Triple<String, String, T>>, lines: List<String>, chosen: (T) -> Boolean, pick: (T) -> Unit) = row(gap = 8f).apply {
        values.forEachIndexed { i, (glyph, label, value) ->
            val on = chosen(value)
            addView(column(gap = 4f).apply {
                gravity = Gravity.CENTER
                minimumHeight = dpi(84f)
                setPadding(dpi(6f), dpi(12f), dpi(6f), dpi(10f))
                background = if (on) NeuDrawable(context, 18f, fill = 0).apply { pressed = 1f } else Cb.hairlineCard(context, 18f)
                addView(Cb.text(context, 18f, R.font.geist_semibold, Cb.INK_900).apply { text = glyph; gravity = Gravity.CENTER })
                addView(Cb.text(context, 14f, if (on) R.font.geist_semibold else R.font.geist_regular, Cb.INK_900).apply { text = label; gravity = Gravity.CENTER })
                addView(Cb.text(context, 12f, color = Cb.INK_500).apply { text = lines[i]; gravity = Gravity.CENTER })
                isClickable = true
                foreground = ripple(18f)
                contentDescription = "$label, ${lines[i]}" + if (on) ", chosen" else ""
                setOnClickListener {
                    if (!on) {
                        pick(value)
                        render()
                    }
                }
            }, weighted())
        }
    }

    private fun taps() {
        val prefs = Prefs(this)
        body.addView(caption("Double tap wait"))
        body.addView(tiles(
            listOf(Triple("··", "Quick", .4f), Triple("· ·", "Normal", .5f), Triple("·  ·", "Relaxed", .65f)),
            listOf("0.4 s", "0.5 s", "0.65 s"),
            { kotlin.math.abs(it - prefs.doubleWait) < .01f },
        ) { seconds -> BandService.instance?.setDoubleWait(seconds) ?: run { prefs.doubleWait = seconds } })
        body.addView(note("Go longer if a double tap also fires the single tap."))
        body.addView(caption("Thumb swipes"))
        body.addView(tiles(
            listOf(Triple("→", SwipeStyle.PAGE.label, SwipeStyle.PAGE), Triple("›", SwipeStyle.STEP.label, SwipeStyle.STEP), Triple("»", SwipeStyle.FLICK.label, SwipeStyle.FLICK)),
            listOf("Long swipe", "Short nudge", "Keeps going"),
            { it.key == prefs.swipeStyle },
        ) { prefs.swipeStyle = it.key })
    }

    private fun mouse() {
        val prefs = Prefs(this)
        val changed = { Mouse.refresh(this) }
        body.addView(card(null, list().apply {
            addView(option("Index pinch", "Touch: like a finger on the screen. Pinch to click, pinch and move to scroll, hold still to select",
                choices(listOf("Touch" to "drag", "Gestures" to "click"), { it == prefs.mouseIndex }) { prefs.mouseIndex = it; changed() }))
            addView(option("Middle hold", "Clutch: the cursor stays put while you move. Scroll: your arm scrolls",
                choices(listOf("Nothing" to "none", "Clutch" to "clutch", "Scroll" to "scroll"), { it == prefs.mouseMiddle }) { prefs.mouseMiddle = it; changed() }))
            addView(option("Speed", null,
                choices(listOf("Slow" to 8f, "Normal" to 12f, "Fast" to 18f), { kotlin.math.abs(it - prefs.mouseSpeed) < .01f }) { prefs.mouseSpeed = it; changed() }))
            addView(option("Steadiness", "Steady holds the cursor still; Responsive follows small moves",
                choices(listOf("Responsive" to .2f, "Balanced" to .5f, "Steady" to .8f), { kotlin.math.abs(it - prefs.mouseSteady) < .01f }) {
                    BandService.instance?.setPointerFeel(it) ?: run { prefs.mouseSteady = it }
                }))
        }))
        body.addView(card(null, list().apply {
            addView(toggleRow("Band ticks", "A tick on each click, a bump at the screen's edges", prefs.mouseTicks) { prefs.mouseTicks = it })
            addView(navRow(R.drawable.ic_mouse_pointer_click, "Mouse mode gestures") { open<MouseLayerActivity>() })
        }))
    }

    private fun voice() {
        val prefs = Prefs(this)
        body.addView(card(null, list().apply {
            for (assistant in Assistant.entries) addView(row(gap = 12f).apply {
                minimumHeight = dpi(54f)
                addView(Radio(context, assistant.key == prefs.assistant))
                addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = assistant.label }, weighted())
                isClickable = true
                background = ripple()
                setOnClickListener {
                    prefs.assistant = assistant.key
                    render()
                }
            })
        }))
        body.addView(note("How the Voice assistant action calls Gemini. Try each, keep what works."))
        body.addView(row().apply {
            addView(pill("Try it", R.drawable.ic_mic, solid = true) {
                Assistant.of(prefs.assistant).run(context)?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
            }.first)
        })
    }

    private fun battery() {
        val prefs = Prefs(this)
        val slot = Bands.selected(this)
        val state = BandService.stateOf(slot).value
        val on = BatteryLog.rates(this, slot).firstOrNull { it.mode == BatteryLog.Mode.ON }
        body.addView(column(gap = 4f).apply {
            background = Cb.hairlineCard(context)
            setPadding(dpi(18f), dpi(16f), dpi(18f), dpi(16f))
            addView(FringeText(context).apply {
                typeface = Cb.font(context, R.font.geist_semibold)
                textSize = 44f
                letterSpacing = -.04f
                includeFontPadding = false
                setTextColor(Cb.INK_900)
                text = state.battery?.let { "$it%" } ?: "–"
            })
            addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                text = listOfNotNull(
                    if (Bands.two(context)) Bands.name(context, slot) else null,
                    on?.let { "About %.0f%% an hour in use".format(it.percentPerHour) },
                    if (state.charging) "Charging" else null,
                ).joinToString(" · ").ifEmpty { "No readings yet" }
            })
        })
        body.addView(card("Use so far", column(gap = 8f).apply {
            setPadding(0, dpi(4f), 0, 0)
            addView(row(gap = 12f).apply {
                addView(Cb.text(context, 14f, color = Cb.INK_700).apply {
                    text = BatteryLog.summary(context, slot)
                    setLineSpacing(0f, 1.25f)
                }, weighted())
                addView(pill("Reset") {
                    BatteryLog.clear(context, slot)
                    render()
                }.first)
            })
        }))
        body.addView(card(null, list().apply {
            addView(toggleRow("Battery saver", "Motion off while the controls are off. Keep your on/off gesture palm down", prefs.motionSaver) { on ->
                BandService.instance?.setMotionSaver(on) ?: run { prefs.motionSaver = on }
            })
            addView(option("While charging", "Rest: controls off and the band quiet on the charger, back within 20 s of lifting it",
                choices(listOf("Rest" to "rest", "Stay on" to "stay"), { it == prefs.whileCharging }) { prefs.whileCharging = it }))
        }))
    }

    private fun notifications() {
        body.addView(card(null, list().apply {
            for (notice in Notice.entries) addView(toggleRow(notice.label, notice.hint, notice.on(context)) { on ->
                notice.set(context, on)
                if (!on) Alerts.clear(context, notice)
            })
        }))
    }

    private fun look() {
        val prefs = Prefs(this)
        val theme = Theme.current(this)
        body.addView(caption("Theme"))
        body.addView(choices(Theme.entries.map { it.label to it }, { it == theme }) { Theme.set(this, it) })
        body.addView(caption("App icon"))
        val current = AppIcons.current(this)
        body.addView(row(gap = 10f).apply {
            for (icon in AppIcons.all) {
                val chosen = icon === current
                addView(android.widget.FrameLayout(context).apply {
                    background = if (chosen) NeuDrawable(context, 18f, fill = 0).apply { pressed = 1f } else Cb.hairlineCard(context, 18f)
                    addView(ImageView(context).apply { setImageResource(icon.mark) },
                        android.widget.FrameLayout.LayoutParams(dpi(44f), dpi(44f), Gravity.CENTER))
                    minimumHeight = dpi(72f)
                    isClickable = true
                    foreground = ripple(18f)
                    contentDescription = icon.label + if (chosen) ", chosen" else ""
                    setOnClickListener {
                        if (!chosen) {
                            AppIcons.set(context, icon)
                            render()
                        }
                    }
                }, LinearLayout.LayoutParams(dpi(72f), dpi(72f)))
            }
        })
        body.addView(caption("Band colour"))
        body.addView(choices(listOf("Black" to "black", "Sand" to "sand"), { it == prefs.bandColor }) { prefs.bandColor = it })
        body.addView(note("For the band on Home."))
    }

    // ---- back up and restore ----

    private fun backupPage() {
        body.addView(card(null, list().apply {
            addView(navRow(R.drawable.ic_arrow_down, "Back up", detail = "To a file") {
                startActivityForResult(
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "banddroid-settings.json"),
                    BACKUP,
                )
            })
            addView(navRow(R.drawable.ic_rotate_cw, "Restore", detail = "From a file") {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), RESTORE)
            })
        }))
        body.addView(note("Profiles, During calls and switches. The band's owner key stays apart: export it in Setup."))
    }

    private fun settings(): Backup.Settings {
        val prefs = Prefs(this)
        return Backup.Settings(
            Profiles.load(this),
            prefs.calls(),
            prefs.hand,
            Profiles.speak(this),
            Profiles.vibrate(this),
            Profiles.sequences(this),
            Profiles.band(this),
            Profiles.sharedDrawings(this),
            Drawings.load(this),
            drawingsFrame = DrawingLibrary.FRAME,
            drawingsReteach = Drawings.toReteach(this),
            devices = Profiles.devices(this),
            bandVibration = prefs.bandVibration,
            notificationVibration = prefs.notificationVibration,
        )
    }

    /** Replace the settings with a backup's, and give the band the new mapping. */
    private fun apply(settings: Backup.Settings) {
        val prefs = Prefs(this)
        // The drawings first (their file is the source of truth), then the profiles and the shared
        // drawings' actions in one edit, so the two never disagree.
        // Drawings taught in the old frame (or from a backup that didn't say) go on the re-teach note.
        settings.drawings?.let { restored ->
            Drawings.replace(applicationContext, restored, DrawingLibrary.restoredReteach(settings.drawingsFrame, restored.names, settings.drawingsReteach))
        }
        Profiles.updateDrawingActions(applicationContext) { _, shared -> settings.profiles to (settings.sharedDrawings ?: shared) }
        // Every gesture: the backup's call action, else its default (not what was set before).
        for ((key, id) in Backup.restoredCalls(settings.calls)) Gesture.of(key)?.let { prefs.setCallAction(it, id) }
        prefs.hand = settings.hand
        Profiles.setSpeak(this, settings.speak)
        Profiles.setVibrate(this, settings.vibrate)
        prefs.bandVibration = settings.bandVibration
        prefs.notificationVibration = settings.notificationVibration
        BandService.instance?.setBandVibration(settings.bandVibration)
        settings.sequences?.let { restored -> Profiles.updateSequences(applicationContext) { restored } }
        settings.devices?.let { restored -> Profiles.updateDevices(applicationContext) { restored } }
        Profiles.updateBand(applicationContext) { settings.band }
        BandService.instance?.drawingsChanged()
        BandService.instance?.remap()
        say("restored the settings: ${settings.profiles.profiles.size} profiles")
        render()
    }

    /** A result, in the Activity log and on screen. */
    private fun say(line: String) {
        log(line)
        android.widget.Toast.makeText(this, line.replaceFirstChar { it.uppercase() }, android.widget.Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == BACKUP && resultCode == RESULT_OK) {
            say(
                runCatching {
                    val uri = data?.data ?: throw IllegalStateException("no file chosen")
                    // A new file: plain "w", which every document provider takes.
                    contentResolver.openOutputStream(uri, "w")?.use { it.write(Backup.write(settings()).toByteArray()) }
                        ?: throw IllegalStateException("couldn't open the file")
                    "backed up the settings"
                }.getOrElse { "backup failed: ${it.message}" },
            )
        }
        if (requestCode == RESTORE && resultCode == RESULT_OK) {
            val text = runCatching {
                // A backup is a few kilobytes; anything past 1 MB isn't one (and isn't read whole).
                contentResolver.openInputStream(data?.data ?: return@runCatching null)?.use { input ->
                    input.readNBytes(1_000_001).takeIf { it.size <= 1_000_000 }?.decodeToString()
                }
            }.getOrNull()
            val settings = text?.let(Backup::read)
            if (settings == null) {
                say("that file isn't a settings backup")
            } else {
                val n = settings.profiles.profiles.size
                confirm(
                    "Restore settings?",
                    "Replace your profiles, During calls, wrist, switches and Band vibration setting with this backup's " +
                        "$n ${if (n == 1) "profile" else "profiles"}. The owner key stays as it is.",
                    "Restore",
                ) { apply(settings) }
            }
        }
    }

    // ---- about ----

    private fun about() {
        body.addView(column(gap = 6f).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dpi(8f), 0, dpi(8f))
            addView(ImageView(context).apply { setImageResource(AppIcons.current(context).mark) }, LinearLayout.LayoutParams(dpi(64f), dpi(64f)))
            addView(FringeText(context).apply {
                typeface = Cb.font(context, R.font.geist_semibold)
                textSize = 22f
                includeFontPadding = false
                setTextColor(Cb.INK_900)
                text = "BandDroid"
            })
            addView(Cb.text(context, 12f, R.font.geist_mono_regular, Cb.INK_500).apply { text = UpdateCheck.version(context) })
        })
        val release = UpdateCheck.available(this)
        body.addView(card(null, list().apply {
            addView(navRow(R.drawable.ic_list_ordered, "What's new") { openUrl(UpdateCheck.RELEASES) })
            addView(navRow(R.drawable.ic_arrow_down, "Updates", detail = release?.let { "${it.tag.removePrefix("v")} is out" } ?: "Up to date") {
                openUrl(if (release != null) UpdateCheck.apkUrl(this@SettingsPageActivity) else UpdateCheck.RELEASES)
            })
        }))
        body.addView(card("The original", column(gap = 4f).apply {
            addView(Cb.text(context, 14f, color = Cb.INK_700).apply {
                text = "BandDroid is a fork of Air Gestures by 896kb, the app that made this possible. The band protocol and almost everything here is their work."
                setLineSpacing(0f, 1.3f)
                setPadding(0, dpi(6f), 0, dpi(4f))
            })
            addView(list().apply {
                addView(navRow(R.drawable.ic_link, "Air Gestures", detail = "GitLab") { openUrl(UPSTREAM) })
                addView(navRow(R.drawable.ic_heart, "Credits") { open<CreditsActivity>() })
            })
        }))
        body.addView(card("This fork", list().apply {
            addView(navRow(R.drawable.ic_list_ordered, "What BandDroid changes", detail = "GitHub") { openUrl(CHANGES) })
            addView(navRow(R.drawable.ic_link, "Source code", detail = "GitHub") { openUrl(SOURCE) })
            addView(navRow(R.drawable.ic_info, "Licenses") { open<LicensesActivity>() })
        }))
        body.addView(caption("Support on Ko-fi"))
        body.addView(row(gap = 10f).apply {
            addView(kofi("896kb", "Air Gestures", KOFI_UPSTREAM), weighted())
            addView(kofi("qualiaware", "BandDroid", KOFI_FORK), weighted())
        })
    }

    /** A Ko-fi button: who it goes to, and for what. */
    private fun kofi(who: String, what: String, url: String) = column(gap = 4f).apply {
        gravity = Gravity.CENTER
        background = Cb.hairlineCard(context, 18f)
        setPadding(dpi(10f), dpi(14f), dpi(10f), dpi(14f))
        addView(icon(R.drawable.ic_coffee, 20f))
        addView(Cb.text(context, 15f, R.font.geist_semibold, Cb.INK_900).apply { text = who; gravity = Gravity.CENTER })
        addView(Cb.text(context, 12f, color = Cb.INK_500).apply { text = what; gravity = Gravity.CENTER })
        isClickable = true
        foreground = ripple(18f)
        contentDescription = "Support $who on Ko-fi, for $what"
        setOnClickListener { openUrl(url) }
    }

    companion object {
        const val EXTRA_PAGE = "page"

        fun open(context: Context, page: SettingsPage) =
            context.startActivity(Intent(context, SettingsPageActivity::class.java).putExtra(EXTRA_PAGE, page.name))
    }
}
