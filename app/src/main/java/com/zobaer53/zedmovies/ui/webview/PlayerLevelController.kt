package com.zobaer53.zedmovies.ui.webview

import android.annotation.SuppressLint
import android.app.Activity
import android.content.res.Resources
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.WindowManager

/** Applies brightness (this window only) and media volume. Main thread only. */
class PlayerLevelController(private val activity: Activity) {
    private val audioManager = activity.getSystemService(AudioManager::class.java)

    // The level picked with the buttons; null until then, so the screen follows the system.
    private var chosenBrightness: Float? = null
    private var brightnessActive = false

    val volumeAdjustable: Boolean get() = !audioManager.isVolumeFixed

    /** 0..1, for the slider. */
    fun brightnessLevel(): Float = currentBrightness().coerceIn(0f, MAX_BRIGHTNESS)

    /** 0..1, for the slider. */
    fun volumeLevel(): Float {
        val min = minVolume()
        val range = maxVolume() - min
        return if (range <= 0) 0f else ((currentVolume() - min).toFloat() / range).coerceIn(0f, 1f)
    }

    fun setBrightnessLevel(level: Float) {
        chosenBrightness = level.coerceIn(MIN_DRAG_BRIGHTNESS, MAX_BRIGHTNESS)
        applyBrightness()
    }

    /** Sets the volume step nearest to [level] (0..1). */
    fun setVolumeLevel(level: Float) {
        val before = currentVolume()
        val target = volumeIndex(level, minVolume(), maxVolume())
        if (target == before) return
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            // Ignored above the hearing-safety limit: ask with the system UI, for its warning.
            if (shouldRetryVolumeWithUi(before, currentVolume(), maxVolume(), target > before)) {
                audioManager.setStreamVolume(
                    AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI
                )
            }
        } catch (e: SecurityException) {
            Log.w("NoFlixWebView", "could not change the media volume", e)
        }
    }

    fun brightnessPercent(): Int = brightnessPercent(currentBrightness())

    fun volumePercent(): Int = volumePercent(currentVolume(), minVolume(), maxVolume())

    fun brightnessUp(): Int = stepBrightnessBy(up = true)

    fun brightnessDown(): Int = stepBrightnessBy(up = false)

    fun volumeUp(): Int = stepVolume(up = true)

    fun volumeDown(): Int = stepVolume(up = false)

    /**
     * true: apply the chosen level (if any) to the window; false: give brightness back to the
     * system. The chosen level is kept.
     */
    fun setBrightnessActive(active: Boolean) {
        brightnessActive = active
        applyBrightness()
    }

    private fun stepBrightnessBy(up: Boolean): Int {
        chosenBrightness = stepBrightness(currentBrightness(), up)
        applyBrightness()
        return brightnessPercent()
    }

    private fun currentBrightness(): Float = chosenBrightness ?: systemBrightnessLevel(
        Settings.System.getInt(
            activity.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            maxSystemBrightness / 2
        ),
        maxSystemBrightness
    )

    // The setting's scale is 0..255 on most devices, but up to 0..4095 on some.
    @SuppressLint("DiscouragedApi")
    private val maxSystemBrightness: Int = Resources.getSystem().let { system ->
        val id = system.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
        (if (id != 0) system.getInteger(id) else 0).takeIf { it > 0 } ?: DEFAULT_MAX_BRIGHTNESS
    }

    private fun applyBrightness() {
        val level = chosenBrightness.takeIf { brightnessActive }
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        val window = activity.window
        if (window.attributes.screenBrightness != level) {
            window.attributes = window.attributes.also { it.screenBrightness = level }
        }
    }

    private fun stepVolume(up: Boolean): Int {
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        try {
            val before = currentVolume()
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            // A raise that does nothing below the maximum is the hearing-safety limit: ask
            // again with the system UI, so it can show its warning.
            if (shouldRetryVolumeWithUi(before, currentVolume(), maxVolume(), up)) {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI
                )
            }
        } catch (e: SecurityException) {
            Log.w("NoFlixWebView", "could not change the media volume", e)
        }
        return volumePercent()
    }

    private fun currentVolume(): Int = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

    private fun maxVolume(): Int = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    private fun minVolume(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
    } else {
        0
    }
}

private const val DEFAULT_MAX_BRIGHTNESS = 255
