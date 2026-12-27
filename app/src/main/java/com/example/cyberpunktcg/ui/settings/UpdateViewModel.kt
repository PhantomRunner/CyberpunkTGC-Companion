package com.example.cyberpunktcg.ui.settings

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cyberpunktcg.update.AppUpdater
import com.example.cyberpunktcg.update.UpdateJobService
import com.example.cyberpunktcg.update.UpdatePreferences
import com.example.cyberpunktcg.update.UpdateRequest
import com.example.cyberpunktcg.update.UpdateStep
import kotlinx.coroutines.launch

// A download continues while the player visits other screens.
internal class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updater = AppUpdater.get(application)
    private val preferences = UpdatePreferences(application)
    val state = updater.state
    var automatic by mutableStateOf(preferences.automatic)
        private set

    init {
        viewModelScope.launch {
            updater.restore()
            UpdateJobService.sync(application)
        }
    }

    fun changeAutomatic(enabled: Boolean) {
        automatic = enabled
        preferences.automatic = enabled
        UpdateJobService.sync(getApplication())
    }

    fun checkOrInstall() {
        val request = if (state.value.step == UpdateStep.READY) UpdateRequest.INSTALL else UpdateRequest.CHECK
        viewModelScope.launch { updater.update(request) }
    }
}
