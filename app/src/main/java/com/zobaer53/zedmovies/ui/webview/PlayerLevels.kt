package com.zobaer53.zedmovies.ui.webview

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val BRIGHTNESS_STEPS = 10          // 10 % grid
internal const val MIN_BRIGHTNESS = 0.1f
internal const val MAX_BRIGHTNESS = 1f
internal const val LEVEL_OVERLAY_AUTO_HIDE_MS = 3_000L
internal const val MIN_DRAG_BRIGHTNESS = 0.01f    // a drag can go below the buttons' 10 %
internal const val LEVEL_OVERLAY_EDGE_FRACTION = 0.2f  // edge zones: outer 20 % on each side

// Half a percent of a level, in grid steps: a level that reads as 50 % counts as 50 %.
private const val BRIGHTNESS_STEP_EPSILON = 0.05f
private const val MIN_STEP_DOWN_FLOOR = 0.01f
private const val DEFAULT_BRIGHTNESS_LEVEL = 0.5f

/**
 * One step up or down on the 10 % grid from [current] (any value, coerced to 0..1).
 * Up: the next grid point strictly above. Down: the next grid point strictly below.
 * Clamped to MIN_BRIGHTNESS..MAX_BRIGHTNESS, except that a step down never brightens
 * (from current <= MIN_BRIGHTNESS it returns current coerced to 0.01..1).
 * Computed as index / 10f (not index * 0.1f); within half a percent of a grid point counts as on it.
 */
internal fun stepBrightness(current: Float, up: Boolean): Float {
    if (current.isNaN()) return DEFAULT_BRIGHTNESS_LEVEL
    val clamped = current.coerceIn(0f, MAX_BRIGHTNESS)
    if (!up && clamped <= MIN_BRIGHTNESS) {
        return clamped.coerceIn(MIN_STEP_DOWN_FLOOR, MAX_BRIGHTNESS)
    }
    val scaled = clamped * BRIGHTNESS_STEPS
    val index = if (up) {
        floor(scaled + BRIGHTNESS_STEP_EPSILON).toInt() + 1
    } else {
        ceil(scaled - BRIGHTNESS_STEP_EPSILON).toInt() - 1
    }
    return (index / 10f).coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
}

/** The system brightness setting (0..[max]) as a 0..1 level; max <= 0 gives 0.5. */
internal fun systemBrightnessLevel(setting: Int, max: Int = 255): Float {
    if (max <= 0) return DEFAULT_BRIGHTNESS_LEVEL
    return (setting.toFloat() / max).coerceIn(0f, MAX_BRIGHTNESS)
}

/** Rounded percentage 0..100 of a 0..1 brightness level. */
internal fun brightnessPercent(level: Float): Int {
    if (level.isNaN()) return 0
    return (level.coerceIn(0f, MAX_BRIGHTNESS) * 100f).roundToInt().coerceIn(0, 100)
}

/** Rounded percentage 0..100 of [volume] in [min]..[max]; max <= min gives 0. */
internal fun volumePercent(volume: Int, min: Int, max: Int): Int {
    if (max <= min) return 0
    val clamped = volume.coerceIn(min, max)
    return ((clamped - min) * 100.0 / (max - min)).roundToInt()
}

/**
 * The level (0..1) after dragging [dragUp] px up (negative: down) from [start], on a slider
 * [track] px long. The drag is relative, so touching the slider never makes the level jump.
 */
internal fun dragLevel(start: Float, dragUp: Float, track: Int): Float {
    if (track <= 0) return start.coerceIn(0f, 1f)
    return (start + dragUp / track).coerceIn(0f, 1f)
}

/** The volume index in [min]..[max] nearest to [level] (0..1); max <= min gives min. */
internal fun volumeIndex(level: Float, min: Int, max: Int): Int {
    if (max <= min || level.isNaN()) return min
    return min + (level.coerceIn(0f, 1f) * (max - min)).roundToInt()
}

/** Whether a raise that left the volume unchanged below max should be retried with FLAG_SHOW_UI. */
internal fun shouldRetryVolumeWithUi(before: Int, after: Int, max: Int, up: Boolean): Boolean =
    up && after == before && before < max

enum class OverlayTouchAction { None, Show, Hide, RestartTimer }

/**
 * What the overlay does on an ACTION_DOWN at [x] in a view [width] px wide.
 * - !playerPage: None
 * - onButton: RestartTimer
 * - alwaysVisible (TalkBack): None
 * - visible: Hide
 * - hidden and x inside the middle zone (EDGE_FRACTION*width .. (1-EDGE_FRACTION)*width): Show
 * - otherwise: None
 */
internal fun overlayTouchAction(
    playerPage: Boolean,
    visible: Boolean,
    onButton: Boolean,
    alwaysVisible: Boolean,
    x: Float,
    width: Int
): OverlayTouchAction {
    if (!playerPage) return OverlayTouchAction.None
    if (onButton) return OverlayTouchAction.RestartTimer
    if (alwaysVisible) return OverlayTouchAction.None
    if (visible) return OverlayTouchAction.Hide
    if (width <= 0) return OverlayTouchAction.None
    val edge = LEVEL_OVERLAY_EDGE_FRACTION * width
    return if (x in edge..(width - edge)) OverlayTouchAction.Show else OverlayTouchAction.None
}
