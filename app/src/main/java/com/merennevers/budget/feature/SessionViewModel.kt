package com.merennevers.budget.feature

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.merennevers.budget.data.prefs.AppPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(prefs: AppPreferences) : ViewModel() {
    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val currency: StateFlow<String> = prefs.currency
        .stateIn(viewModelScope, SharingStarted.Eagerly, "EUR")

    val onboardingDone: StateFlow<Boolean> = prefs.onboardingDone
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val locked: StateFlow<Boolean> = prefs.locked
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
}
