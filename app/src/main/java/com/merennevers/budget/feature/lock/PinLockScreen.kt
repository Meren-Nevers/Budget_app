package com.merennevers.budget.feature.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.merennevers.budget.R
import com.merennevers.budget.data.crypto.CryptoManager
import com.merennevers.budget.data.db.ProfileEntity
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PinLockViewModel @Inject constructor(
    private val repo: BudgetRepository,
    private val crypto: CryptoManager,
    private val prefs: AppPreferences,
) : ViewModel() {

    suspend fun activeProfile(): ProfileEntity? {
        val pid = prefs.activeProfileId.first() ?: return null
        return repo.profileSnapshot(pid)
    }

    fun checkPin(pin: String): Boolean {
        val profile = kotlinx.coroutines.runBlocking { activeProfile() } ?: return false
        val salt = profile.salt ?: return false
        val hash = profile.pinHash ?: return false
        return crypto.verifyPin(pin, salt, hash)
    }

    fun unlock() {
        viewModelScope.launch { prefs.setLocked(false) }
    }

    fun setPin(pin: String) {
        viewModelScope.launch {
            val pid = prefs.activeProfileId.first() ?: return@launch
            val profile = repo.profileSnapshot(pid) ?: return@launch
            val salt = crypto.newSaltHex()
            repo.updateProfile(profile.copy(pinHash = crypto.hashPin(pin, salt), salt = salt))
        }
    }
}

@Composable
fun PinLockScreen(
    onUnlock: () -> Unit,
    viewModel: PinLockViewModel = hiltViewModel(),
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val canBiometric = remember {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun submit() {
        if (viewModel.checkPin(pin)) {
            viewModel.unlock()
            onUnlock()
        } else {
            error = true
            pin = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = stringResource(R.string.lock_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (error) stringResource(R.string.lock_wrong_pin) else stringResource(R.string.lock_enter_pin),
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(6) { index ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(
                            color = if (index < pin.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape,
                        )
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
            digits.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { d ->
                        OutlinedButton(
                            onClick = {
                                if (d == "⌫") {
                                    pin = pin.dropLast(1)
                                } else if (d.isNotEmpty() && pin.length < 6) {
                                    pin += d
                                    if (pin.length >= 4) submit()
                                }
                            },
                            modifier = Modifier.size(72.dp),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text(d, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
        if (canBiometric) {
            Spacer(modifier = Modifier.height(16.dp))
            IconButton(
                onClick = {
                    val activity = context as? FragmentActivity ?: return@IconButton
                    val prompt = BiometricPrompt(
                        activity,
                        ContextCompat.getMainExecutor(context),
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                viewModel.unlock()
                                onUnlock()
                            }
                        },
                    )
                    val info = BiometricPrompt.PromptInfo.Builder()
                        .setTitle(context.getString(R.string.lock_biometric))
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                        .build()
                    prompt.authenticate(info)
                },
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = stringResource(R.string.lock_biometric), modifier = Modifier.size(40.dp))
            }
        }
    }
}
