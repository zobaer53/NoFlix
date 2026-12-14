package com.zobaer53.zedmovies.ui.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FLOAT_DELTA = 1e-4f

class PlayerLevelsTest {
    @Test
    fun stepBrightnessAlwaysChangesTheShownPercentage() {
        // 128/255 reads as 50 %, 127/255 too: a press must move off 50 %.
        assertEquals(0.4f, stepBrightness(128 / 255f, up = false), 1e-4f)
        assertEquals(0.6f, stepBrightness(127 / 255f, up = true), 1e-4f)
    }

    @Test
    fun `stepBrightness moves to the next 10 percent grid point`() {
        assertEquals(0.6f, stepBrightness(0.5f, up = true), FLOAT_DELTA)
        assertEquals(0.4f, stepBrightness(0.5f, up = false), FLOAT_DELTA)
        assertEquals(0.4f, stepBrightness(0.37f, up = true), FLOAT_DELTA)
        assertEquals(0.3f, stepBrightness(0.37f, up = false), FLOAT_DELTA)
    }

    @Test
    fun `stepBrightness absorbs floating point drift on grid points`() {
        assertEquals(0.4f, stepBrightness(0.1f * 3, up = true), FLOAT_DELTA)
        assertEquals(0.2f, stepBrightness(0.1f * 3, up = false), FLOAT_DELTA)
        assertEquals(0.8f, stepBrightness(0.1f * 7, up = true), FLOAT_DELTA)
        assertEquals(0.6f, stepBrightness(0.1f * 7, up = false), FLOAT_DELTA)
        assertEquals(0.4f, stepBrightness(1f - 0.7f, up = true), FLOAT_DELTA)
    }

    @Test
    fun `stepBrightness clamps at bounds without brightening on step down`() {
        assertEquals(1.0f, stepBrightness(1.0f, up = true), FLOAT_DELTA)
        assertEquals(1.0f, stepBrightness(0.95f, up = true), FLOAT_DELTA)
        assertEquals(0.1f, stepBrightness(0.1f, up = false), FLOAT_DELTA)
        assertEquals(0.05f, stepBrightness(0.05f, up = false), FLOAT_DELTA)
        assertEquals(0.01f, stepBrightness(0.0f, up = false), FLOAT_DELTA)
        assertEquals(0.9f, stepBrightness(1.5f, up = false), FLOAT_DELTA)
        assertEquals(0.1f, stepBrightness(-1f, up = true), FLOAT_DELTA)
        assertEquals(0.01f, stepBrightness(-1f, up = false), FLOAT_DELTA)
    }

    @Test
    fun `systemBrightnessLevel normalizes setting and handles invalid max`() {
        assertEquals(1.0f, systemBrightnessLevel(255), FLOAT_DELTA)
        assertEquals(0.0f, systemBrightnessLevel(0), FLOAT_DELTA)
        assertEquals(128f / 255f, systemBrightnessLevel(128), FLOAT_DELTA)
        assertEquals(0.502f, systemBrightnessLevel(128), FLOAT_DELTA)
        assertEquals(1.0f, systemBrightnessLevel(300), FLOAT_DELTA)
        assertEquals(0.0f, systemBrightnessLevel(-10), FLOAT_DELTA)
        assertEquals(0.5f, systemBrightnessLevel(128, max = 0), FLOAT_DELTA)
        assertEquals(0.5f, systemBrightnessLevel(128, max = -5), FLOAT_DELTA)
    }

    @Test
    fun `brightnessPercent rounds and clamps to 0 through 100`() {
        assertEquals(56, brightnessPercent(0.555f))
        assertEquals(0, brightnessPercent(0f))
        assertEquals(100, brightnessPercent(1f))
        assertEquals(0, brightnessPercent(-0.2f))
        assertEquals(100, brightnessPercent(1.4f))
    }

    @Test
    fun `volumePercent maps min through max to 0 through 100`() {
        assertEquals(47, volumePercent(7, 0, 15))
        assertEquals(0, volumePercent(1, 1, 25))
        assertEquals(100, volumePercent(25, 1, 25))
        assertEquals(0, volumePercent(5, 5, 5))
        assertEquals(0, volumePercent(5, 10, 5))
        assertEquals(0, volumePercent(0, 1, 25))
        assertEquals(100, volumePercent(30, 0, 15))
    }

