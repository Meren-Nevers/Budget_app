package com.merennevers.budget.feature.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.db.ProfileEntity
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.TransactionEntity
import com.merennevers.budget.data.db.TransferEntity
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.euros
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EmptyState
import com.merennevers.budget.ui.components.EnvelopeIcon
import com.merennevers.budget.ui.components.SectionTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@Composable
fun MoreScreen(
    profileName: String,
    onOpenWealth: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenExpensePosts: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLock: () -> Unit,
    onDeleteProfile: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            Text(
                text = "${stringResource(R.string.more_profile)} : $profileName",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(16.dp),
            )
        }
        item { ProfilesSection() }
        item {
            val entries = listOf(
                Triple(stringResource(R.string.more_wealth), Icons.Default.AccountBalanceWallet, onOpenWealth),
                Triple(stringResource(R.string.more_budgets), Icons.Default.Wallet, onOpenBudgets),
                Triple(stringResource(R.string.more_transactions), Icons.AutoMirrored.Filled.List, onOpenTransactions),
                Triple(stringResource(R.string.more_expense_posts), Icons.Default.ShoppingCart, onOpenExpensePosts),
                Triple(stringResource(R.string.more_import_export), Icons.Default.IosShare, onOpenImportExport),
                Triple(stringResource(R.string.more_settings), Icons.Default.Settings, onOpenSettings),
                Triple(stringResource(R.string.more_lock), Icons.Default.Lock, onOpenLock),
            )
            entries.forEach { (label, icon, action) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = action)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDeleteProfile)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(
                    text = stringResource(R.string.more_delete_profile),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.more_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val repo: BudgetRepository,
    private val prefs: AppPreferences,
) : ViewModel() {

    val profiles: StateFlow<List<ProfileEntity>> = repo.profiles
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun switchTo(id: Long) {
        viewModelScope.launch {
            prefs.setActiveProfileId(id)
            val target = repo.profileSnapshot(id)
            if (target?.pinHash != null) prefs.setLocked(true)
        }
    }

    fun create(name: String) {
        viewModelScope.launch {
            val id = repo.createProfile(
                ProfileEntity(
                    name = name.trim().ifBlank { "Profil ${profiles.value.size + 1}" },
                    colorSeed = System.currentTimeMillis(),
                    currency = "EUR",
                    createdAt = System.currentTimeMillis(),
                )
            )
            prefs.setActiveProfileId(id)
        }
    }
}

