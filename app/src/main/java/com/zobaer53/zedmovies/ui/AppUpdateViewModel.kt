package com.zobaer53.zedmovies.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.domain.repository.AppUpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The app shell's view of the update checker: it feeds the Settings tab's badge and starts the
 * one automatic check, quietly, when the app starts.
 */
@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    repository: AppUpdateRepository
) : ViewModel() {
    val state: StateFlow<AppUpdateState> = repository.state

    init {
        // Once per process: the ViewModel survives rotation and the activity's recreations, and
        // the repository ignores a second check while one is running. A failure here stays
        // silent; only a check the user asked for shows an error.
        viewModelScope.launch { repository.checkForUpdate(quiet = true) }
    }
}