    @Test
    fun `shouldRetryVolumeWithUi detects stalled raise below max`() {
        assertTrue(shouldRetryVolumeWithUi(before = 10, after = 10, max = 15, up = true))
        assertFalse(shouldRetryVolumeWithUi(before = 15, after = 15, max = 15, up = true))
        assertFalse(shouldRetryVolumeWithUi(before = 10, after = 11, max = 15, up = true))
        assertFalse(shouldRetryVolumeWithUi(before = 10, after = 10, max = 15, up = false))
        assertFalse(shouldRetryVolumeWithUi(before = 0, after = 0, max = 15, up = false))
        assertFalse(shouldRetryVolumeWithUi(before = 10, after = 9, max = 15, up = false))
    }

    @Test
    fun `overlayTouchAction covers every state and edge zone boundary`() {
        // Not on a player page: always None
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = false, visible = true, onButton = true,
                alwaysVisible = false, x = 500f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = false, visible = false, onButton = false,
                alwaysVisible = false, x = 500f, width = 1000
            )
        )

        // Button press restarts the auto-hide timer
        assertEquals(
            OverlayTouchAction.RestartTimer,
            overlayTouchAction(
                playerPage = true, visible = true, onButton = true,
                alwaysVisible = false, x = 50f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.RestartTimer,
            overlayTouchAction(
                playerPage = true, visible = true, onButton = true,
                alwaysVisible = true, x = 50f, width = 1000
            )
        )

        // TalkBack (alwaysVisible): non-button touches never hide or toggle
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = true, visible = true, onButton = false,
                alwaysVisible = true, x = 500f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = true, x = 500f, width = 1000
            )
        )

        // Visible: any touch outside the buttons hides the overlay
        assertEquals(
            OverlayTouchAction.Hide,
            overlayTouchAction(
                playerPage = true, visible = true, onButton = false,
                alwaysVisible = false, x = 500f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.Hide,
            overlayTouchAction(
                playerPage = true, visible = true, onButton = false,
                alwaysVisible = false, x = 50f, width = 1000
            )
        )

        // Hidden: middle 60 % shows, outer 20 % edge zones do nothing
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = false, x = 199f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.Show,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = false, x = 200f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.Show,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = false, x = 500f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.Show,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = false, x = 800f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = false, x = 801f, width = 1000
            )
        )
        assertEquals(
            OverlayTouchAction.None,
            overlayTouchAction(
                playerPage = true, visible = false, onButton = false,
                alwaysVisible = false, x = 0f, width = 0
            )
        )
    }

    @Test
    fun `dragLevel moves from the starting level and stops at both ends`() {
        assertEquals(0.5f, dragLevel(0.5f, dragUp = 0f, track = 200), FLOAT_DELTA)
        assertEquals(0.75f, dragLevel(0.5f, dragUp = 50f, track = 200), FLOAT_DELTA)
        assertEquals(0.25f, dragLevel(0.5f, dragUp = -50f, track = 200), FLOAT_DELTA)
        assertEquals(1f, dragLevel(0.5f, dragUp = 500f, track = 200), FLOAT_DELTA)
        assertEquals(0f, dragLevel(0.5f, dragUp = -500f, track = 200), FLOAT_DELTA)
        assertEquals(0.5f, dragLevel(0.5f, dragUp = 50f, track = 0), FLOAT_DELTA)
    }

    @Test
    fun `volumeIndex picks the nearest step`() {
        assertEquals(0, volumeIndex(0f, 0, 15))
        assertEquals(15, volumeIndex(1f, 0, 15))
        assertEquals(8, volumeIndex(0.5f, 0, 15))
        assertEquals(1, volumeIndex(0f, 1, 25))
        assertEquals(25, volumeIndex(2f, 1, 25))
        assertEquals(5, volumeIndex(0.5f, 5, 5))
    }
}
