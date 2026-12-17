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

    private fun render() {
        players.removeAllViews()
        // One player against the computer, or two.
        val solo = Arcade.solo(this)
        val one = segment("1 player") { if (!solo) { Arcade.setSolo(this, true); refresh() } }
        val two = segment("2 players") { if (solo) { Arcade.setSolo(this, false); refresh() } }
        markSegment(one, solo)
        markSegment(two, !solo)
        players.addView(segmented(one, two), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dpi(8f) })
        for (player in 0..1) {
            val seat = Arcade.seat(this, player)
            val detail = Arcade.seatName(this, seat) + when (seat) {
                is Arcade.Seat.Band -> if (BandService.instance?.isConnected(seat.slot) == true) "" else " · not connected"
                else -> ""
            }
            players.addView(navRow(R.drawable.ic_hand, "Player ${player + 1}", detail = detail) { pick(player) })
        }
        // One player: against the computer, or alone (in the games that allow it).
        if (solo) {
            val alone = Arcade.seat(this, 1) == Arcade.Seat.Nobody
            val computer = segment("Computer") { if (alone) { Arcade.setSeat(this, 1, Arcade.Seat.Computer); refresh() } }
            val nobody = segment("None") { if (!alone) { Arcade.setSeat(this, 1, Arcade.Seat.Nobody); refresh() } }
            markSegment(computer, !alone)
            markSegment(nobody, alone)
            players.addView(settingRow("Opponent", "None: just you, where a game allows it", segmented(computer, nobody)))
        }
        // How well the computer plays, when it plays.
        if (Arcade.seat(this, 0) == Arcade.Seat.Computer || Arcade.seat(this, 1) == Arcade.Seat.Computer) {
            val level = Arcade.level(this)
            val levels = listOf("Easy", "Normal", "Hard").mapIndexed { i, name ->
                segment(name) { Arcade.setLevel(this, i); render() }.also { markSegment(it, i == level) }
            }
            players.addView(settingRow("Computer", "How well it plays", segmented(*levels.toTypedArray())))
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
            setOnClickListener { ArcadeGameActivity.open(this@ArcadeActivity, game.id) }
        }
        addView(frame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(column(gap = 3f).apply {
            addView(Cb.text(context, 15f, R.font.geist_bold, Cb.INK_900).apply { text = game.name })
            addView(Cb.text(context, 12f, color = Cb.INK_500).apply { text = detail(game) })
        })
    }

    /** A game's line under its tile: for a high-score game the best so far; alone, whether it needs the computer. */
    private fun detail(game: Games.Info) = when {
        Arcade.seat(this, 1) == Arcade.Seat.Nobody && !game.solo -> "Two players: you play the computer"
        game.id == "siege" -> DroneSiege.scores(this).firstOrNull()?.let { "Best $it" } ?: game.line
        else -> game.line
    }

    /** Players and games both: a change that alters the tiles' lines. */
    private fun refresh() {
        render()
        renderGames()
        for (view in previews) view.resume()
    }

    /** The seats a player can take: each band, the touch screen, the computer. */
    private fun pick(player: Int) {
        val current = Arcade.seat(this, player)
        val seats = Bands.inOrder(this).map { Arcade.Seat.Band(it) } + listOf(Arcade.Seat.Touch, Arcade.Seat.Computer)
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

    /** Player 1's band buzzes once, then player 2's twice, so each knows which they are. */
    private fun check() {
        val service = BandService.instance ?: return
        val scale = Arcade.Settings(this).buzz
        (Arcade.seat(this, 0) as? Arcade.Seat.Band)?.let { service.arcadeBuzz(it.slot, Arcade.scaled(Arcade.Buzzes.GO, scale)) }
        (Arcade.seat(this, 1) as? Arcade.Seat.Band)?.let { seat ->
            main.postDelayed({ service.arcadeBuzz(seat.slot, Arcade.scaled(Arcade.Buzzes.SCORE, scale)) }, 900)
        }
    }
}
