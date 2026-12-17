package dev.kb896.airgestures

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * BandDroid: the Arcade. While a game is open it has the bands to itself: every band goes into
 * practice (gestures are reported, nothing runs, the built-ins such as Controls off don't act)
 * and into pointer mode (the forearm's movement and each pinch's press and release come as they
 * happen). The bridge's lines come here with the band they came from ([gesture], [press]); the
 * game reads each player's forearm with [pointer] and buzzes a player's band with [buzz].
 *
 * Players are set up in [ArcadeActivity]: each is a band (by slot), the touch screen, or the
 * computer. Notifications don't buzz while a game is open.
 */
object Arcade {
    /** Who plays as a player. */
    sealed interface Seat {
        data class Band(val slot: Int) : Seat
        data object Touch : Seat
        data object Computer : Seat
    }

    /** What a game hears from the players' bands (on the main thread). */
    interface Input {
        /** A pinch ("index" / "middle") pressed or let go, as it happens. */
        fun press(player: Int, finger: String, down: Boolean)
        /** A recognised gesture ("swipe left", "index tap", "thumb double tap", …), named on release. */
        fun gesture(player: Int, label: String)
    }

    /** A game is open: the bands are its. */
    @Volatile
    var playing = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private var seats: List<Seat> = emptyList()
    private var input: Input? = null

    // The players' seats, kept between visits.
    private const val SEAT = "banddroid.arcade.seat"

    private fun prefs(context: Context) = context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE)

    /** Player [player]'s seat (0 or 1): as chosen, else the bands left to right, then the computer. */
    fun seat(context: Context, player: Int): Seat {
        val stored = prefs(context).getString("$SEAT$player", null)
        val bands = Bands.inOrder(context)
        when {
            stored == "touch" -> return Seat.Touch
            stored == "computer" -> return Seat.Computer
            stored?.startsWith("band") == true -> stored.removePrefix("band").toIntOrNull()
                ?.takeIf { it in Bands.slots(context) }?.let { return Seat.Band(it) }
        }
        return bands.getOrNull(player)?.let { Seat.Band(it) } ?: if (player == 0) Seat.Touch else Seat.Computer
    }

    fun setSeat(context: Context, player: Int, seat: Seat) {
        val value = when (seat) {
            is Seat.Band -> "band${seat.slot}"
            Seat.Touch -> "touch"
            Seat.Computer -> "computer"
        }
        val edit = prefs(context).edit().putString("$SEAT$player", value)
        // One band can't be both players: the other player takes this one's old seat.
        val other = 1 - player
        if (seat is Seat.Band && seat(context, other) == seat) {
            val mine = seat(context, player)
            edit.putString("$SEAT$other", when (mine) {
                is Seat.Band -> if (mine == seat) "computer" else "band${mine.slot}"
                Seat.Touch -> "touch"
                Seat.Computer -> "computer"
            })
        }
        edit.apply()
    }

    // How well the computer plays: 0 Easy, 1 Normal, 2 Hard.
    private const val LEVEL = "banddroid.arcade.level"

    fun level(context: Context) = prefs(context).getInt(LEVEL, 1).coerceIn(0, 2)

    fun setLevel(context: Context, level: Int) = prefs(context).edit().putInt(LEVEL, level.coerceIn(0, 2)).apply()

    /** One player: player 2 is the computer. */
    fun solo(context: Context) = seat(context, 1) == Seat.Computer

    /** One player (player 2 the computer) or two (player 2 another band, else the touch screen). */
    fun setSolo(context: Context, solo: Boolean) {
        if (solo) return setSeat(context, 1, Seat.Computer)
        if (!solo(context)) return
        val mine = seat(context, 0)
        val other = Bands.inOrder(context).firstOrNull { mine != Seat.Band(it) }
        setSeat(context, 1, other?.let { Seat.Band(it) } ?: if (mine == Seat.Touch) Seat.Computer else Seat.Touch)
    }

    /** A seat's name for the lobby: the band's (Left band, Band 4F2A), Touch or Computer. */
    fun seatName(context: Context, seat: Seat) = when (seat) {
        is Seat.Band -> Bands.name(context, seat.slot)
        Seat.Touch -> "Touch screen"
        Seat.Computer -> "Computer"
    }

    /** A game opens: the bands seated go into practice and pointer mode; [listener] hears them. */
    fun start(players: List<Seat>, listener: Input) {
        if (Mouse.on) Mouse.stop()
        seats = players
        input = listener
        playing = true
        val service = BandService.instance ?: return
        // A lesson's practice, with nothing listening: the bridge reports gestures and runs nothing.
        service.startPractice(object : BandService.Practice {
            override fun gesture(label: String) = Unit
            override fun action(id: String) = Unit
        })
        keepPointer.run()
    }

    /** The game closed: the bands go back to their profiles. */
    fun stop() {
        if (!playing) return
        playing = false
        input = null
        main.removeCallbacks(keepPointer)
        val service = BandService.instance ?: return
        for (seat in seats) if (seat is Seat.Band) service.setMouse(false, seat.slot)
        service.endPractice()
        seats = emptyList()
    }

    /** Pointer mode on for the seated bands, again every second (a band that reconnected starts without it). */
    private val keepPointer = object : Runnable {
        override fun run() {
            if (!playing) return
            val service = BandService.instance
            for (seat in seats) if (seat is Seat.Band) service?.setMouse(true, seat.slot)
            main.postDelayed(this, 1000)
        }
    }

    private fun playerOf(slot: Int): Int? = seats.indexOfFirst { it is Seat.Band && it.slot == slot }.takeIf { it >= 0 }

    /** From the band service: a gesture on band [slot]. */
    fun gesture(slot: Int, label: String) {
        val player = playerOf(slot) ?: return
        input?.gesture(player, label)
    }

    /** From the band service: a pinch pressed or let go on band [slot]. */
    fun press(slot: Int, finger: String, down: Boolean) {
        val player = playerOf(slot) ?: return
        input?.press(player, finger, down)
    }

    /** Player [player]'s forearm since the last call, degrees (right, up); nothing for touch or the computer. */
    fun pointer(player: Int): Pair<Double, Double> {
        val seat = seats.getOrNull(player) as? Seat.Band ?: return 0.0 to 0.0
        return BandService.instance?.takePointer(seat.slot) ?: (0.0 to 0.0)
    }

    /** A buzz on player [player]'s band (see [Buzzes]); nothing for touch or the computer. */
    fun buzz(player: Int, wire: String) {
        val seat = seats.getOrNull(player) as? Seat.Band ?: return
        BandService.instance?.arcadeBuzz(seat.slot, wire)
    }

    /** The games' buzz vocabulary, `ms:strength(1–255):gap` (see [Buzz.Pattern.wire]). */
    object Buzzes {
        /** The lightest touch: something is near, a beat. */
        const val SOFT = "20:90:0"
        /** A crisp tick: a step on a meter, a bubble under the cursor. */
        const val TICK = "25:170:0"
        /** A solid hit: the ball on your paddle, a pop. */
        const val HIT = "45:255:0"
        /** Two quick: a point, a basket. */
        const val SCORE = "40:230:70,40:230:0"
        /** A long low one: you missed. */
        const val MISS = "260:150:0"
        /** Go! */
        const val GO = "140:255:0"
        /** The countdown's steps. */
        const val COUNT = "60:200:0"
        /** You won the game. */
        const val WIN = "70:255:90,70:255:90,240:255:0"
        /** You lost the game. */
        const val LOSE = "400:120:0"
    }
}
