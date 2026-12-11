package dev.kb896.airgestures

/**
 * BandDroid: how a thumb swipe moves the screen (Setup › Thumb swipe scrolling). The band only
 * says a swipe happened and which way, never how far the thumb went, so each is one drag.
 */
enum class SwipeStyle(val key: String, val label: String, val reach: Float, val ms: Long) {
    /** Air Gestures' swipe: 40% of the screen in 0.22 s, a page or so. */
    PAGE("page", "Page", .4f, 220),
    /** A short slow drag: slow enough that it stops where it ends, a nudge at a time. */
    STEP("step", "Step", .16f, 380),
    /** A quick flick: the content keeps going and slows down by itself. */
    FLICK("flick", "Flick", .28f, 70);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: PAGE
    }
}
