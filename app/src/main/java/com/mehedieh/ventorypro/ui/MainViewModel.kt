package com.mehedieh.ventorypro.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.core.ImageStore
import com.mehedieh.ventorypro.data.prefs.AppSettings
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.licensing.LicenseManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    settings: SettingsRepository,
    val license: LicenseManager,
    val images: ImageStore,
) : ViewModel() {
    /** null until DataStore has loaded (prevents onboarding flash). */
    val settings: StateFlow<AppSettings?> = settings.settings.map<AppSettings, AppSettings?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val entitlement = license.state

    /** License key received via ventorypro://activate?license=… */
    val pendingLicense = MutableStateFlow<String?>(null)
    val pendingRoute = MutableStateFlow<String?>(null)
}