@Composable
fun ProfilesSection(viewModel: ProfilesViewModel = hiltViewModel()) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeId by viewModel.activeId.collectAsStateWithLifecycle()
    var showNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.more_profiles),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        profiles.forEach { p ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (p.id != activeId) viewModel.switchTo(p.id) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (p.id == activeId) "●" else "○", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = p.name + if (p.pinHash != null) " 🔒" else "",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { newName = ""; showNew = true }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("+ " + stringResource(R.string.profiles_new), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
        }
    }

    if (showNew) {
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text(stringResource(R.string.profiles_new)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.common_name)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.create(newName)
                    showNew = false
                }) { Text(stringResource(R.string.common_add)) }
            },
            dismissButton = {
                TextButton(onClick = { showNew = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

data class BudgetsUiState(
    val currency: String = "EUR",
    val envelopes: List<EnvelopeEntity> = emptyList(),
)

@HiltViewModel
class BudgetsViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<BudgetsUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(BudgetsUiState())
        else combine(prefs.currency, repo.allEnvelopes(pid)) { c, env ->
            BudgetsUiState(currency = c, envelopes = env)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BudgetsUiState())

    fun save(pid: Long, envelope: EnvelopeEntity?, name: String, amount: Cents, archived: Boolean, category: String) {
        viewModelScope.launch {
            val cat = category.trim().ifBlank { "divers" }
            if (envelope == null) {
                repo.addEnvelope(
                    EnvelopeEntity(
                        profileId = pid,
                        name = name,
                        defaultAmount = amount,
                        archived = archived,
                        category = cat,
                    )
                )
            } else {
                repo.updateEnvelope(envelope.copy(name = name, defaultAmount = amount, archived = archived, category = cat))
            }
        }
    }

    fun transfer(pid: Long, fromId: Long, toId: Long, amount: Cents, note: String) {
        viewModelScope.launch {
            repo.addTransfer(
                TransferEntity(
                    profileId = pid,
                    epochDay = LocalDate.now().toEpochDay(),
                    fromEnvelopeId = fromId,
                    toEnvelopeId = toId,
                    amount = amount,
                    note = note,
                )
            )
        }
    }
}

@Composable
fun BudgetsScreen(
    onBack: () -> Unit,
    viewModel: BudgetsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileId by viewModel.profileId.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var categoryText by remember { mutableStateOf("") }
    var archived by remember { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var transferFrom by remember { mutableStateOf<Long?>(null) }
    var transferTo by remember { mutableStateOf<Long?>(null) }
    var transferAmount by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    Text(
                        stringResource(R.string.more_budgets),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showTransfer = true }) { Text(stringResource(R.string.common_transfer), maxLines = 1) }
                    TextButton(onClick = {
                        editing = null
                        name = ""
                        amountText = ""
                        categoryText = ""
                        archived = false
                        showDialog = true
                    }) { Text(stringResource(R.string.common_add), maxLines = 1) }
                }
            }
        }
        items(state.envelopes, key = { it.id }) { env ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                onClick = {
                    editing = env
                    name = env.name
                    amountText = (env.defaultAmount / 100.0).toString().replace('.', ',')
                    categoryText = env.category
                    archived = env.archived
                    showDialog = true
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EnvelopeIcon(env.icon, env.colorHex, 36)
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(env.name + if (env.archived) " (${stringResource(R.string.common_archived)})" else "", style = MaterialTheme.typography.bodyLarge)
                        Text("${env.category} · ${stringResource(R.string.common_default_amount)} : ${env.defaultAmount.format(state.currency)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (state.envelopes.isEmpty()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                ) {
                    EmptyState(stringResource(R.string.common_empty_budgets))
                    Button(onClick = {
                        editing = null
                        name = ""
                        amountText = ""
                        categoryText = ""
                        archived = false
                        showDialog = true
                    }) {
                        Text("+ ${stringResource(R.string.alloc_new_budget)}")
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing == null) stringResource(R.string.common_add) else stringResource(R.string.common_edit)) },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.common_name)) })
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.common_default_amount)) },
                    )
                    OutlinedTextField(
                        value = categoryText,
                        onValueChange = { categoryText = it },
                        label = { Text(stringResource(R.string.common_category)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pid = profileId ?: return@TextButton
                    val amount = amountText.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                    viewModel.save(pid, editing, name, amount, archived, categoryText)
                    showDialog = false
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (showTransfer) {
        AlertDialog(
            onDismissRequest = { showTransfer = false },
            title = { Text(stringResource(R.string.common_transfer)) },
            text = {
                Column {
                    Text(stringResource(R.string.common_from))
                    state.envelopes.forEach { env ->
                        TextButton(onClick = { transferFrom = env.id }) {
                            Text((if (transferFrom == env.id) "● " else "○ ") + env.name)
                        }
                    }
                    Text(stringResource(R.string.common_to))
                    state.envelopes.forEach { env ->
                        TextButton(onClick = { transferTo = env.id }) {
                            Text((if (transferTo == env.id) "● " else "○ ") + env.name)
                        }
                    }
                    OutlinedTextField(
                        value = transferAmount,
                        onValueChange = { transferAmount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.common_amount)) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pid = profileId ?: return@TextButton
                    val from = transferFrom
                    val to = transferTo
                    val amount = transferAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                    if (from != null && to != null && from != to && amount > 0) {
                        viewModel.transfer(pid, from, to, amount, "")
                        showTransfer = false
                    }
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton(onClick = { showTransfer = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

data class TransactionsUiState(
    val currency: String = "EUR",
    val monthLabel: String = "",
    val year: Int = 0,
    val month: Int = 0,
    val transactions: List<TransactionEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val posts: List<ExpensePostEntity> = emptyList(),
)

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val selected = kotlinx.coroutines.flow.MutableStateFlow(LocalDate.now().let { it.year to it.monthValue })

    val uiState: StateFlow<TransactionsUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(TransactionsUiState())
        else kotlinx.coroutines.flow.combine(
            prefs.currency,
            selected,
            repo.activeEnvelopes(pid),
        ) { c, ym, env -> Triple(c, ym, env) }
            .flatMapLatest { (c, ym, env) ->
                kotlinx.coroutines.flow.combine(
                    repo.transactionsOfMonth(pid!!, ym.first, ym.second),
                    repo.expensePosts(pid),
                ) { values -> TransactionsUiState(currency = c as String, year = ym.first, month = ym.second, transactions = values[0] as List<TransactionEntity>, envelopes = env as List<EnvelopeEntity>, posts = values[1] as List<ExpensePostEntity>) }
                    .map { state ->
                        val d = LocalDate.of(state.year, state.month, 1)
                        state.copy(monthLabel = d.month.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercaseChar() } + " " + d.year)
                    }
            }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TransactionsUiState())

    private val searchQuery = kotlinx.coroutines.flow.MutableStateFlow("")

    val searchResults: StateFlow<List<TransactionEntity>> = kotlinx.coroutines.flow.combine(profileId, searchQuery) { pid, q ->
        pid to q
    }.flatMapLatest { (pid, q) ->
        if (pid == null || q.isBlank()) flowOf(emptyList())
        else repo.searchTransactions(pid, q)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setSearch(q: String) {
        searchQuery.value = q
    }

    fun previousMonth() {
        val (y, m) = selected.value
        val d = LocalDate.of(y, m, 1).minusMonths(1)
        selected.value = d.year to d.monthValue
    }

    fun nextMonth() {
        val (y, m) = selected.value
        val d = LocalDate.of(y, m, 1).plusMonths(1)
        val now = LocalDate.now()
        if (d.year < now.year || (d.year == now.year && d.monthValue <= now.monthValue)) {
            selected.value = d.year to d.monthValue
        }
    }

    fun delete(transaction: TransactionEntity) {
        viewModelScope.launch { repo.deleteTransaction(transaction) }
    }
}

@Composable
fun TransactionsScreen(
    onBack: () -> Unit,
    viewModel: TransactionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val envelopeName = remember(state.envelopes) { state.envelopes.associate { it.id to it.name } }
    val postName = remember(state.posts) { state.posts.associate { it.id to it.label } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    Text(stringResource(R.string.more_transactions), style = MaterialTheme.typography.titleLarge)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.previousMonth() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    Text(state.monthLabel, style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { viewModel.nextMonth() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    viewModel.setSearch(it)
                },
                label = { Text(stringResource(R.string.common_search)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = true,
            )
        }
        val list = if (query.isBlank()) state.transactions else searchResults
        items(list, key = { it.id }) { tx ->
            val label = tx.envelopeId?.let { envelopeName[it] } ?: tx.note.ifBlank { "—" }
            val postLabel = tx.expensePostId?.let { postName[it] }
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = LocalDate.ofEpochDay(tx.epochDay).toString() +
                                (if (tx.note.isNotBlank() && tx.envelopeId != null) " · ${tx.note}" else "") +
                                (if (postLabel != null) " · " + stringResource(R.string.tx_post_label, postLabel) else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = (if (tx.type == com.merennevers.budget.data.db.TxType.INCOME) "+" else "−") + tx.amount.format(state.currency),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (tx.type == com.merennevers.budget.data.db.TxType.INCOME) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(onClick = { viewModel.delete(tx) }) { Text(stringResource(R.string.common_delete)) }
                    }
                }
            }
        }
        if (list.isEmpty()) {
            item { EmptyState(stringResource(R.string.common_empty_transactions)) }
        }
    }
}
