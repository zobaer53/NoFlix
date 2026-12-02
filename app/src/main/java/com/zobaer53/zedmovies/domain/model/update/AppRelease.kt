package com.zobaer53.zedmovies.domain.model.update

/**
 * A published NoFlix release, with the APK the app can download and hand to Android's installer.
 *
 * [body] is the release notes as Markdown; it's only ever displayed as text, never rendered as
 * HTML. [assetSize] is 0 when GitHub doesn't report the APK's size.
 */
data class AppRelease(
    val version: AppVersion,
    val tagName: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val assetUrl: String,
    val assetSize: Long
)
