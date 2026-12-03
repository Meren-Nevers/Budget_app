package com.merennevers.budget.feature.quickadd

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.merennevers.budget.R
import com.merennevers.budget.data.db.AccountEntity
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.PaymentMethod
import com.merennevers.budget.data.db.TransactionEntity
import com.merennevers.budget.data.db.TxType
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.SpokenAmountParser
import com.merennevers.budget.domain.euros
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EnvelopeIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

enum class AddMode { EXPENSE, INCOME, SAVINGS }

data class QuickAddUiState(
    val currency: String = "EUR",
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val posts: List<ExpensePostEntity> = emptyList(),
)

@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    private val profileId = prefs.activeProfileId

    val uiState: StateFlow<QuickAddUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(QuickAddUiState())
        else combine(prefs.currency, repo.activeEnvelopes(pid), repo.accounts(pid), repo.expensePosts(pid)) { c, env, acc, posts ->
            QuickAddUiState(currency = c, envelopes = env, accounts = acc, posts = posts)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, QuickAddUiState())

    fun save(
        amountCents: Cents,
        mode: AddMode,
        envelopeId: Long?,
        accountId: Long?,
        epochDay: Long,
        note: String,
        paymentMethod: PaymentMethod,
        recurring: Boolean,
        attachmentPath: String?,
        expensePostId: Long?,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            val pid = profileId.first() ?: return@launch
            val type = if (mode == AddMode.INCOME) TxType.INCOME else TxType.EXPENSE
            val targetAccount = if (mode == AddMode.SAVINGS) accountId else null
            val targetEnvelope = if (mode == AddMode.SAVINGS) null else envelopeId
            repo.addTransaction(
                TransactionEntity(
                    profileId = pid,
                    epochDay = epochDay,
                    amount = amountCents,
                    type = type,
                    envelopeId = targetEnvelope,
                    accountId = targetAccount,
                    note = note,
                    paymentMethod = paymentMethod,
                    recurring = recurring,
                    attachmentUri = attachmentPath,
                    expensePostId = if (mode == AddMode.EXPENSE) expensePostId else null,
                )
            )
            if (targetAccount != null && type == TxType.EXPENSE) {
                repo.account(targetAccount)?.let { repo.updateAccount(it.copy(balance = it.balance + amountCents)) }
            }
            onSaved()
        }
    }

    fun addExpensePost(label: String, category: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val pid = profileId.first() ?: return@launch
            val id = repo.addExpensePost(
                ExpensePostEntity(
                    profileId = pid,
                    epochDay = LocalDate.now().toEpochDay(),
                    label = label,
                    amount = 0L,
                    category = category.ifBlank { "divers" },
                )
            )
            onCreated(id)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddScreen(
    onClose: () -> Unit,
    viewModel: QuickAddViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var amountText by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(AddMode.EXPENSE) }
    var selectedEnvelope by remember { mutableStateOf<Long?>(null) }
    var selectedAccount by remember { mutableStateOf<Long?>(null) }
    var selectedPostId by remember { mutableStateOf<Long?>(null) }
    var showNewPost by remember { mutableStateOf(false) }
    var newPostLabel by remember { mutableStateOf("") }
    var newPostCategory by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf(PaymentMethod.CARD) }
    var recurring by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var voiceError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val listenPrompt = stringResource(R.string.add_listen)

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()
            if (spoken != null) {
                val cents = SpokenAmountParser.parseCents(spoken)
                if (cents != null) {
                    amountText = String.format(Locale.FRANCE, "%.2f", cents / 100.0)
                    voiceError = null
                } else {
                    voiceError = spoken
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val dest = File(context.filesDir, "attachments/${UUID.randomUUID()}.jpg")
            dest.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            attachmentUri = dest.absolutePath
        }
    }

    LaunchedEffect(state.envelopes, state.accounts) {
        if (selectedEnvelope == null) selectedEnvelope = state.envelopes.firstOrNull()?.id
        if (selectedAccount == null) selectedAccount = state.accounts.firstOrNull()?.id
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        selectedDate = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(R.string.quick_add), style = MaterialTheme.typography.headlineMedium)
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = null) }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
            label = { Text(stringResource(R.string.add_amount)) },
            suffix = { Text(state.currency) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            textStyle = MaterialTheme.typography.displayLarge,
            shape = RoundedCornerShape(16.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                voiceLauncher.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, listenPrompt)
                    }
                )
            }) {
                Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.add_voice))
            }
            if (voiceError != null) {
                Text(
                    text = "« $voiceError » ?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AddMode.entries.forEachIndexed { index, entry ->
                SegmentedButton(
                    selected = mode == entry,
                    onClick = { mode = entry },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        when (entry) {
                            AddMode.EXPENSE -> stringResource(R.string.add_expense)
                            AddMode.INCOME -> stringResource(R.string.add_income)
                            AddMode.SAVINGS -> stringResource(R.string.add_savings_account)
                        }
                    )
                }
            }
        }

        if (mode == AddMode.EXPENSE) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = stringResource(R.string.add_expense_post), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedPostId == null,
                    onClick = { selectedPostId = null },
                    label = { Text(stringResource(R.string.common_none)) },
                )
                state.posts.forEach { post ->
                    FilterChip(
                        selected = selectedPostId == post.id,
                        onClick = { selectedPostId = post.id },
                        label = { Text(post.label) },
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { newPostLabel = ""; newPostCategory = ""; showNewPost = true },
                    label = { Text("+ ${stringResource(R.string.posts_add)}") },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = when (mode) {
                AddMode.SAVINGS -> stringResource(R.string.add_savings_account)
                AddMode.INCOME -> stringResource(R.string.add_budget_refund)
                else -> stringResource(R.string.add_budget)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mode == AddMode.SAVINGS) {
                state.accounts.forEach { account ->
                    FilterChip(
                        selected = selectedAccount == account.id,
                        onClick = { selectedAccount = account.id },
                        label = { Text(account.name) },
                    )
                }
            } else {
                state.envelopes.forEach { env ->
                    FilterChip(
                        selected = selectedEnvelope == env.id,
                        onClick = { selectedEnvelope = env.id },
                        label = { Text(env.name) },
                        leadingIcon = {
                            EnvelopeIcon(env.icon, env.colorHex, 24)
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.add_note)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarToday, contentDescription = null)
                TextButton(onClick = { showDatePicker = true }) {
                    Text(
                        if (selectedDate == LocalDate.now()) stringResource(R.string.add_today)
                        else selectedDate.toString()
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.add_recurring), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = recurring, onCheckedChange = { recurring = it })
            }
        }
        Text(stringResource(R.string.add_payment_method), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMethod.entries.forEach { pm ->
                FilterChip(
                    selected = payment == pm,
                    onClick = { payment = pm },
                    label = { Text(pm.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }) },
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Icons.Default.PhotoCamera, contentDescription = stringResource(R.string.add_photo))
            }
            Text(stringResource(R.string.add_photo), style = MaterialTheme.typography.bodyMedium)
            if (attachmentUri != null) {
                AsyncImage(
                    model = attachmentUri,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(48.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        val amountCents = amountText.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
        Button(
            onClick = {
                viewModel.save(
                    amountCents = amountCents,
                    mode = mode,
                    envelopeId = selectedEnvelope,
                    accountId = selectedAccount,
                    epochDay = selectedDate.toEpochDay(),
                    note = note,
                    paymentMethod = payment,
                    recurring = recurring,
                    attachmentPath = attachmentUri,
                    expensePostId = selectedPostId,
                    onSaved = onClose,
                )
            },
            enabled = amountCents > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("${stringResource(R.string.add_save)} · ${amountCents.format(state.currency)}")
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showNewPost) {
        AlertDialog(
            onDismissRequest = { showNewPost = false },
            title = { Text(stringResource(R.string.posts_add)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPostLabel,
                        onValueChange = { newPostLabel = it },
                        label = { Text(stringResource(R.string.posts_label_hint)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newPostCategory,
                        onValueChange = { newPostCategory = it },
                        label = { Text(stringResource(R.string.posts_category_hint)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPostLabel.isNotBlank()) {
                        viewModel.addExpensePost(newPostLabel.trim(), newPostCategory.trim()) { id -> selectedPostId = id }
                        showNewPost = false
                    }
                }) { Text(stringResource(R.string.common_add)) }
            },
            dismissButton = {
                TextButton(onClick = { showNewPost = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}
