package dev.kb896.airgestures

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * BandDroid: the Arcade's lobby. Who plays (each player a band, the touch screen or the
 * computer), the Arcade's settings, and the games: a gallery of tiles, each one playing itself.
 * A game takes over the bands while it's open.
 */
class ArcadeActivity : Screen() {
    private lateinit var players: LinearLayout
    private lateinit var games: LinearLayout
    private val previews = ArrayList<GameView>()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        players = column()
        games = column(gap = 12f)
        // BandDroid 0.11: a tab of its own; Arcade settings is the gear in its header.
        showTab(pageColumn().apply {
            addView(note("Bands only control the game while it's open."))
            addView(card("Players", column(gap = 8f).apply {
                addView(players)
                addView(row(gap = 10f).apply {
                    addView(pill("Test buzz", R.drawable.ic_zap) { check() }.first)
                })
            }))
            addView(card("Games", games))
        }, Tab.ARCADE, "Arcade", iconButton(R.drawable.ic_sliders, "Arcade settings") {
            startActivity(Intent(this@ArcadeActivity, ArcadeSettingsActivity::class.java))
        })
    }

    override fun onResume() {
        super.onResume()
        renderGames()
        render()
        for (view in previews) view.resume()
    }

    override fun onPause() {
        for (view in previews) view.pause()
        super.onPause()
    }

    /** The players: player 1, and player 2 for two-player games (each a band or the touch screen). */
    private fun render() {
        players.removeAllViews()
        for (player in 0..1) {
            val seat = if (player == 0) Arcade.seat(this, 0) else Arcade.partner(this)
            val detail = Arcade.seatName(this, seat) + when (seat) {
                is Arcade.Seat.Band -> if (BandService.instance?.isConnected(seat.slot) == true) "" else " · not connected"
                else -> ""
            }
            players.addView(navRow(R.drawable.ic_hand, "Player ${player + 1}", detail = detail) { pick(player) })
        }
    }

    /** The gallery: two tiles a row (three on a wide screen, such as an open Fold), each a game playing itself. */
    private fun renderGames() {
        for (view in previews) view.pause()
        previews.clear()
        games.removeAllViews()
        val perRow = if (resources.configuration.screenWidthDp >= 600) 3 else 2
        Games.all.chunked(perRow).forEach { chunk ->
            games.addView(row(gap = 12f).apply {
                for (game in chunk) addView(tile(game), weighted())
                repeat(perRow - chunk.size) { addView(FrameLayout(context), weighted()) }
            })
        }
    }

    private fun tile(game: Games.Info) = column(gap = 8f).apply {
        val preview = GameView(context, listOf(Arcade.Seat.Computer, Arcade.Seat.Computer), preview = true) { host -> Games.make(game.id, host) }
        previews += preview
        val frame = object : FrameLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = MeasureSpec.getSize(widthMeasureSpec)
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY))
            }
        }.apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(14f)
                setColor(ArcadeTheme.BACKGROUND)
            }
            clipToOutline = true
            addView(preview, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            // A play chip in the corner.
            addView(Cb.text(context, 11f, R.font.geist_bold, ArcadeTheme.BACKGROUND).apply {
                text = "PLAY"
                letterSpacing = .08f
                setPadding(dpi(9f), dpi(5f), dpi(9f), dpi(5f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(999f)
                    setColor(ArcadeTheme.PLAYERS[Games.all.indexOf(game) % 2])
                }
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
                setMargins(0, 0, dpi(8f), dpi(8f))
            })
            isClickable = true
            foreground = ripple(14f)
            contentDescription = game.name
            setOnClickListener { play(game) }
        }
        addView(frame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(column(gap = 3f).apply {
            addView(Cb.text(context, 15f, R.font.geist_bold, Cb.INK_900).apply { text = game.name })
            addView(Cb.text(context, 12f, color = Cb.INK_500).apply { text = detail(game) })
        })
    }

    /** A game's line under its tile; for a high-score game, the best so far. */
    private fun detail(game: Games.Info) =
        if (game.id == "siege") DroneSiege.scores(this).firstOrNull()?.let { "Best $it" } ?: game.line else game.line

    /**
     * A game picked: how to play it, from the ways it allows. Just me (solo games), Vs computer
     * with its level as three buttons on the row (the last used marked), or Two players.
     */
    private fun play(game: Games.Info) {
        var dialog: android.app.Dialog? = null
        fun way(iconRes: Int, label: String, detail: String? = null, trailing: android.view.View? = null, onClick: (() -> Unit)?) = row(gap = 12f).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dpi(10f), dpi(11f), dpi(10f), dpi(11f))
            addView(icon(iconRes, 16f))
            addView(Cb.text(context, 15f, R.font.geist_regular, Cb.INK_900).apply { text = label; isSingleLine = true }, weighted())
            if (detail != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = detail; isSingleLine = true })
            if (trailing != null) addView(trailing)
            if (onClick != null) {
                isClickable = true
                background = ripple(10f)
                setOnClickListener { dialog?.dismiss(); onClick() }
            }
        }
        val partner = Arcade.partner(this)
        val level = Arcade.level(this)
        val body = column(gap = 2f).apply {
            if (game.solo) addView(way(R.drawable.ic_hand, "Just me") { start(game, Arcade.MODE_SOLO) })
            val levels = LEVELS.mapIndexed { i, name ->
                segment(name) {
                    dialog?.dismiss()
                    Arcade.setLevel(this@ArcadeActivity, i)
                    start(game, Arcade.MODE_COMPUTER)
                }.also { markSegment(it, i == level && Arcade.mode(this@ArcadeActivity, game.id) == Arcade.MODE_COMPUTER) }
            }
            addView(way(R.drawable.ic_zap, "Vs computer", trailing = segmented(*levels.toTypedArray()), onClick = null))
            addView(way(R.drawable.ic_bluetooth, "Two players", detail = Arcade.seatName(this@ArcadeActivity, partner)) {
                if (ready(partner)) start(game, Arcade.MODE_TWO) else connectOther(game)
            })
        }
        dialog = sheet(game.name, body, "Cancel", cancel = false) { true }
    }

    private fun start(game: Games.Info, mode: String) {
        Arcade.setMode(this, game.id, mode)
        ArcadeGameActivity.open(this, game.id, mode)
    }

    /** Player 2 can play now: on the touch screen, or a connected band. */
    private fun ready(seat: Arcade.Seat) = seat !is Arcade.Seat.Band || BandService.instance?.isConnected(seat.slot) == true

    /** Two players, but player 2's band isn't connected: connect one, play on the screen, or add a band. */
    private fun connectOther(game: Games.Info) {
        val mine = Arcade.seat(this, 0)
        val bands = Bands.inOrder(this).filter { mine != Arcade.Seat.Band(it) }
        val options = bands.map { slot ->
            Option(Bands.name(this, slot), false, R.drawable.ic_bluetooth, detail = if (BandService.instance?.isConnected(slot) == true) "Connected" else "Connect")
        } + Option("Touch screen", false, R.drawable.ic_hand, detail = "Player 2 taps here") +
            (if (bands.isEmpty()) listOf(Option("Add a band", false, R.drawable.ic_plus)) else emptyList())
        val note = if (bands.isEmpty()) "Add a second band, or play on the touch screen." else "Connect player 2's band, or play on the touch screen."
        choose("Player 2", options, heading = "Two players", note = note) { index ->
            when {
                index < bands.size -> {
                    val slot = bands[index]
                    Arcade.setSeat(this, 1, Arcade.Seat.Band(slot))
                    // It joins the game once connected (the game asks again every second).
                    if (BandService.instance?.isConnected(slot) != true) BandService.connect(this, slot, true)
                    start(game, Arcade.MODE_TWO)
                }
                index == bands.size -> {
                    Arcade.setSeat(this, 1, Arcade.Seat.Touch)
                    start(game, Arcade.MODE_TWO)
                }
                else -> startActivity(Intent(this, BandsActivity::class.java))
            }
        }
    }

    /** The seats a player can take: each band, or the touch screen. */
    private fun pick(player: Int) {
        val current = if (player == 0) Arcade.seat(this, 0) else Arcade.partner(this)
        val seats = Bands.inOrder(this).map { Arcade.Seat.Band(it) } + listOf(Arcade.Seat.Touch)
        val options = seats.map { seat ->
            Option(
                Arcade.seatName(this, seat),
                seat == current,
                when (seat) {
                    is Arcade.Seat.Band -> R.drawable.ic_bluetooth
                    Arcade.Seat.Touch -> R.drawable.ic_hand
                    Arcade.Seat.Computer, Arcade.Seat.Nobody -> R.drawable.ic_zap
                },
                detail = (seat as? Arcade.Seat.Band)?.let { if (BandService.instance?.isConnected(it.slot) == true) "Connected" else "Not connected" },
            )
        }
        choose("Player ${player + 1}", options, heading = "Arcade") { index ->
            Arcade.setSeat(this, player, seats[index])
            render()
        }
    }

    private companion object {
        val LEVELS = listOf("Easy", "Medium", "Hard")
    }

    /** Player 1's band buzzes once, then player 2's twice, so each knows which they are. */
    private fun check() {
        val service = BandService.instance ?: return
        val scale = Arcade.Settings(this).buzz
        (Arcade.seat(this, 0) as? Arcade.Seat.Band)?.let { service.arcadeBuzz(it.slot, Arcade.scaled(Arcade.Buzzes.GO, scale)) }
        (Arcade.partner(this) as? Arcade.Seat.Band)?.let { seat ->
            main.postDelayed({ service.arcadeBuzz(seat.slot, Arcade.scaled(Arcade.Buzzes.SCORE, scale)) }, 900)
        }
    }
}
