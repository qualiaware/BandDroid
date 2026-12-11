package dev.kb896.airgestures

/**
 * BandDroid: the Mouse mode layer's defaults: what each gesture does while the mouse is on,
 * until you change it (Gestures › Mouse mode). Clicks and scrolls on the gestures a mouse needs,
 * Back and Home on the middle finger; the rest As usual, so the gesture that turns the mouse
 * off (and Controls on/off) keeps working.
 */
object MouseLayer {
    fun default(gesture: Gesture): String = when (gesture) {
        Gesture.INDEX_TAP -> Action.MOUSE_CLICK.id
        Gesture.INDEX_DOUBLE -> Action.MOUSE_DOUBLE.id
        Gesture.INDEX_HOLD -> Action.MOUSE_PRESS.id
        Gesture.MIDDLE_TAP -> Action.BACK.id
        Gesture.MIDDLE_DOUBLE -> Action.HOME.id
        // Content follows the thumb, as on a touchpad: swiping up scrolls down.
        Gesture.SWIPE_UP -> Action.MOUSE_SCROLL_DOWN.id
        Gesture.SWIPE_DOWN -> Action.MOUSE_SCROLL_UP.id
        Gesture.SWIPE_LEFT -> Action.MOUSE_SCROLL_RIGHT.id
        Gesture.SWIPE_RIGHT -> Action.MOUSE_SCROLL_LEFT.id
        else -> Mappings.AS_USUAL
    }
}
