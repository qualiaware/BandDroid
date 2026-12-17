package dev.kb896.airgestures

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

/**
 * The Gestures tab: the profiles as chips on top and what each gesture does in the one picked
 * (its taps and swipes, dials and drags, its drawings), any problem as an amber line, then what
 * works in every profile (band controls, the shared drawings, sequences, handwriting, home
 * devices, During calls, mouse mode) and, with more than one profile, how a switch is announced.
 */
class GesturesActivity : GestureScreen() {
    private lateinit var chips: LinearLayout
    private lateinit var apps: LinearLayout
    private lateinit var warnings: LinearLayout
    private lateinit var shown: LinearLayout
    private lateinit var every: LinearLayout
    private lateinit var switching: LinearLayout
    /** The profile whose gestures are shown. */
    private var profileId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileId = savedInstanceState?.getString(EXTRA_PROFILE) ?: intent.getStringExtra(EXTRA_PROFILE)
        chips = row(gap = 8f)
        apps = row(gap = 8f)
        warnings = column(gap = 8f)
        shown = column(gap = 12f)
        every = list()
        switching = column(gap = 8f)
        showTab(pageColumn().apply {
            addView(column(gap = 8f).apply {
                addView(HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    clipToPadding = false
                    addView(chips)
                })
                addView(apps)
            })
            addView(warnings)
            addView(shown)
            addView(caption("Every profile"))
            addView(card(null, every))
            addView(switching)
        }, Tab.GESTURES, "Gestures", iconButton(R.drawable.ic_plus, "New profile") { newProfile() })
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_NEW, false)) newProfile()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_PROFILE, profileId)
    }

    override fun onResume() {
        super.onResume()
        // An app picked for a gesture may have been uninstalled meanwhile.
        render()
    }

    override fun render() {
        val list = Profiles.load(this)
        val profile = list.profile(profileId) ?: Bands.profiles(this, Bands.selected(this)).active(Profiles.foreground)
        profileId = profile.id
        val index = list.profiles.indexOf(profile)
        // Moving a band control and coming back re-renders (mockup 7: no toast).
        val report = Report.of(this)

        // Each band's profile in force (with two, the chips say which band).
        val inUse = Bands.slots(this).map { Bands.profiles(this, it).active(Profiles.foreground).id }
        chips.removeAllViews()
        for ((i, each) in list.profiles.withIndex()) {
            val picked = each.id == profile.id
            val count = report.count(i)
            chips.addView(segment(each.name + if (count > 0) " · $count" else "") {
                profileId = each.id
                render()
            }.apply {
                markSegment(this, picked)
                if (!picked) background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(999f)
                    setStroke(maxOf(1, dpi(1f)), Cb.HAIRLINE)
                }
                setTextColor(if (picked) Cb.ON_INK else Cb.INK_900)
                contentDescription = each.name + (if (each.id in inUse) ", in use" else "") + if (count > 0) ", $count paused" else ""
            })
        }

        apps.removeAllViews()
        val mine = list.apps.filterValues { it == profile.id }.keys.map { Labels.appName(this, it) }
        apps.setPadding(dpi(2f), 0, 0, 0)
        apps.addView(Cb.text(this, 13f, color = Cb.INK_500).apply {
            text = if (mine.isEmpty()) "No apps switch to it" else "Switches on " + mine.joinToString(", ")
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, weighted())
        apps.addView(Cb.text(this, 13f, R.font.geist_medium, Cb.INK_900).apply {
            text = "Profile settings ›"
            minHeight = dpi(32f)
            gravity = android.view.Gravity.CENTER_VERTICAL
            isClickable = true
            background = ripple()
            setOnClickListener { ProfileActivity.open(context, profile.id) }
        })

        showWarnings(report)

        shown.removeAllViews()
        if (profile.sendAll) {
            shown.addView(card(null, column(gap = 8f).apply {
                setPadding(0, dpi(4f), 0, dpi(4f))
                addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = "Everything goes to automation" })
                addView(note("Every gesture, dial, drag and drawing, by its own name and with your palm. Turn it off in Profile settings."))
            }))
        } else {
            shown.addView(card(null, column(gap = 10f).apply {
                setPadding(0, dpi(4f), 0, 0)
                addView(profileRows(profile.id, report))
                bandNote(Profiles.band(context))?.let { addView(note(it)) }
            }))
            shown.addView(card("Dials and sliders", list().apply {
                for (part in listOf(Part.INDEX, Part.MIDDLE)) {
                    val dial = DialChoice.of(profile.dialOf(part))
                    val guide = if (dial == DialChoice.AUTOMATION) ({ automationGuide() }) else null
                    addView(gestureRow(dial.icon, "${part.label} dial", Labels.dial(context, profile.dialOf(part)), dial == DialChoice.NONE, info = guide) {
                        pickDial(profile.id, part)
                    })
                }
                // Judgement 3: each finger's drags are a row here, opening the Drags screen (mockup 13b).
                for (part in listOf(Part.INDEX, Part.MIDDLE)) {
                    val drags = profile.drags(part)
                    // What's paused behind it: sliders, or drag gestures' actions.
                    val paused = report.pausedSliders.filter { it.profile == index && it.part == part }.distinctBy { it.pair }.size +
                        report.paused.count { it.place == index && it.gesture.drag && it.gesture.part == part }
                    addView(gestureRow(R.drawable.ic_move_up_right, "${part.label} drags", if (drags.sliders) "Sliders" else "Gestures", false, count = paused) {
                        DragsActivity.open(this@GesturesActivity, profile.id, part)
                    })
                }
            }))
            val own = profile.drawings.keys.count { Drawings.load(this).get(it) != null }
            shown.addView(card("Drawings", list().apply {
                addView(navRow(R.drawable.ic_pencil, "In this profile", detail = if (own == 0) "The shared ones" else "$own of its own") {
                    DrawingsActivity.open(this@GesturesActivity, profile.id)
                })
            }))
        }

        every.removeAllViews()
        val controls = Profiles.band(this)
        val set = Builtin.entries.mapNotNull { b -> controls[b]?.let { b.label } }
        every.addView(navRow(R.drawable.ic_power, "Band controls",
            detail = if (set.isEmpty()) "None" else set.joinToString(", "),
            count = Builtin.entries.sumOf { report.count(it) }) { open<BandControlsActivity>() })
        val taught = Drawings.load(this).drawings.size
        every.addView(navRow(R.drawable.ic_pencil, "Drawings", detail = when (taught) {
            0 -> "None yet"
            1 -> "1"
            else -> "$taught"
        }, count = report.count(Builtin.DRAW)) { DrawingsActivity.open(this) })
        val sequences = Profiles.sequences(this).sequences.size
        every.addView(navRow(R.drawable.ic_list_ordered, "Sequences", detail = if (sequences == 0) "None yet" else "$sequences") {
            open<SequencesActivity>()
        })
        val writer = Bands.writer(this)
        every.addView(navRow(R.drawable.ic_pencil, "Handwriting", detail = when {
            writer == null -> "Off"
            Bands.two(this) -> "On · ${Bands.name(this, writer)}"
            else -> "On"
        }) { open<HandwritingActivity>() })
        every.addView(homeDevicesRow())
        val prefs = Prefs(this)
        val calls = Gesture.entries.count { !it.drag && prefs.callActionId(it) != Mappings.AS_USUAL }
        every.addView(navRow(R.drawable.ic_phone, "During calls", detail = if (calls > 0) "$calls set" else "As usual", count = report.count(null as Int?)) {
            open<CallsActivity>()
        })
        // BandDroid: the gestures while the mouse is on.
        val mouseSet = Gesture.entries.count { !it.drag && prefs.mouseActionId(it) != Mappings.AS_USUAL }
        every.addView(navRow(R.drawable.ic_mouse_pointer_click, "Mouse mode", detail = "$mouseSet set") {
            open<MouseLayerActivity>()
        })
        // BandDroid: Gesture Lab (raw muscle readings, toward new gestures).
        every.addView(navRow(R.drawable.ic_activity, "Gesture Lab",
            detail = if (BandService.instance?.labLink()?.emgWanted == true) "Readings on" else null) {
            open<LabActivity>()
        })

        switching.removeAllViews()
        if (list.profiles.size > 1) {
            switching.addView(card("Switching profiles", list().apply {
                addView(toggleRow("Say the name", "As well as the pop-up", Profiles.speak(context)) {
                    Profiles.setSpeak(applicationContext, it)
                })
                addView(toggleRow("Vibrate", "Once for next, twice for previous", Profiles.vibrate(context)) {
                    Profiles.setVibrate(applicationContext, it)
                })
            }))
            switching.addView(note("Next and Previous profile are band controls: by default an index and a middle triple tap."))
        }
    }

    /** A new profile: empty (the defaults) or a ready-made one; it opens on the Gestures tab. */
    private fun newProfile() = choose(
        "New profile",
        listOf(Option("Empty", false, R.drawable.ic_layers), Option("Navigate", false, R.drawable.ic_scan_line)),
        heading = "Profile",
    ) { index ->
        val navigate = index == 1
        val made = Profiles.update(applicationContext) { list ->
            val (added, profile) = if (navigate) {
                list.added(Profiles.defaultMap(this) + Presets.navigate, DialChoice.NAVIGATE.key)
            } else {
                list.added(Profiles.defaultMap(this), DialChoice.VOLUME.key)
            }
            if (navigate) added.renamed(profile.id, "Navigate") else added
        }.profiles.last()
        Bands.profileAdded(applicationContext, made.id)
        BandService.instance?.remap()
        profileId = made.id
        render()
    }

    /**
     * What band-core finds worth a warning in the whole set, and what it can't use as set
     * (invalid); only notes, nothing is blocked. Each an amber line.
     */
    private fun showWarnings(report: Report) {
        val list = Profiles.load(this)
        val notes = report.warnings.mapNotNull { kind ->
            when (kind) {
                "no-controls" -> "No gesture turns the controls on and off. You can still do it from the app."
                "no-way-out" -> "No gesture switches profiles. Use the app or the widget to switch."
                "draw-on-tap" -> "Draw is on a single tap: while drawing, a short pinch is that tap, and it cancels the drawing."
                else -> null
            }
        }
        val invalid = report.invalid.mapNotNull { line ->
            val words = line.split(' ')
            when (words[0]) {
                "binding" -> {
                    val place = words.getOrNull(1)?.toIntOrNull()?.let { list.profiles.getOrNull(it)?.name } ?: "During calls"
                    val gesture = Gesture.of(words.getOrNull(2))?.label ?: words.getOrNull(2)
                    "$place: $gesture has more than two palm overrides, so its normal action never runs. Remove one."
                }
                "band" -> Builtin.of(words.getOrNull(1))?.let { "${it.label} is limited to no palm position or to all three: pick Any position or one or two." }
                "draw-cant-cancel" -> "Draw on a triple tap or a drag can't cancel its drawing: it ends by itself, or with the pad's close button."
                else -> null
            }
        }
        val error = report.error?.let { "The band's rules couldn't read your settings ($it): what's paused or wrong isn't shown." }
        val texts = listOfNotNull(error) + invalid + notes
        warnings.removeAllViews()
        // What a gesture needs from the phone and doesn't have yet (Setup's steps for them).
        val needs = Setup.steps(this).filter { it.required && !it.done && it.title in NEEDED }
        for (step in needs) warnings.addView(warnLine("${step.title}: not set up", "Set up") { open<SetupActivity>() })
        for (warning in texts) warnings.addView(warnLine(warning))
        warnings.visibility = if (texts.isEmpty() && needs.isEmpty()) View.GONE else View.VISIBLE
    }

    companion object {
        /** Setup's steps that only gestures need: missing, they're an amber line here too. */
        private val NEEDED = setOf("Screen gestures", "Screen navigation", "Open apps from gestures", "Brightness access", "Notification access", "Phone calls")

        /** The profile to show first. */
        const val EXTRA_PROFILE = "profile"
        /** Open with the New profile picker. */
        const val EXTRA_NEW = "new"

        fun open(context: Context, profile: String) =
            context.startActivity(Intent(context, GesturesActivity::class.java).putExtra(EXTRA_PROFILE, profile))
    }
}

