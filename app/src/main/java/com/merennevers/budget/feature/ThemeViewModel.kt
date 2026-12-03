package com.merennevers.budget.feature

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(
    prefs: AppPreferences,
    repo: BudgetRepository,
) : ViewModel() {

    val theme: StateFlow<String> = prefs.activeProfileId
        .flatMapLatest { pid ->
            if (pid == null) flowOf("SYSTEM")
            else repo.settings(pid).map { it?.theme ?: "SYSTEM" }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "SYSTEM")
}
