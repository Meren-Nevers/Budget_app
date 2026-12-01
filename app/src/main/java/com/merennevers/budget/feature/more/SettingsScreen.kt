package com.merennevers.budget.feature.more

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.SettingsEntity
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: BudgetRepository,
    private val prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val settings: StateFlow<SettingsEntity?> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(null) else repo.settings(pid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun updateTheme(profileId: Long, theme: String) {
        viewModelScope.launch {
            val current = repo.settingsSnapshot(profileId) ?: SettingsEntity(profileId)
            repo.upsertSettings(current.copy(theme = theme))
        }
    }

    fun updateCurrency(profileId: Long, currency: String) {
        viewModelScope.launch {
            val current = repo.settingsSnapshot(profileId) ?: SettingsEntity(profileId)
            repo.upsertSettings(current.copy())
            prefs.setCurrency(currency)
        }
    }

    fun updateLanguage(profileId: Long, language: String) {
        viewModelScope.launch {
            val current = repo.settingsSnapshot(profileId) ?: SettingsEntity(profileId)
            repo.upsertSettings(current.copy(language = language))
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val profileId by viewModel.profileId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Text(stringResource(R.string.more_settings), style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                listOf(
                    "SYSTEM" to stringResource(R.string.settings_theme_system),
                    "LIGHT" to stringResource(R.string.settings_theme_light),
                    "DARK" to stringResource(R.string.settings_theme_dark),
                ).forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = (settings?.theme ?: "SYSTEM") == value,
                            onClick = { profileId?.let { viewModel.updateTheme(it, value) } },
                        )
                        Text(label)
                    }
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = "EUR",
                    onValueChange = { profileId?.let { pid -> viewModel.updateCurrency(pid, it.uppercase(Locale.ROOT)) } },
                    label = { Text(stringResource(R.string.settings_currency)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                listOf("fr" to "Français", "en" to "English").forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = (settings?.language ?: "fr") == value,
                            onClick = { profileId?.let { viewModel.updateLanguage(it, value) } },
                        )
                        Text(label)
                    }
                }
            }
        }
    }
}
