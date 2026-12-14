package com.zobaer53.zedmovies.ui.webview

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.accessibility.AccessibilityManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.zobaer53.zedmovies.R
import kotlin.math.roundToInt

/**
 * Brightness (start edge) and volume (end edge) sliders over the player, added to the window's
 * decorView so they also sit above HTML5 full-screen video. Touches that miss them pass through
 * to the views below.
 */
@SuppressLint("ViewConstructor")
class PlayerLevelOverlay(
    context: Context,
    private val controller: PlayerLevelController
) : FrameLayout(context) {
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)

    private val brightnessSlider = PlayerLevelSlider(
        context,
        SliderLevel(
            level = controller::brightnessLevel,
            percent = controller::brightnessPercent,
            setLevel = controller::setBrightnessLevel,
            up = { controller.brightnessUp() },
            down = { controller.brightnessDown() },
            canGoUp = { controller.brightnessLevel() < MAX_BRIGHTNESS },
            canGoDown = { controller.brightnessLevel() > MIN_BRIGHTNESS },
            icon = { R.drawable.ic_player_brightness },
            upDescription = R.string.player_brightness_up,
            downDescription = R.string.player_brightness_down,
            levelDescription = R.string.player_brightness_level
        ),
        ::onSliderInteraction
    )
    private val volumeSlider = PlayerLevelSlider(
        context,
        SliderLevel(
            level = controller::volumeLevel,
            percent = controller::volumePercent,
            setLevel = controller::setVolumeLevel,
            up = { controller.volumeUp() },
            down = { controller.volumeDown() },
            canGoUp = { controller.volumeLevel() < 1f },
            canGoDown = { controller.volumeLevel() > 0f },
            icon = { percent ->
                when {
                    percent == 0 -> R.drawable.ic_player_volume_off
                    percent < 50 -> R.drawable.ic_player_volume_low
                    else -> R.drawable.ic_player_volume
                }
            },
            upDescription = R.string.player_volume_up,
            downDescription = R.string.player_volume_down,
            levelDescription = R.string.player_volume_level
        ),
        ::onSliderInteraction
    )

    // A device with a fixed volume has nothing for the volume slider to do.
    private val sliders =
        listOfNotNull(brightnessSlider, volumeSlider.takeIf { controller.volumeAdjustable })

    private var shown = false
    private val autoHide = Runnable {
        if (!accessibility.isTouchExplorationEnabled) hide(animate = true)
    }

    // A screen reader can be turned on while the player is open: show the sliders then.
    private val touchExplorationListener =
        AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            if (enabled && playerPage) show() else if (shown) restartTimer()
        }

    // The phone's volume keys change the level too: keep the slider showing the truth.
    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (shown) volumeSlider.refresh()
        }
    }

    /**
     * Whether a player page or full-screen video is shown. true: apply brightness and show the
     * sliders for a while; false: hide at once and give brightness back to the system.
     */
    var playerPage: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            controller.setBrightnessActive(value)
            if (value) show() else hide(animate = false)
        }

    init {
        addSlider(brightnessSlider, Gravity.START)
        addSlider(volumeSlider, Gravity.END)
        val margin = dp(MARGIN_DP)
        setPadding(margin, margin, margin, margin)
        ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(
                left = bars.left + margin,
                top = bars.top + margin,
                right = bars.right + margin,
                bottom = bars.bottom + margin
            )
            insets
        }
    }

    /** Removes pending callbacks and gives brightness back to the system. */
    fun release() {
        removeCallbacks(autoHide)
        sliders.forEach { it.animate().cancel() }
        controller.setBrightnessActive(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // A shorter track on short screens, so the player's title and seek bar stay clear.
        val space = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom -
            dp(PLAYER_CHROME_DP + PlayerLevelSlider.FIXED_HEIGHT_DP)
        val track = space.coerceIn(
            dp(PlayerLevelSlider.MIN_TRACK_DP),
            dp(PlayerLevelSlider.MAX_TRACK_DP)
        )
        sliders.forEach { it.track.layoutParams.height = track }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
        accessibility.addTouchExplorationStateChangeListener(touchExplorationListener)
        ContextCompat.registerReceiver(
            context,
            volumeReceiver,
            IntentFilter(VOLUME_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onDetachedFromWindow() {
        context.unregisterReceiver(volumeReceiver)
        accessibility.removeTouchExplorationStateChangeListener(touchExplorationListener)
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // The views are offered the touch first, so a slider shown by this touch can't take it.
        // Sliders that are still fading out no longer take new touches.
        val fadingOut = event.actionMasked == MotionEvent.ACTION_DOWN && !shown
        val handled = !fadingOut && super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val action = overlayTouchAction(
                playerPage = playerPage,
                visible = shown,
                onButton = handled,
                alwaysVisible = accessibility.isTouchExplorationEnabled,
                x = event.x,
                width = width
            )
            when (action) {
                OverlayTouchAction.Show -> show()
                OverlayTouchAction.Hide -> hide(animate = true)
                OverlayTouchAction.RestartTimer -> restartTimer()
                OverlayTouchAction.None -> Unit
            }
        }
        return handled
    }

    private fun onSliderInteraction(dragging: Boolean) {
        if (dragging) removeCallbacks(autoHide) else if (shown) restartTimer()
    }

    // Fades in while sliding from its own edge.
    private fun show() {
        shown = true
        sliders.forEach { slider ->
            slider.refresh()
            slider.animate().cancel()
            if (!slider.isVisible) {
                slider.alpha = 0f
                slider.translationX = edgeOffset(slider)
                slider.isVisible = true
            }
            slider.animate().alpha(1f).translationX(0f)
                .setInterpolator(DecelerateInterpolator())
                .setDuration(FADE_IN_MS)
        }
        restartTimer()
    }

    private fun hide(animate: Boolean) {
        shown = false
        removeCallbacks(autoHide)
        sliders.forEach { slider ->
            slider.animate().cancel()
            // Gone rather than transparent, so hidden sliders can't take taps.
            if (animate) {
                // Checked again at the end: the sliders may have been shown in the meantime.
                slider.animate().alpha(0f).translationX(edgeOffset(slider))
                    .setDuration(FADE_OUT_MS)
                    .withEndAction { if (!shown) slider.isVisible = false }
            } else {
                slider.isVisible = false
            }
        }
    }

    // Toward the screen edge the slider sits at, which swaps in right-to-left layouts.
    private fun edgeOffset(slider: PlayerLevelSlider): Float {
        val atStart = slider === brightnessSlider
        val atLeft = atStart == (layoutDirection == LAYOUT_DIRECTION_LTR)
        return dp(if (atLeft) -SLIDE_DP else SLIDE_DP).toFloat()
    }

    // With a screen reader's touch exploration on, the sliders stay until the page changes.
    private fun restartTimer() {
        removeCallbacks(autoHide)
        if (accessibility.isTouchExplorationEnabled || sliders.any { it.dragging }) return
        postDelayed(autoHide, LEVEL_OVERLAY_AUTO_HIDE_MS)
    }

    private fun addSlider(slider: PlayerLevelSlider, horizontalGravity: Int) {
        slider.isVisible = false
        val gravity = horizontalGravity or Gravity.CENTER_VERTICAL
        val params = LayoutParams(WRAP_CONTENT, WRAP_CONTENT, gravity)
        // Slightly above the middle: the seek bar takes more room than the title.
        params.bottomMargin = dp(LIFT_DP)
        addView(slider, params)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        // Sent by the system on every volume change; it has no public constant.
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        const val MARGIN_DP = 16
        const val LIFT_DP = 32
        // Height left to the player's own title and controls, beyond the margins.
        const val PLAYER_CHROME_DP = 132
        const val SLIDE_DP = 16
        const val FADE_IN_MS = 200L
        const val FADE_OUT_MS = 160L
    }
}
