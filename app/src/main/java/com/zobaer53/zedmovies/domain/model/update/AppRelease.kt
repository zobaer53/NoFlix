package com.zobaer53.zedmovies.domain.model.update

/**
 * A published NoFlix release, with the APK the app can download and hand to Android's installer.
 *
 * [assetSize] is 0 when the APK's size isn't known before it is downloaded.
 */
data class AppRelease(
    val version: AppVersion,
    val tagName: String,
    val assetUrl: String,
    val assetSize: Long
)
