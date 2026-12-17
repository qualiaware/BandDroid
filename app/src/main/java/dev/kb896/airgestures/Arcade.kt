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
        /** Nobody: player 2's seat empty, for one player alone (in the games that allow it). */
        data object Nobody : Seat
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
            stored == "none" && player == 1 -> return Seat.Nobody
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
            Seat.Nobody -> "none"
        }
        val edit = prefs(context).edit().putString("$SEAT$player", value)
        // One band can't be both players: the other player takes this one's old seat.
        val other = 1 - player
        if (seat is Seat.Band && seat(context, other) == seat) {
            val mine = seat(context, player)
            edit.putString("$SEAT$other", when (mine) {
                is Seat.Band -> if (mine == seat) "computer" else "band${mine.slot}"
                Seat.Touch -> "touch"
                Seat.Computer, Seat.Nobody -> "computer"
            })
        }
        edit.apply()
    }

    // How well the computer plays: 0 Easy, 1 Normal, 2 Hard.
    private const val LEVEL = "banddroid.arcade.level"

    fun level(context: Context) = prefs(context).getInt(LEVEL, 1).coerceIn(0, 2)

    fun setLevel(context: Context, level: Int) = prefs(context).edit().putInt(LEVEL, level.coerceIn(0, 2)).apply()

    // How a game is played, picked when it's opened: alone, against the computer, or two players.
    const val MODE_SOLO = "solo"
    const val MODE_COMPUTER = "computer"
    const val MODE_TWO = "two"
    private const val MODE = "banddroid.arcade.mode."

    /** The mode last picked for [game], to offer first next time. */
    fun mode(context: Context, game: String) = prefs(context).getString(MODE + game, null)

    fun setMode(context: Context, game: String, mode: String) = prefs(context).edit().putString(MODE + game, mode).apply()

    /**
     * Player 2 in a two-player game: as chosen (a band or the touch screen), else another band
     * than player 1's, else the touch screen.
     */
    fun partner(context: Context): Seat {
        val chosen = seat(context, 1)
        if (chosen is Seat.Band || chosen == Seat.Touch) return chosen
        val mine = seat(context, 0)
        return Bands.inOrder(context).firstOrNull { mine != Seat.Band(it) }?.let { Seat.Band(it) } ?: Seat.Touch
    }

    /**
     * The Arcade's own settings (Arcade › Settings): how players move (the forearm, or thumb
     * swipes that step), how far each moves, which way is up, how strong the buzzes are, sound.
     */
    class Settings(context: Context) {
        private val prefs = prefs(context)
        /** "arm" (the forearm aims) or "swipes" (each thumb swipe steps). */
        var move: String
            get() = prefs.getString("banddroid.arcade.move", "arm") ?: "arm"
            set(value) = prefs.edit().putString("banddroid.arcade.move", value).apply()
        /** The forearm's gain: 0.5 (slow) … 2 (fast). */
        var armSpeed: Float
            get() = prefs.getFloat("banddroid.arcade.arm_speed", 1f)
            set(value) = prefs.edit().putFloat("banddroid.arcade.arm_speed", value).apply()
        /** A swipe's step: 0.5 (short) … 2 (long). */
        var swipeStep: Float
            get() = prefs.getFloat("banddroid.arcade.swipe_step", 1f)
            set(value) = prefs.edit().putFloat("banddroid.arcade.swipe_step", value).apply()
        /** Up on the screen: "raise" (raise the forearm) or "forward" (tip it forward, like pushing a stick away). */
        var up: String
            get() = prefs.getString("banddroid.arcade.up", "raise") ?: "raise"
            set(value) = prefs.edit().putString("banddroid.arcade.up", value).apply()
        /** Buzz strength: 0.4 (light) … 1.6 (strong). */
        var buzz: Float
            get() = prefs.getFloat("banddroid.arcade.buzz", 1f)
            set(value) = prefs.edit().putFloat("banddroid.arcade.buzz", value).apply()
        /** Sound effects and music: 0 (off) … 1 (full). Earlier versions kept only on/off. */
        var volume: Float
            get() = prefs.getFloat("banddroid.arcade.volume", if (prefs.getBoolean("banddroid.arcade.sound", true)) .3f else 0f)
            set(value) = prefs.edit().putFloat("banddroid.arcade.volume", value.coerceIn(0f, 1f)).apply()
    }

    /** The buzz strength while a game is open (from [Settings.buzz]). */
    @Volatile
    var buzzScale = 1f

    /** A buzz pattern made stronger or lighter: each pulse's strength, and a little of its length. */
    fun scaled(wire: String, scale: Float): String {
        if (scale == 1f) return wire
        return wire.split(',').joinToString(",") { pulse ->
            val parts = pulse.split(':')
            if (parts.size != 3) return@joinToString pulse
            val ms = parts[0].toIntOrNull() ?: return@joinToString pulse
            val strength = parts[1].toIntOrNull() ?: return@joinToString pulse
            val length = (ms * (1 + (scale - 1) * .6f)).toInt().coerceIn(20, 2000)
            "$length:${(strength * scale).toInt().coerceIn(1, 255)}:${parts[2]}"
        }
    }

    /** A seat's name for the lobby: the band's (Left band, Band 4F2A), Touch or Computer. */
    fun seatName(context: Context, seat: Seat) = when (seat) {
        is Seat.Band -> Bands.name(context, seat.slot)
        Seat.Touch -> "Touch screen"
        Seat.Computer -> "Computer"
        Seat.Nobody -> "Nobody"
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
        BandService.instance?.arcadeBuzz(seat.slot, scaled(wire, buzzScale))
    }

    /** The games' buzz vocabulary, `ms:strength(1–255):gap` (see [Buzz.Pattern.wire]). */
    object Buzzes {
        /** The lightest touch: something is near, a beat. */
        const val SOFT = "30:140:0"
        /** A crisp tick: a step on a meter, a bubble under the cursor. */
        const val TICK = "35:200:0"
        /** A solid hit: the ball on your paddle, a pop. */
        const val HIT = "60:255:0"
        /** The sweet spot: long and full. */
        const val STRONG = "140:255:0"
        /** Two quick: a point, a basket. */
        const val SCORE = "50:255:70,50:255:0"
        /** A long low one: you missed. */
        const val MISS = "280:170:0"
        /** Go! */
        const val GO = "160:255:0"
        /** The countdown's steps. */
        const val COUNT = "60:210:0"
        /** You won the game. */
        const val WIN = "70:255:90,70:255:90,260:255:0"
        /** You lost the game. */
        const val LOSE = "420:140:0"
        /** A ticking clock (a fuse, a lock's pin): strength 1–255 by how close. */
        fun pulse(strength: Int, ms: Int = 30) = "$ms:${strength.coerceIn(1, 255)}:0"
    }
}
