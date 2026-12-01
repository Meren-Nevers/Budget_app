package com.merennevers.budget.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppPreferences @Inject constructor(@ApplicationContext context: Context) {

    private val dataStore: DataStore<Preferences> = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("app_prefs.preferences_pb") }
    )

    companion object {
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val ONBOARDING_DONE = longPreferencesKey("onboarding_done")
        val LOCKED = longPreferencesKey("locked")
        val CURRENCY = stringPreferencesKey("currency")
    }

    val activeProfileId: Flow<Long?> = dataStore.data.map { it[ACTIVE_PROFILE_ID] }
    val onboardingDone: Flow<Boolean> = dataStore.data.map { (it[ONBOARDING_DONE] ?: 0L) == 1L }
    val locked: Flow<Boolean> = dataStore.data.map { (it[LOCKED] ?: 1L) == 1L }
    val currency: Flow<String> = dataStore.data.map { it[CURRENCY] ?: "EUR" }

    suspend fun setActiveProfileId(id: Long) {
        dataStore.edit { it[ACTIVE_PROFILE_ID] = id }
    }

    suspend fun setOnboardingDone() {
        dataStore.edit { it[ONBOARDING_DONE] = 1L }
    }

    suspend fun setLocked(locked: Boolean) {
        dataStore.edit { it[LOCKED] = if (locked) 1L else 0L }
    }

    suspend fun setCurrency(code: String) {
        dataStore.edit { it[CURRENCY] = code }
    }

    suspend fun clearActiveProfile() {
        dataStore.edit { it.remove(ACTIVE_PROFILE_ID) }
    }

    suspend fun resetOnboarding() {
        dataStore.edit { it[ONBOARDING_DONE] = 0L }
    }
}
