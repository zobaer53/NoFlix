package com.zobaer53.zedmovies.ui.crash

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.crash.CrashRecorder
import com.zobaer53.zedmovies.crash.StoredCrash
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.ui.settings.BUG_REPORT_EMAIL
import com.zobaer53.zedmovies.ui.settings.sendBugReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Offers to e-mail the log when the app closed unexpectedly last time. */
@Composable
internal fun CrashPrompt() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var crash by remember { mutableStateOf<StoredCrash?>(null) }
    LaunchedEffect(Unit) {
        crash = withContext(Dispatchers.IO) { CrashRecorder.pending(context) }
    }
    val pending = crash ?: return
    val noEmailAppMessage = stringResource(id = R.string.settings_no_email_app, BUG_REPORT_EMAIL)

    fun answer(send: Boolean) {
        crash = null
        if (send && !context.sendBugReport(pending)) {
            Toast.makeText(context, noEmailAppMessage, Toast.LENGTH_LONG).show()
        }
        scope.launch(Dispatchers.IO) { CrashRecorder.markSeen(context, pending) }
    }

    AlertDialog(
        onDismissRequest = { answer(send = false) },
        // A stray tap shouldn't throw the report away.
        properties = DialogProperties(dismissOnClickOutside = false),
        confirmButton = {
            TextButton(onClick = { answer(send = true) }) {
                Text(text = stringResource(id = R.string.crash_prompt_send), color = zedMoviesTheme.colors.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = { answer(send = false) }) {
                Text(text = stringResource(id = R.string.crash_prompt_dismiss), color = zedMoviesTheme.colors.accent)
            }
        },
        text = { Text(text = stringResource(id = R.string.crash_prompt_message)) },
        containerColor = zedMoviesTheme.colors.primary,
        textContentColor = zedMoviesTheme.colors.textPrimary
    )
}
