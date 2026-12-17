package dev.kb896.airgestures

import android.os.Bundle
import android.text.format.DateUtils
import android.widget.LinearLayout

/**
 * BandDroid: Your bands. Every band this phone knows: the ones in use (connected, not nearby,
 * resting on the charger, switched off) and the ones used before, to bring back without a new
 * claim. Also how two bands are worn: a spare for one wrist, or one on each.
 */
class BandsActivity : Screen() {
    private lateinit var wearing: LinearLayout
    private lateinit var inUse: LinearLayout
    private lateinit var before: LinearLayout
    private lateinit var beforeCard: LinearLayout
    private val watch: (BandService.State) -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wearing = column(gap = 8f)
        inUse = column(gap = 4f)
        before = column(gap = 4f)
        beforeCard = card("Other bands", before)
        show(pageColumn().apply {
            addView(card("In use", inUse))
            addView(beforeCard)
            addView(card("With two bands", wearing))
            addView(note("Profiles follow the wrist: a band on your right wrist uses the right wrist's profiles, whichever band it is."))
        }, title = "Bands")
    }

    override fun onResume() {
        super.onResume()
        for (slot in 0 until Bands.MAX) BandService.stateOf(slot).observe(watch)
        render()
    }

    override fun onPause() {
        super.onPause()
        for (slot in 0 until Bands.MAX) BandService.stateOf(slot).remove(watch)
    }

    private fun ago(time: Long) = if (time <= 0) "never seen" else
        DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().lowercase()

    private fun wristLabel(wrist: String?) = when (wrist) { "left" -> "Left wrist"; "right" -> "Right wrist"; else -> null }

    private fun render() {
        val stored = BandRegistry.all(this).associateBy { it.id }

        inUse.removeAllViews()
        for (slot in Bands.slots(this)) {
            val prefs = Prefs(this, slot)
            val state = BandService.stateOf(slot).value
            val claimed = Identity.keyFile(this, slot).exists()
            val entry = BandRegistry.idOf(this, slot)?.let { stored[it] }
            val status = when {
                !claimed && Identity.unconfirmed(this, slot) -> "Claimed, connect to confirm"
                !claimed -> "Not claimed yet: claim it in Setup"
                state.phase == Phase.CONNECTED && prefs.resting -> "Resting on the charger"
                state.phase == Phase.CONNECTED && state.paused -> "Connected · controls off"
                state.phase == Phase.CONNECTED -> "Connected"
                state.phase == Phase.CONNECTING -> "Connecting…"
                state.phase == Phase.SEARCHING -> "Not nearby · seen ${ago(entry?.lastSeen ?: 0)}"
                !prefs.connect -> "Connection off"
                else -> "Off"
            }
            val battery = state.battery?.let { "$it%" + if (state.charging) " charging" else "" }
            val detail = listOfNotNull(wristLabel(Bands.wrist(this, slot)), battery).joinToString(" · ")
            inUse.addView(column(gap = 4f).apply {
                setPadding(0, 0, 0, dpi(8f))
                addView(bandRow(Bands.name(this@BandsActivity, slot), status, detail, active = state.phase == Phase.CONNECTED).apply {
                    addView(iconButton(R.drawable.ic_pencil, "Rename", filled = false) {
                        ask("Name this band", Bands.name(this@BandsActivity, slot), "Save", "Empty: its own name") { name ->
                            Bands.rename(this@BandsActivity, slot, name)
                            render()
                        }
                    })
                })
                if (claimed) addView(row(gap = 8f).apply {
                    val connected = state.phase == Phase.CONNECTED
                    addView(pill("Test buzz", R.drawable.ic_zap) {
                        if (connected) BandService.instance?.arcadeBuzz(slot, Arcade.Buzzes.HIT)
                    }.first.apply { alpha = if (connected) 1f else .4f }, weighted())
                    addView(pill(if (prefs.connect) "Disconnect" else "Connect") {
                        BandService.connect(this@BandsActivity, slot, !prefs.connect)
                        render()
                    }.first, weighted())
                })
            })
        }
        val canAdd = !Bands.two(this) && Identity.keyFile(this, 0).exists()
        if (canAdd) inUse.addView(navRow(R.drawable.ic_plus, "Add a band", detail = "Claim a new one") { addBand(null) })

        before.removeAllViews()
        val old = BandRegistry.stored(this)
        beforeCard.visibility = if (old.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        for (entry in old) {
            val detail = listOfNotNull(wristLabel(entry.wrist), entry.battery?.let { "$it% last time" }).joinToString(" · ")
            before.addView(bandRow(Bands.nicknameOf(this, entry.id) ?: Bands.shortName(entry.name), "Last here ${ago(entry.lastSeen)}", detail, active = false).apply {
                addView(pill("Use") { use(entry) }.first)
            })
        }

        wearing.removeAllViews()
        val mode = Bands.mode(this)
        wearing.setPadding(0, dpi(6f), 0, dpi(4f))
        wearing.addView(Cb.text(this, 16f, color = Cb.INK_900).apply { text = "Wear them" })
        wearing.addView(segmented(
            segment("Take turns") { setMode("spare") }.also { markSegment(it, mode == "spare") },
            segment("One each wrist") { setMode("both") }.also { markSegment(it, mode == "both") },
        ))
        wearing.addView(Cb.text(this, 13f, color = Cb.INK_500).apply {
            text = if (mode == "spare") "Take turns: same wrist, same profiles"
            else "One each wrist: each wrist has its own profiles"
            setLineSpacing(0f, 1.25f)
        })
    }

    private fun setMode(mode: String) {
        if (mode == Bands.mode(this)) return
        BandService.instance?.let { Bands.setMode(it, mode) } ?: Bands.setMode(this, mode)
        render()
    }

    /** A band: its name and state, a quiet detail line; actions go on the right. */
    private fun bandRow(name: String, status: String, detail: String, active: Boolean) = row(gap = 12f).apply {
        setPadding(dpi(4f), dpi(10f), dpi(4f), dpi(10f))
        addView(icon(R.drawable.ic_circle_dot, 14f, if (active) Cb.INK_900 else Cb.INK_400))
        addView(column(gap = 2f).apply {
            addView(Cb.text(context, 15f, R.font.geist_medium, Cb.INK_900).apply { text = name })
            addView(Cb.text(context, 13f, color = if (active) Cb.INK_700 else Cb.INK_500).apply { text = status })
            if (detail.isNotEmpty()) addView(Cb.text(context, 12f, color = Cb.INK_500).apply { text = detail })
        }, weighted())
    }

    /** Bring a band used before back: into the free slot, or in place of one of the bands in use. */
    private fun use(entry: BandRegistry.Entry) {
        val name = Bands.shortName(entry.name)
        if (!Bands.two(this) && !Identity.keyFile(this, 0).exists()) {
            swap(entry, 0)
            return
        }
        if (!Bands.two(this)) {
            addBand(entry)
            return
        }
        val slots = Bands.slots(this).toList()
        choose(
            "Use $name instead of",
            slots.map { Option(Bands.name(this, it), false, R.drawable.ic_rotate_cw) },
            heading = "Band",
            note = "The band it replaces moves to Other bands.",
        ) { swap(entry, slots[it]) }
    }

    /** Put [entry] in [slot], keeping whatever was there in the library. */
    private fun swap(entry: BandRegistry.Entry, slot: Int) {
        val running = BandService.instance != null
        BandRegistry.remember(this, slot, seen = false)
        BandService.stop(this)
        BandRegistry.restore(this, entry.id, slot)
        BatteryLog.clear(this, slot)
        Prefs(this, slot).connect = true
        if (running || Bands.slots(this).any { Prefs(this, it).connect }) BandService.start(this)
        toast("${Bands.shortName(entry.name)} is back. If it doesn't connect, put it in pairing mode once")
        render()
    }

    /** A second band: worn as a spare on this wrist or on the other one; [entry] a band used before, else claimed next. */
    private fun addBand(entry: BandRegistry.Entry?) = choose(
        "Where does it go?",
        listOf(
            Option("Take turns", Bands.mode(this) == "spare", R.drawable.ic_rotate_cw, detail = "Same wrist"),
            Option("One each wrist", Bands.mode(this) == "both", R.drawable.ic_hand, detail = "Both at once"),
        ),
        heading = "Wearing",
    ) { picked ->
        Bands.setMode(this, if (picked == 0) "spare" else "both")
        Bands.add(this)
        if (entry != null) swap(entry, 1)
        else {
            toast("Now claim it in Setup (band in pairing mode), or import its key")
            open<SetupActivity>()
        }
        render()
    }

    private fun toast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()
}
