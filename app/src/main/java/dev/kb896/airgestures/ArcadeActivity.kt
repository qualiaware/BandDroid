package dev.kb896.airgestures

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout

/**
 * BandDroid: the Arcade's lobby. Who plays (each player a band, the touch screen or the
 * computer) and the games. A game takes over the bands while it's open.
 */
class ArcadeActivity : Screen() {
    private lateinit var players: LinearLayout
    private lateinit var games: LinearLayout
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        players = column()
        games = column()
        show(pageColumn().apply {
            addView(note("Games take over your bands while they're open."))
            addView(card("Players", column(gap = 8f).apply {
                addView(players)
                addView(row(gap = 10f).apply {
                    addView(pill("Buzz to check", R.drawable.ic_zap) { check() }.first)
                })
            }))
            addView(card("Games", games))
        }, title = "Arcade")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        games.removeAllViews()
        for (game in Games.all) games.addView(navRow(R.drawable.ic_gamepad, game.name, detail = detail(game)) {
            ArcadeGameActivity.open(this, game.id)
        })
        players.removeAllViews()
        // One player against the computer, or two.
        val solo = Arcade.solo(this)
        val one = segment("1 player") { if (!solo) { Arcade.setSolo(this, true); render() } }
        val two = segment("2 players") { if (solo) { Arcade.setSolo(this, false); render() } }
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
        // How well the computer plays, when it plays.
        if (Arcade.seat(this, 0) == Arcade.Seat.Computer || Arcade.seat(this, 1) == Arcade.Seat.Computer) {
            val level = Arcade.level(this)
            val levels = listOf("Easy", "Normal", "Hard").mapIndexed { i, name ->
                segment(name) { Arcade.setLevel(this, i); render() }.also { markSegment(it, i == level) }
            }
            players.addView(settingRow("Computer", "How well it plays", segmented(*levels.toTypedArray())))
        }
    }

    /** A game's line in the list; for a high-score game, the best so far. */
    private fun detail(game: Games.Info) =
        if (game.id == "siege") DroneSiege.scores(this).firstOrNull()?.let { "Best $it" } ?: game.line else game.line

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
                    Arcade.Seat.Computer -> R.drawable.ic_zap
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
        (Arcade.seat(this, 0) as? Arcade.Seat.Band)?.let { service.arcadeBuzz(it.slot, Arcade.Buzzes.GO) }
        (Arcade.seat(this, 1) as? Arcade.Seat.Band)?.let { seat ->
            main.postDelayed({ service.arcadeBuzz(seat.slot, Arcade.Buzzes.SCORE) }, 900)
        }
    }
}
