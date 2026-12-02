package com.zobaer53.zedmovies

import android.app.Application
import android.util.Log
import com.zobaer53.zedmovies.data.backup.BackupAutoExporter
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class zedMoviesApplication : Application() {
    @Inject
    lateinit var backupAutoExporter: Lazy<BackupAutoExporter>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Built and started off the main thread: the first DataStore/Room reads happen there.
        appScope.launch {
            try {
                backupAutoExporter.get().run()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NoFlixBackup", "Auto export stopped", e)
            }
        }
    }
}
