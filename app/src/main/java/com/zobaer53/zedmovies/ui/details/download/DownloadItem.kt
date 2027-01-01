package com.zobaer53.zedmovies.ui.details.download

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesIcon
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme

/** Downloads are hidden unless Server 2's download API is configured. */
internal val isDownloadConfigured = BuildConfig.ALT_DOWNLOAD_API_URL.isNotEmpty()

/** The "Download" chip and the sheet it opens; styled like the Trailer chip. */
@Composable
internal fun DownloadItem(
    title: DownloadTitle,
    initialSeason: Int?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isSheetOpen by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            isSheetOpen = true
        } else {
            Toast.makeText(context, R.string.download_permission_needed, Toast.LENGTH_LONG).show()
        }
    }

    Card(
        modifier = modifier
            .clip(zedMoviesTheme.shapes.small)
            .clickable(role = Role.Button) {
                // Below Android 10, saving into the shared Downloads folder needs a permission.
                val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) {
                    permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    isSheetOpen = true
                }
            },
        shape = zedMoviesTheme.shapes.small,
        colors = CardDefaults.cardColors(
            containerColor = zedMoviesTheme.colors.mediaScrim,
            contentColor = zedMoviesTheme.colors.textOnMedia
        )
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = zedMoviesTheme.spacing.small,
                vertical = zedMoviesTheme.spacing.extraSmall
            )
        ) {
            zedMoviesIcon(
                modifier = Modifier.size(DownloadIconSize),
                iconResourceId = R.drawable.ic_download,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.extraSmall))
            Text(
                text = stringResource(id = R.string.download),
                style = zedMoviesTheme.typography.semiBold.h6
            )
        }
    }

    if (isSheetOpen) {
        DownloadSheet(
            title = title,
            initialSeason = initialSeason,
            onDismiss = { isSheetOpen = false }
        )
    }
}

private val DownloadIconSize = 16.dp
