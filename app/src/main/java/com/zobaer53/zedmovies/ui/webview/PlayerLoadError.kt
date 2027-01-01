package com.zobaer53.zedmovies.ui.webview

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.webkit.WebViewClient
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.settings.StreamServer

/** Why the player page isn't usable, shown by [PlayerLoadErrorScreen] instead of the site's page. */
enum class PlayerLoadError(@StringRes val title: Int, @StringRes val message: Int? = null) {
    /** The device is offline; the player reloads by itself when the connection returns. */
    NoInternet(R.string.player_error_no_internet_title, R.string.player_error_no_internet_message),

    /** The connection works but the site refused it, timed out or answered with a server error. */
    Unreachable(R.string.player_error_unreachable_title, R.string.player_error_unreachable_message),

    /** The page started loading and hasn't finished; cleared if it does. */
    Slow(R.string.player_error_slow_title, R.string.player_error_slow_message),

    /** The site left the title's player for another of its pages: it can't play this title. */
    Unavailable(R.string.player_page_unavailable)
}

/**
 * The error for a failed main-frame load, or null to leave it to the page. [WebViewClient.ERROR_UNKNOWN]
 * is what a cancelled navigation (a redirect, a blocked page) reports, so it isn't an error.
 */
fun playerLoadError(errorCode: Int, online: Boolean): PlayerLoadError? = when {
    errorCode == WebViewClient.ERROR_UNKNOWN -> null
    !online -> PlayerLoadError.NoInternet
    else -> PlayerLoadError.Unreachable
}

/** The error for a main-frame HTTP [status], or null for a page the site can show itself. */
fun playerHttpError(status: Int, online: Boolean): PlayerLoadError? = when {
    status < HTTP_SERVER_ERROR -> null
    !online -> PlayerLoadError.NoInternet
    else -> PlayerLoadError.Unreachable
}

private const val HTTP_SERVER_ERROR = 500

private fun ConnectivityManager.hasInternet(): Boolean =
    getNetworkCapabilities(activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

/**
 * Whether the device has a network that offers internet. Not "validated": captive portals and
 * networks that block the connectivity check would otherwise lock a working player behind an error.
 */
@Composable
fun rememberIsOnline(): State<Boolean> {
    val context = LocalContext.current.applicationContext
    val manager = remember(context) { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    val online = remember(manager) { mutableStateOf(manager.hasInternet()) }
    DisposableEffect(manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online.value = true
            }

            override fun onLost(network: Network) {
                online.value = false
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                online.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return online
}

@Composable
fun PlayerLoadErrorScreen(
    error: PlayerLoadError,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    server: StreamServer = StreamServer.Primary,
    onSwitchServer: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBackground)
            // Taps never reach the page behind.
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(error.title),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            error.message?.let {
                Text(
                    text = stringResource(it),
                    color = SecondaryText,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
            ) {
                Text(text = stringResource(R.string.player_error_retry))
            }
            if (onSwitchServer != null) {
                OutlinedButton(onClick = onSwitchServer, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(server.switchLabel), color = Color.White)
                }
            }
            TextButton(onClick = onClose) {
                Text(text = stringResource(R.string.player_error_close), color = Color.White)
            }
        }
    }
}

/** The "Try Server …" label offering the server that isn't playing. */
private val StreamServer.switchLabel: Int
    get() = when (other) {
        StreamServer.Primary -> R.string.player_try_server_1
        StreamServer.Alt -> R.string.player_try_server_2
    }

/** A small banner over a player page whose video never started. */
@Composable
fun PlayerStallPrompt(
    server: StreamServer,
    onSwitch: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val message = when (server.other) {
        StreamServer.Primary -> R.string.player_stall_try_server_1
        StreamServer.Alt -> R.string.player_stall_try_server_2
    }
    Row(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(top = 12.dp, start = 72.dp, end = 72.dp)
            .background(ScreenBackground.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(message),
            color = Color.White,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp)
        )
        TextButton(onClick = onSwitch) {
            Text(text = stringResource(server.switchLabel), color = Accent)
        }
        TextButton(onClick = onDismiss) {
            Text(text = stringResource(R.string.player_stall_dismiss), color = SecondaryText)
        }
    }
}

private val ScreenBackground = Color(0xFF0B0B0F)
private val SecondaryText = Color(0xFFB4B4C0)
private val Accent = Color(0xFF12CDD9)