/** Band controls: the gestures that work the same in every profile (mockup 1's card, now a page). */
class BandControlsActivity : GestureScreen() {
    private lateinit var rows: LinearLayout
    private lateinit var note: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rows = list()
        note = note("")
        show(pageColumn().apply {
            addView(card(null, rows))
            addView(note)
        }, title = "Band controls")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun render() {
        val report = Report.of(this)
        val controls = Profiles.band(this)
        rows.removeAllViews()
        for (builtin in Builtin.entries) {
            val at = controls[builtin]
            // The palm positions on a line of their own.
            val detail = at?.let { c -> c.gesture.label + (c.palms?.let { "\n" + it.words() } ?: "") } ?: "Nothing"
            rows.addView(navRow(builtin.icon, builtin.label, detail = detail, count = report.count(builtin)) {
                BandControlActivity.open(this, builtin)
            })
        }
        note.text = "They work in every profile; a gesture they use waits in each profile until it's free again."
    }
}

/** Sequences: several actions in a row on one gesture, the library every profile uses. */
class SequencesActivity : GestureScreen() {
    private lateinit var rows: LinearLayout
    private lateinit var empty: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rows = list()
        empty = note("Several actions in a row on one gesture, with waits between: build one, or record what you do in an app.")
        show(pageColumn().apply {
            addView(card(null, rows))
            addView(empty)
        }, title = "Sequences")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun render() {
        val library = Profiles.sequences(this).sequences
        rows.removeAllViews()
        for (sequence in library) {
            val steps = sequence.steps.count { Sequences.waitMs(it) == null }
            rows.addView(navRow(R.drawable.ic_list_ordered, sequence.name, detail = if (steps == 1) "1 step" else "$steps steps") {
                SequenceActivity.open(this, sequence.id)
            })
        }
        rows.addView(navRow(R.drawable.ic_plus, "New sequence") {
            val made = Profiles.updateSequences(applicationContext) { it.added().first }.sequences.last()
            SequenceActivity.open(this, made.id)
        })
        empty.visibility = if (library.isEmpty()) View.VISIBLE else View.GONE
    }
}
