// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.ui.settings

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.kakao.taxi.data.repository.DataStoreRepository
import android.os.PowerManager as AndroidPowerManager

class SettingsViewModel(
    private val application: Application,
) : AndroidViewModel(application), KoinComponent {
    private val dataStoreRepo: DataStoreRepository by inject()
    private val powerManager: AndroidPowerManager by inject()

    val healthSourceMode = dataStoreRepo.healthSourceMode

    fun setHealthSourceMode(mode: String) {
        viewModelScope.launch { dataStoreRepo.setHealthSourceMode(mode) }
    }

    val isStealthModeEnabled = dataStoreRepo.isStealthModeEnabled

    fun setStealthModeEnabled(enabled: Boolean) {
        viewModelScope.launch { dataStoreRepo.setStealthModeEnabled(enabled) }
    }

    val canOverlay = MutableStateFlow(true)
    val hasNotificationPermission = MutableStateFlow(true)
    val isIgnoringBatteryOptimizations = MutableStateFlow(true)
    val isHideFromRecents = dataStoreRepo.isHideFromRecents
    val darkOverride = dataStoreRepo.darkOverride

    fun setDarkOverride(dark: Boolean?) {
        viewModelScope.launch { dataStoreRepo.setDarkOverride(dark) }
    }

    val isOledThemeEnabled = dataStoreRepo.isOledThemeEnabled

    init {
        refreshOverlaySettings()
    }

    fun refreshOverlaySettings() {
        viewModelScope.launch {
            canOverlay.value = Settings.canDrawOverlays(application)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasNotificationPermission.value = ContextCompat.checkSelfPermission(
                    application,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                hasNotificationPermission.value = true
            }
            isIgnoringBatteryOptimizations.value =
                powerManager.isIgnoringBatteryOptimizations(application.packageName)
        }
    }

    fun setHideFromRecents(hide: Boolean) {
        viewModelScope.launch { dataStoreRepo.setHideFromRecents(hide) }
    }

    fun setOledThemeEnabled(enabled: Boolean) {
        viewModelScope.launch { dataStoreRepo.setOledThemeEnabled(enabled) }
    }
}
