package com.zobaer53.zedmovies.ui.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.widget.TextViewCompat
import com.zobaer53.zedmovies.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a [PlayerLevelSlider] shows and changes. Levels are 0..1. */
internal class SliderLevel(
    val level: () -> Float,
    val percent: () -> Int,
    val setLevel: (Float) -> Unit,
    val up: () -> Unit,
    val down: () -> Unit,
    /** Whether the buttons still have somewhere to go. */
    val canGoUp: () -> Boolean,
    val canGoDown: () -> Boolean,
    /** The drawable resource for a level (lint can't check @DrawableRes on a function type). */
    val icon: (percent: Int) -> Int,
    @StringRes val upDescription: Int,
    @StringRes val downDescription: Int,
    @StringRes val levelDescription: Int
)

/**
 * A vertical capsule with the percentage, a plus button, a track, a minus button and the icon.
 * Tapping a button steps the level; dragging anywhere on the capsule slides it.
 */
@SuppressLint("ViewConstructor")
internal class PlayerLevelSlider(
    context: Context,
    private val source: SliderLevel,
    /** Called when the user starts (true) and stops (false) touching the level. */
    private val onInteraction: (dragging: Boolean) -> Unit
) : LinearLayout(context) {
    var dragging = false
        private set

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downY = 0f
    private var dragStartY = 0f
    private var dragStartLevel = 0f

    private val percentText = TextView(context).apply {
        setTextColor(Color.WHITE)
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        // Digits of one width, so the number doesn't shift while it changes.
        fontFeatureSettings = "tnum"
        gravity = Gravity.CENTER
        maxLines = 1
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        // Large font settings must not push "100%" out of the capsule.
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            this, MIN_TEXT_SP, MAX_TEXT_SP, 1, TypedValue.COMPLEX_UNIT_SP
        )
    }
    private val upButton = button(R.drawable.ic_player_plus, source.upDescription, source.up)
    val track = LevelTrack(context)
    private val downButton = button(R.drawable.ic_player_minus, source.downDescription, source.down)
    private val icon = ImageView(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = ICON_ALPHA
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(PADDING_TOP_DP), 0, dp(PADDING_BOTTOM_DP))
        background = GradientDrawable().apply {
            setColor(SURFACE_COLOR)
            cornerRadius = dp(WIDTH_DP / 2).toFloat()
            setStroke(dp(1), OUTLINE_COLOR)
        }
        addView(percentText, LayoutParams(dp(WIDTH_DP - 8), dp(TEXT_HEIGHT_DP)))
        addView(upButton, LayoutParams(MATCH_PARENT, dp(BUTTON_HEIGHT_DP)))
        addView(track, LayoutParams(dp(WIDTH_DP), dp(MAX_TRACK_DP)))
        addView(downButton, LayoutParams(MATCH_PARENT, dp(BUTTON_HEIGHT_DP)))
        addView(icon, LayoutParams(dp(ICON_DP), dp(ICON_DP)))
        minimumWidth = dp(WIDTH_DP)
    }

    fun refresh() {
        val percent = source.percent()
        track.level = source.level()
        icon.setImageResource(source.icon(percent))
        setEnabledLook(upButton, source.canGoUp())
        setEnabledLook(downButton, source.canGoDown())
        val text = context.getString(R.string.player_level_percent, percent)
        // Set only on a change: the live region announces every write.
        if (percentText.text.toString() == text) return
        percentText.contentDescription = context.getString(source.levelDescription, percent)
        percentText.text = text
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> downY = event.y
            // A finger that started on a button and then slides is dragging, not tapping.
            MotionEvent.ACTION_MOVE -> if (abs(event.y - downY) > touchSlop) {
                startDrag(event.y)
                return true
            }
        }
        return false
    }

    // Every touch on the capsule stays here instead of reaching the video.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> downY = event.y
            MotionEvent.ACTION_MOVE -> when {
                dragging -> drag(event.y)
                abs(event.y - downY) > touchSlop -> startDrag(event.y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endDrag()
        }
        return true
    }

    override fun onDetachedFromWindow() {
        endDrag()
        super.onDetachedFromWindow()
    }

    private fun startDrag(y: Float) {
        dragging = true
        dragStartY = y
        dragStartLevel = source.level()
        parent?.requestDisallowInterceptTouchEvent(true)
        track.pressedLook = true
        animate().scaleX(DRAG_SCALE).scaleY(DRAG_SCALE).setDuration(PRESS_MS)
        onInteraction(true)
    }

    private fun drag(y: Float) {
        val before = source.percent()
        source.setLevel(dragLevel(dragStartLevel, dragStartY - y, track.travel))
        refresh()
        // The fill follows the level actually set, which for volume moves in steps.
        val after = source.percent()
        if (after != before && (after == 0 || after == 100 || after / 10 != before / 10)) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun endDrag() {
        if (!dragging) return
        dragging = false
        track.pressedLook = false
        scaleX = 1f
        scaleY = 1f
        onInteraction(false)
    }

    private fun button(
        @DrawableRes image: Int,
        @StringRes description: Int,
        step: () -> Unit
    ) = ImageButton(context).apply {
        setImageResource(image)
        contentDescription = context.getString(description)
        // A light ripple: the theme's own is dark, and invisible on the capsule.
        background = RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), null, null)
        scaleType = ImageView.ScaleType.CENTER
        setPadding(0, 0, 0, 0)
        // Also reached by keyboard or switch access, without a touch.
        setOnClickListener {
            step()
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            refresh()
            onInteraction(false)
        }
    }

    private fun setEnabledLook(button: ImageButton, enabled: Boolean) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else DISABLED_ALPHA
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    /** The slider itself: a thin rounded track, filled from the bottom, with a round thumb. */
    class LevelTrack(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TRACK_COLOR
            strokeCap = Paint.Cap.ROUND
            strokeWidth = TRACK_WIDTH_DP * density
        }
        private val fillPaint = Paint(trackPaint).apply { color = ACCENT_COLOR }
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val inset = PRESSED_THUMB_RADIUS_DP * density

        /** How far the thumb moves from empty to full, in px. */
        val travel: Int get() = (height - 2 * inset).roundToInt()

        var level = 0f
            set(value) {
                if (field == value) return
                field = value
                invalidate()
            }

        var pressedLook = false
            set(value) {
                field = value
                invalidate()
            }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            val x = width / 2f
            val bottom = height - inset
            val thumbY = bottom - (bottom - inset) * level.coerceIn(0f, 1f)
            canvas.drawLine(x, inset, x, bottom, trackPaint)
            if (level > 0f) canvas.drawLine(x, thumbY, x, bottom, fillPaint)
            val radius = if (pressedLook) PRESSED_THUMB_RADIUS_DP else THUMB_RADIUS_DP
            canvas.drawCircle(x, thumbY, radius * density, thumbPaint)
        }
    }

    companion object {
        const val WIDTH_DP = 48
        const val MIN_TRACK_DP = 56
        const val MAX_TRACK_DP = 120

        /** The capsule's height without its track. */
        const val FIXED_HEIGHT_DP = 142

        private const val PADDING_TOP_DP = 10
        private const val TEXT_HEIGHT_DP = 20
        private const val BUTTON_HEIGHT_DP = 40
        private const val ICON_DP = 20
        private const val PADDING_BOTTOM_DP = 12

        private const val MIN_TEXT_SP = 8
        private const val MAX_TEXT_SP = 13
        private const val TRACK_WIDTH_DP = 6
        private const val THUMB_RADIUS_DP = 7f
        private const val PRESSED_THUMB_RADIUS_DP = 9f

        private const val SURFACE_COLOR = 0xB8101016.toInt()
        private const val OUTLINE_COLOR = 0x29FFFFFF
        private const val TRACK_COLOR = 0x3DFFFFFF
        // The app's accent (zedMoviesTheme's dark scheme).
        private const val ACCENT_COLOR = 0xFF12CDD9.toInt()
        private const val RIPPLE_COLOR = 0x40FFFFFF

        private const val ICON_ALPHA = 0.75f
        private const val DISABLED_ALPHA = 0.3f
        private const val DRAG_SCALE = 1.06f
        private const val PRESS_MS = 100L
    }
}
