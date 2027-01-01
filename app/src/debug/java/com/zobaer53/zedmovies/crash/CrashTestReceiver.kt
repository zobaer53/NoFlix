package com.zobaer53.zedmovies.crash

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process

/**
 * Debug builds only: breaks the app on purpose to test crash reports. Only adb may send it.
 *
 * adb shell am broadcast -n com.zobaer53.zedmovies/.crash.CrashTestReceiver [--es type native|anr]
 */
class CrashTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getStringExtra("type")) {
            "native" -> Process.sendSignal(Process.myPid(), SigSegv)
            // Blocks the main thread: tap the app, then choose "Close app".
            "anr" -> Handler(Looper.getMainLooper()).post { Thread.sleep(60_000) }
            else -> throw IllegalStateException(
                "Test crash from https://example.invalid/path",
                RuntimeException("Test cause")
            )
        }
    }

    private companion object {
        const val SigSegv = 11
    }
}
