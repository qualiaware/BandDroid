package dev.kb896.airgestures

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Home: is the band on, how much battery, what will my gestures do right now. The stage (the
 * battery and the band's render; tap it for the band sheet), the Controls switch, the profile in
 * force with all its gestures at a glance, Setup or a new version while there's one, Practice and
 * Activity. The other tabs are Gestures, Arcade and Settings.
 */
class MainActivity : Screen() {
    private val watch: (BandService.State) -> Unit = { render() }

    private lateinit var stage: FrameLayout
    private lateinit var controls: LinearLayout
    private lateinit var profileBlock: LinearLayout
    private lateinit var cards: LinearLayout
    /** The band sheet while it's open, to redraw with the band's state. */
    private var bandSheet: android.app.Dialog? = null
    private var bandSheetBody: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        stage = FrameLayout(this)
        controls = column()
        profileBlock = column(gap = 8f)
        cards = column(gap = 12f)
        val page = pageColumn().apply {
            addView(stage)
            addView(card(null, controls))
            addView(profileBlock)
            addView(cards)
            addView(card(null, list().apply {
                addView(navRow(R.drawable.ic_graduation_cap, "Practice") { open<PracticeActivity>() })
                addView(navRow(R.drawable.ic_activity, "Activity") { open<ActivityLogActivity>() })
            }))
        }
        showTab(page, Tab.HOME, "BandDroid")
        // The wordmark: the app's mark beside the name, in the tab title's place.
        titleView?.apply {
            // The wordmark stays sharp: no fringe at this size.
            (this as? FringeText)?.fringeDp = 0f
            textSize = 20f
            val mark = getDrawable(AppIcons.current(context).mark)!!.mutate().apply { setBounds(0, 0, dpi(26f), dpi(26f)) }
            setCompoundDrawablesRelative(mark, null, null, null)
            compoundDrawablePadding = dpi(10f)
        }
        requestPermissions(Setup.permissions, PERMISSIONS)
    }

    override fun onResume() {
        super.onResume()
        // A band added or removed elsewhere (Setup): the page follows.
        BandService.selectionChanged(this)
        BandService.state.observe(watch)
        for (slot in Bands.slots(this)) BandService.stateOf(slot).observe(watch)
        registerReceiver(bluetoothChanged, android.content.IntentFilter(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED))
        render()
        UpdateCheck.maybe(this) { runOnUiThread(::render) }
    }

    override fun onPause() {
        BandService.state.remove(watch)
        for (slot in 0 until Bands.MAX) BandService.stateOf(slot).remove(watch)
        runCatching { unregisterReceiver(bluetoothChanged) }
        super.onPause()
    }

    /** Bluetooth switched on or off: the stage and Setup follow. */
    private val bluetoothChanged = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) = render()
    }

    private fun openUrl(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    // ---- the stage ----

    /** A band's name for the screen: with one band, its own short name ("Band 4F2A"). */
    private fun bandName(slot: Int) = Bands.nickname(this, slot) ?: if (Bands.two(this)) Bands.name(this, slot)
        else Identity.bandName(this, slot)?.let(Bands::shortName) ?: "Your band"

    private fun sand() = Prefs(this).bandColor == "sand"

    /** The band's picture in its colour, full when it's on (or charging), dimmed when it's off. */
    private fun bandRender(state: BandService.State, slot: Int): Pair<Int, Float> {
        val connected = BandService.connected(this, slot) && state.phase == Phase.CONNECTED
        val res = if (sand()) R.drawable.band_sand else R.drawable.band_live
        return res to when {
            connected && (state.charging || !state.paused) -> 1f
            connected -> .75f
            else -> .55f
        }
    }

    /** The turning band, one per colour, kept so a redraw doesn't start the turn over. */
    private val turning = mutableMapOf<Boolean, android.graphics.drawable.Drawable?>()

    /** The band turning slowly (once every 12 s), for a band that's on; null if it can't be decoded. */
    private fun turningBand(): android.graphics.drawable.Drawable? = turning.getOrPut(sand()) {
        runCatching {
            val res = if (sand()) R.raw.band_turn_sand else R.raw.band_turn_black
            android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(resources, res))
                .also { (it as? android.graphics.drawable.AnimatedImageDrawable)?.start() }
        }.getOrNull()
    }

    private fun bandImage(res: Int, alpha: Float) = ImageView(this).apply {
        setImageResource(res)
        this.alpha = alpha
        scaleType = ImageView.ScaleType.FIT_CENTER
        adjustViewBounds = true
    }

    /** A battery number: the hero one big with the fringe, the other band's smaller. */
    private fun number(value: String, hero: Boolean) = (if (hero) FringeText(this) else TextView(this)).apply {
        typeface = Cb.font(context, R.font.geist_semibold)
        textSize = if (hero) 56f else 34f
        letterSpacing = -.04f
        includeFontPadding = false
        setTextColor(if (hero) Cb.INK_900 else Cb.INK_700)
        fontFeatureSettings = "tnum"
        text = value
    }

    private fun mono(text: String, color: Int = Cb.INK_500) = Cb.text(this, 11f, R.font.geist_mono_regular, color, .06f).apply {
        this.text = text.uppercase()
    }

    /** What a band is doing, in a caption's words, when it isn't simply worn. */
    private fun caption(state: BandService.State, slot: Int, hero: Boolean): String = when {
        !BandService.connected(this, slot) -> "Not connected"
        state.phase != Phase.CONNECTED -> "Searching"
        state.charging -> "Charging"
        state.paused -> "Controls off"
        Bands.two(this) && hero -> "In use"
        else -> "Battery"
    }

    private fun renderStage() {
        stage.removeAllViews()
        val slot = Bands.selected(this)
        val state = BandService.stateOf(slot).value
        val claiming = BandService.state.value.claiming
        val bluetooth = Setup.bluetoothOn(this)
        val running = BandService.connected(this, slot)
        val connected = running && state.phase == Phase.CONNECTED
        val other = Bands.slots(this).firstOrNull { it != slot }

        val left = column(gap = 14f)
        when {
            claiming -> left.addView(message("Claiming a band", "Progress is under Activity", "Stop") { stopClaim() })
            !bluetooth -> left.addView(message("Bluetooth is off", "The band connects over Bluetooth", "Turn on") { askForBluetooth() })
            !running -> left.addView(message("Not connected", bandName(slot), "Connect") { connect(slot, true) })
            !connected -> left.addView(message("Searching", bandName(slot), "Stop", solid = false) { connect(slot, false) })
            else -> {
                left.addView(column(gap = 6f).apply {
                    addView(number(state.battery?.toString() ?: "–", hero = true))
                    addView(mono(caption(state, slot, hero = true)))
                })
                if (other != null) {
                    val second = BandService.stateOf(other).value
                    val on = BandService.connected(this, other) && second.phase == Phase.CONNECTED
                    left.addView(column(gap = 4f).apply {
                        addView(number(if (on) second.battery?.toString() ?: "–" else "–", hero = false))
                        addView(mono(caption(second, other, hero = false)))
                    })
                } else {
                    addLast(left, state)
                }
            }
        }

        val renders = FrameLayout(this)
        val (res, alpha) = bandRender(state, slot)
        if (other != null) {
            val (otherRes, otherAlpha) = bandRender(BandService.stateOf(other).value, other)
            // The second band behind, top right, a little dimmer.
            renders.addView(bandImage(otherRes, otherAlpha * .8f),
                FrameLayout.LayoutParams(dpi(78f), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
            renders.addView(bandImage(res, alpha), FrameLayout.LayoutParams(dpi(110f), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
        } else {
            val image = bandImage(res, alpha)
            // A band that's on turns; one that's off, charging or not connected stands still.
            if (connected && !state.paused && !state.charging) turningBand()?.let { image.setImageDrawable(it) }
            renders.addView(image, FrameLayout.LayoutParams(dpi(140f), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END))
        }

        stage.addView(row(gap = 8f).apply {
            setPadding(dpi(18f), dpi(16f), dpi(8f), dpi(16f))
            minimumHeight = dpi(if (other != null) 200f else 186f)
            addView(left, weighted())
            addView(renders, LinearLayout.LayoutParams(dpi(150f), dpi(if (other != null) 180f else 166f)))
        })
        stage.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(if (Cb.dark) 0x14FFFFFF else 0xCCFFFFFF.toInt(), if (Cb.dark) 0x05FFFFFF else 0x66FFFFFF),
        ).apply {
            cornerRadius = dp(26f)
            setStroke(maxOf(1, dpi(1f)), Cb.HAIRLINE)
        }
        stage.foreground = ripple(26f)
        stage.isClickable = true
        stage.contentDescription = if (connected) "${bandName(slot)}: ${state.battery ?: "unknown"} % battery" else bandName(slot)
        stage.setOnClickListener { openBandSheet() }
    }

    /** The last gesture, quietly, under the battery. */
    private fun addLast(column: LinearLayout, state: BandService.State) {
        val last = state.lastGesture ?: return
        column.addView(mono("Last · $last", Cb.INK_400))
    }

    /** The stage when the band isn't on: what's going on, a line, and the button that fixes it. */
    private fun message(title: String, detail: String?, button: String, solid: Boolean = true, onClick: () -> Unit) = column(gap = 10f).apply {
        addView(Cb.text(context, 22f, R.font.geist_semibold, Cb.INK_900, -.01f).apply { text = title })
        if (detail != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = detail })
        addView(row().apply { addView(pill(button, solid = solid) { onClick() }.first) })
    }

    // ---- state ----

    /** One band's connection on or off (with two, the other keeps its own). */
    private fun connect(slot: Int, on: Boolean) {
        if (on) {
            if (!Setup.granted(this)) {
                requestPermissions(Setup.permissions, PERMISSIONS)
                return
            }
            if (!Setup.bluetoothOn(this)) {
                askForBluetooth()
                return
            }
        }
        BandService.connect(this, slot, on)
        render()
    }

    /** A finger is on the screen: redrawing now would pull views out from under it and stop the scroll. */
    private var touching = false
    private var renderWaiting = false

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> touching = true
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                touching = false
                // After the fling's first frames, so the list doesn't jump under it.
                if (renderWaiting) window.decorView.postDelayed({ if (!touching && renderWaiting) render() }, 350)
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun render() {
        if (touching) {
            renderWaiting = true
            return
        }
        renderWaiting = false
        renderStage()
        renderControls()
        renderProfile()
        renderCards()
        bandSheetBody?.let(::fillBandSheet)
    }

    private fun renderControls() {
        controls.removeAllViews()
        val state = BandService.state.value
        val paused = if (BandService.connected(this)) state.paused else Prefs(this).paused
        // The gesture that turns them on and off, when one does.
        val gesture = Profiles.band(this)[Builtin.CONTROLS]?.gesture
        controls.addView(toggleRow("Controls", gesture?.let { "Or ${it.label.lowercase()}" }, !paused, if (paused) R.drawable.ic_hand_off else R.drawable.ic_hand) { on ->
            BandService.instance?.setPaused(!on)
                ?: Prefs(this).let { it.paused = !on }
            render()
        })
    }

    /** The profile in force on the band shown, and its gestures at a glance. */
    private fun renderProfile() {
        profileBlock.removeAllViews()
        val slot = Bands.selected(this)
        val list = Bands.profiles(this, slot)
        val profile = list.active(Profiles.foreground)
        profileBlock.addView(row().apply {
            setPadding(dpi(2f), 0, dpi(2f), 0)
            addView(Cb.text(context, 11f, R.font.geist_mono_medium, Cb.INK_900, .08f).apply {
                text = (if (profile.name.contains("profile", ignoreCase = true)) "${profile.name} ›" else "${profile.name} profile ›").uppercase()
                minHeight = dpi(32f)
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                background = ripple()
                contentDescription = "Profile: ${profile.name}. Change"
                setOnClickListener { openProfileSheet() }
            })
            addView(View(context), weighted())
            addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                text = "All gestures"
                minHeight = dpi(32f)
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                background = ripple()
                setOnClickListener { goTab(Tab.GESTURES) }
            })
        })
        if (profile.sendAll) {
            profileBlock.addView(note("Every gesture goes to automation."))
            return
        }
        profileBlock.addView(overview(profile))
    }

    /** A gesture's shorthand under its cell: an arrow for a swipe, 1× 2× 3× for taps. */
    private fun shorthand(gesture: Gesture) = when (gesture) {
        Gesture.SWIPE_UP -> "↑"
        Gesture.SWIPE_DOWN -> "↓"
        Gesture.SWIPE_LEFT -> "←"
        Gesture.SWIPE_RIGHT -> "→"
        Gesture.INDEX_TAP, Gesture.MIDDLE_TAP -> "1×"
        Gesture.THUMB_DOUBLE, Gesture.INDEX_DOUBLE, Gesture.MIDDLE_DOUBLE -> "2×"
        Gesture.INDEX_TRIPLE, Gesture.MIDDLE_TRIPLE -> "3×"
        else -> "hold"
    }

    /**
     * Every gesture of the profile at a glance: a row per finger (the hand with it lit), a cell
     * per gesture with what it does as an icon and the gesture as shorthand under it. A band
     * control's icon has the fringe. Columns line up across the rows.
     */
    private fun overview(profile: Profile) = column(gap = 12f).apply {
        background = Cb.hairlineCard(context, 22f)
        setPadding(dpi(14f), dpi(14f), dpi(14f), dpi(12f))
        val controls = Profiles.band(this@MainActivity)
        val columns = Part.entries.maxOf { part -> Gesture.entries.count { it.part == part && !it.drag } }
        for (part in Part.entries) addView(row(gap = 6f).apply {
            gravity = Gravity.TOP
            addView(column(gap = 3f).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dpi(6f), 0, 0)
                addView(FingerGlyph(context, part), LinearLayout.LayoutParams(dpi(22f), dpi(22f)))
                addView(Cb.text(context, 9f, R.font.geist_mono_regular, Cb.INK_500, .06f).apply {
                    text = part.label.uppercase()
                    gravity = Gravity.CENTER
                })
            }, LinearLayout.LayoutParams(dpi(46f), LinearLayout.LayoutParams.WRAP_CONTENT))
            val gestures = Gesture.entries.filter { it.part == part && !it.drag }
            for (gesture in gestures) {
                val builtin = Builtin.entries.firstOrNull { controls[it]?.gesture == gesture }
                val id = profile.map[gesture.key] ?: gesture.default.id
                addView(cell(gesture, builtin, id, profile.id), weighted())
            }
            repeat(columns - gestures.size) { addView(View(context), weighted()) }
        })
    }

    /** One gesture in the overview; a tap opens it (a band control: Band controls). */
    private fun cell(gesture: Gesture, builtin: Builtin?, id: String, profile: String) = column(gap = 4f).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        val none = builtin == null && Action.of(id) == Action.NONE
        addView(FrameLayout(context).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(12f)
                setColor(if (none) 0 else Cb.TRACK)
                if (none) setStroke(maxOf(1, dpi(1f)), Cb.HAIRLINE)
            }
            val size = dpi(18f)
            if (builtin != null) {
                addView(fringeIcon(context, builtin.icon, size, Cb.INK_900, true), FrameLayout.LayoutParams(size + dpi(6f), size, Gravity.CENTER))
            } else if (!none) {
                addView(icon(Action.of(id).icon, 18f, Cb.INK_900), FrameLayout.LayoutParams(size, size, Gravity.CENTER))
            }
        }, LinearLayout.LayoutParams(dpi(38f), dpi(38f)))
        addView(Cb.text(context, 10f, R.font.geist_mono_regular, if (none) Cb.INK_400 else Cb.INK_700).apply {
            text = shorthand(gesture)
            gravity = Gravity.CENTER
        })
        isClickable = true
        background = ripple(12f)
        val what = builtin?.label ?: if (none) "nothing" else Labels.action(context, id)
        contentDescription = "${gesture.label}: $what"
        setOnClickListener {
            if (builtin != null) open<BandControlsActivity>() else GestureActivity.open(this@MainActivity, profile, gesture)
        }
    }

    /** Setup while steps are left, and a newer version when there is one. */
    private fun renderCards() {
        cards.removeAllViews()
        val pending = Setup.pending(this)
        if (pending > 0) cards.addView(actionCard("Setup", if (pending == 1) "1 step left" else "$pending steps left", "Continue", null) {
            open<SetupActivity>()
        })
        val release = UpdateCheck.available(this)
        if (release != null) {
            val version = release.tag.removePrefix("v")
            cards.addView(actionCard("$version is out", "What's new", "Update", { openUrl(UpdateCheck.RELEASES) }) {
                openUrl(UpdateCheck.apkUrl(this@MainActivity))
            })
        }
        cards.visibility = if (cards.childCount == 0) View.GONE else View.VISIBLE
    }

    /** A card with a title, a line (tappable when [onDetail]) and one solid button. */
    private fun actionCard(title: String, detail: String, button: String, onDetail: (() -> Unit)?, onButton: () -> Unit) = row(gap = 12f).apply {
        background = Cb.hairlineCard(context)
        setPadding(dpi(16f), dpi(8f), dpi(10f), dpi(8f))
        minimumHeight = dpi(60f)
        addView(column(gap = 2f).apply {
            addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = title })
            addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = detail })
            if (onDetail != null) {
                isClickable = true
                background = ripple()
                setOnClickListener { onDetail() }
            }
        }, weighted())
        addView(pill(button, solid = true) { onButton() }.first)
    }

    // ---- the band sheet ----

    private fun renameBand(slot: Int) = ask("Name this band", bandName(slot), "Save", "Empty: its own name") { name ->
        Bands.rename(this, slot, name)
        render()
    }

    private fun openBandSheet() {
        val body = column(gap = 12f)
        bandSheetBody = body
        fillBandSheet(body)
        bandSheet = bottomSheet(body).apply {
            setOnDismissListener {
                bandSheet = null
                bandSheetBody = null
            }
            show()
        }
    }

    /** The band shown on Home, in a sheet: its name and state, Test buzz, the details, the wrist. */
    private fun fillBandSheet(body: LinearLayout) {
        body.removeAllViews()
        val slot = Bands.selected(this)
        val state = BandService.stateOf(slot).value
        val running = BandService.connected(this, slot)
        val connected = running && state.phase == Phase.CONNECTED
        // With two: which band this sheet is about.
        if (Bands.two(this)) {
            val order = Bands.inOrder(this)
            body.addView(segmented(*order.map { each ->
                segment(Bands.name(this, each)) {
                    if (each != Bands.selected(this)) {
                        Bands.select(this, each)
                        BandService.selectionChanged(this)
                        render()
                    }
                }.also { markSegment(it, each == slot) }
            }.toTypedArray()))
        }
        body.addView(row(gap = 14f).apply {
            addView(bandImage(if (sand()) R.drawable.band_close_sand else R.drawable.band_close, if (connected) 1f else .7f),
                LinearLayout.LayoutParams(dpi(84f), dpi(92f)))
            addView(column(gap = 2f).apply {
                addView(row(gap = 6f).apply {
                    addView(Cb.text(context, 20f, R.font.geist_semibold, Cb.INK_900).apply { text = bandName(slot) })
                    addView(icon(R.drawable.ic_pencil, 15f, Cb.INK_500), LinearLayout.LayoutParams(dpi(15f), dpi(15f)))
                    isClickable = true
                    background = ripple(10f)
                    contentDescription = "Rename ${bandName(slot)}"
                    setOnClickListener { renameBand(slot) }
                })
                val status = when {
                    connected -> listOfNotNull("Connected", state.firmware?.let { "firmware ${Firmware.name(it)}" }).joinToString(" · ")
                    running -> "Searching"
                    else -> "Not connected"
                }
                addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = status })
            }, weighted())
        })
        body.addView(row(gap = 8f).apply {
            addView(pill("Test buzz", R.drawable.ic_zap) {
                if (connected) BandService.instance?.arcadeBuzz(slot, Arcade.Buzzes.HIT)
            }.first.apply { alpha = if (connected) 1f else .4f }, weighted())
            addView(pill(if (running) "Disconnect" else "Connect") { connect(slot, !running) }.first, weighted())
        })
        body.addView(card(null, list().apply {
            addView(valueRow("Battery", state.battery?.let { "$it %" + if (state.charging) " · charging" else "" } ?: "–"))
            addView(valueRow("Hand seen", state.hand?.replaceFirstChar { it.uppercase() } ?: "–"))
            addView(valueRow("Last gesture", state.lastGesture?.replaceFirstChar { it.uppercase() } ?: "None yet"))
            addView(valueRow("Gestures", state.gestures.toString()))
        }))
        // The wrist chosen here, else what the band reports.
        val wrist = Prefs(this, slot).hand.takeIf { it != "band" } ?: state.hand
        val left = segment("Left") { setHand("left") }.also { markSegment(it, wrist == "left") }
        val right = segment("Right") { setHand("right") }.also { markSegment(it, wrist == "right") }
        body.addView(card(null, column(gap = 8f).apply {
            setPadding(0, dpi(4f), 0, dpi(2f))
            addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = "Wrist" })
            addView(segmented(left, right))
            addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = "Turns swipes the right way round" })
        }))
        body.addView(card(null, list().apply {
            if (Bands.two(this@MainActivity)) {
                val label = Bands.wrist(this@MainActivity, slot)?.let { "Profiles on the $it wrist" } ?: "Profiles on this band"
                val detail = if (Bands.on(this@MainActivity, slot) == null) "All" else Bands.profiles(this@MainActivity, slot).profiles.joinToString(", ") { it.name }
                addView(navRow(R.drawable.ic_layers, label, detail = detail) { BandProfilesActivity.open(this@MainActivity, slot) })
            }
            val known = BandRegistry.all(this@MainActivity).size
            addView(navRow(R.drawable.ic_bluetooth, "Bands", detail = "$known paired") { open<BandsActivity>() })
            addView(navRow(R.drawable.ic_zap, "Band firmware", detail = state.firmware?.let { Firmware.name(it) }) { open<FirmwareActivity>() })
        }))
    }

    private fun valueRow(label: String, value: String) = row(gap = 12f).apply {
        minimumHeight = dpi(48f)
        addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = label }, weighted())
        addView(Cb.text(context, 14f, color = Cb.INK_500).apply { text = value; gravity = Gravity.END })
    }

    private fun setHand(hand: String) {
        BandService.instance?.setHand(hand) ?: Bands.setHand(this, Bands.selected(this), hand)
        render()
        // Judgement 16: a wrist this band has no palm positions for asks to calibrate (once a band is known).
        val band = Prefs(this).bandAddress ?: return
        if ((hand == "left" || hand == "right") && Calibrations.get(this, band, hand).palm == null) {
            val until = if (hand == "left") "every gesture on the left wrist counts as palm down" else "the right wrist uses positions measured on another hand"
            confirm(
                "Calibrate your $hand wrist?",
                "Palm positions are measured per band and wrist. Until you do, $until.",
                "Calibrate",
            ) { open<PalmCalibrationActivity>() }
        }
    }

    // ---- the profile sheet ----

    /** Pick the profile in force on the band this page shows, from the ones it uses. */
    private fun openProfileSheet() {
        val slot = Bands.selected(this)
        val list = Bands.profiles(this, slot)
        val all = Profiles.load(this)
        val active = list.active(Profiles.foreground)
        val locked = list.locked(Profiles.foreground)
        lateinit var dialog: android.app.Dialog
        val body = column(gap = 12f).apply {
            addView(column(gap = 2f).apply {
                addView(Cb.text(context, 20f, R.font.geist_semibold, Cb.INK_900).apply { text = "Profile" })
                addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                    text = if (locked) "The app in front has its own" else "Opening a linked app switches for you"
                })
            })
            addView(card(null, list().apply {
                for (profile in list.profiles) {
                    val apps = all.apps.filterValues { it == profile.id }.keys.map { Labels.appName(context, it) }
                    addView(row(gap = 12f).apply {
                        minimumHeight = dpi(54f)
                        setPadding(0, dpi(6f), 0, dpi(6f))
                        addView(Radio(context, profile.id == active.id))
                        addView(column(gap = 2f).apply {
                            addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = profile.name })
                            val detail = apps.joinToString(", ").ifEmpty { null }
                            if (detail != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                                text = detail
                                isSingleLine = true
                                ellipsize = android.text.TextUtils.TruncateAt.END
                            })
                        }, weighted())
                        isClickable = true
                        background = ripple()
                        setOnClickListener {
                            dialog.dismiss()
                            BandService.pickProfile(this@MainActivity, profile.id)
                            render()
                        }
                    })
                }
            }))
            addView(row(gap = 10f).apply {
                addView(pill("New profile") {
                    dialog.dismiss()
                    startActivity(Intent(this@MainActivity, GesturesActivity::class.java).putExtra(GesturesActivity.EXTRA_NEW, true))
                }.first, weighted())
                addView(pill("Edit gestures", solid = true) {
                    dialog.dismiss()
                    startActivity(Intent(this@MainActivity, GesturesActivity::class.java).putExtra(GesturesActivity.EXTRA_PROFILE, active.id))
                }.first, weighted())
            })
        }
        dialog = bottomSheet(body)
        dialog.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }
}

/** A radio mark: a ring, filled with a dot when [on]. */
class Radio(context: android.content.Context, private val on: Boolean) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val density = context.resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((22 * density).toInt(), (22 * density).toInt())

    override fun onDraw(canvas: android.graphics.Canvas) {
        val c = width / 2f
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 1.5f * density
        paint.color = if (on) Cb.INK_900 else Cb.INK_400
        canvas.drawCircle(c, c, c - paint.strokeWidth, paint)
        if (on) {
            paint.style = android.graphics.Paint.Style.FILL
            canvas.drawCircle(c, c, 5 * density, paint)
        }
    }
}
