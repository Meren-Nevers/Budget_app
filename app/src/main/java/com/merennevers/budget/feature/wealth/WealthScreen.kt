package com.merennevers.budget.feature.wealth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.AccountEntity
import com.merennevers.budget.data.db.AccountMonthlyRow
import com.merennevers.budget.data.db.AccountType
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.BudgetMath
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.euros
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EnvelopeIcon
import com.merennevers.budget.ui.components.SectionTitle
import com.merennevers.budget.ui.components.charts.DonutChart
import com.merennevers.budget.ui.components.charts.RingProgress
import com.merennevers.budget.ui.components.charts.TrendLine
import com.merennevers.budget.ui.theme.colorFromHex
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import javax.inject.Inject

data class AccountStats(
    val netContrib: Cents = 0L,
    val monthsSinceFirst: Int = 0,
    val avgMonthly: Cents = 0L,
) {
    fun realizedReturnPct(currentBalance: Cents): Double? {
        if (netContrib <= 0 || monthsSinceFirst <= 0) return null
        val gain = currentBalance - netContrib
        return (gain.toDouble() / netContrib.toDouble()) * 12.0 / monthsSinceFirst.toDouble() * 100.0
    }
}

data class WealthUiState(
    val currency: String = "EUR",
    val total: Cents = 0L,
    val accounts: List<AccountEntity> = emptyList(),
    val stats: Map<Long, AccountStats> = emptyMap(),
    val history: List<Float> = emptyList(),
    val historyLabels: List<String> = emptyList(),
    val avgMonthlySavings: Cents = 0L,
)

@HiltViewModel
class WealthViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val rangeMonths: MutableStateFlow<Int?> = MutableStateFlow(12)

    fun setRange(months: Int?) {
        rangeMonths.value = months
    }

    fun addAccount(
        pid: Long,
        name: String,
        type: AccountType,
        balance: Cents,
        ratePct: Double,
        goalTarget: Long?,
        deadlineEpochDay: Long?,
    ) {
        viewModelScope.launch {
            repo.addAccount(
                AccountEntity(
                    profileId = pid,
                    type = type,
                    name = name,
                    balance = balance,
                    annualRatePct = ratePct,
                    goalTarget = goalTarget,
                    goalDeadlineEpochDay = deadlineEpochDay,
                    icon = iconForType(type),
                    colorHex = colorForType(type),
                )
            )
        }
    }

    fun updateAccount(
        account: AccountEntity,
        name: String,
        type: AccountType,
        balance: Cents,
        ratePct: Double,
        goalTarget: Long?,
        deadlineEpochDay: Long?,
    ) {
        viewModelScope.launch {
            repo.updateAccount(
                account.copy(
                    name = name,
                    type = type,
                    balance = balance,
                    annualRatePct = ratePct,
                    goalTarget = goalTarget,
                    goalDeadlineEpochDay = deadlineEpochDay,
                    icon = iconForType(type),
                    colorHex = colorForType(type),
                )
            )
        }
    }

    fun movement(pid: Long, accountId: Long, amount: Cents, mode: MovementMode, epochDay: Long) {
        viewModelScope.launch {
            when (mode) {
                MovementMode.DEPOSIT -> repo.addMovement(pid, accountId, amount, deposit = true, note = "Versement", epochDay = epochDay)
                MovementMode.WITHDRAW -> repo.addMovement(pid, accountId, amount, deposit = false, note = "Retrait", epochDay = epochDay)
                MovementMode.ADJUST_PLUS -> repo.adjustAccount(accountId, amount)
                MovementMode.ADJUST_MINUS -> repo.adjustAccount(accountId, -amount)
            }
        }
    }

    private fun iconForType(type: AccountType): String = when (type) {
        AccountType.LIVRET_A, AccountType.LDD -> "account_balance"
        AccountType.PEA -> "trending_up"
        AccountType.ASSURANCE_VIE -> "shield"
        AccountType.IMMOBILIER -> "home"
        AccountType.CRYPTO -> "currency_bitcoin"
        AccountType.AUTRE -> "savings"
    }

    private fun colorForType(type: AccountType): String = when (type) {
        AccountType.LIVRET_A, AccountType.LDD -> "#00897B"
        AccountType.PEA -> "#3D5AFE"
        AccountType.ASSURANCE_VIE -> "#6A1B9A"
        AccountType.IMMOBILIER -> "#5D4037"
        AccountType.CRYPTO -> "#F57C00"
        AccountType.AUTRE -> "#607D8B"
    }

    val uiState: StateFlow<WealthUiState> = combine(profileId, rangeMonths) { pid, range -> pid to range }
        .flatMapLatest { (pid, range) ->
        if (pid == null) flowOf(WealthUiState())
        else combine(
            prefs.currency,
            repo.totalWealth(pid),
            repo.accounts(pid),
            repo.accountMonthly(pid),
        ) { values ->
            val currency = values[0] as String
            val total = values[1] as Cents
            @Suppress("UNCHECKED_CAST")
            val accounts = values[2] as List<AccountEntity>
            @Suppress("UNCHECKED_CAST")
            val monthly = values[3] as List<AccountMonthlyRow>

            val contributionsByMonth = monthly.groupBy({ it.year to it.month }, { it.total })
                .mapValues { (_, v) -> v.sum() }
                .toList()
                .sortedWith(compareBy({ it.first.first }, { it.first.second }))

            val now = LocalDate.now()
            val months: List<LocalDate> = if (range != null) {
                (range - 1 downTo 0).map { now.minusMonths(it.toLong()) }
            } else {
                val keys = contributionsByMonth.map { (y, m) -> LocalDate.of(y, m, 1) }
                if (keys.isEmpty()) listOf(now.withDayOfMonth(1)) else keys
            }
            val history = months.map { d ->
                val key = d.year to d.monthValue
                val after = contributionsByMonth.filter { (c, _) -> c.first > key.first || (c.first == key.first && c.second > key.second) }.sumOf { it.second }
                (total - after).toFloat()
            }
            val labels = months.map { d ->
                if (range == null) {
                    d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE) + " " + (d.year % 100).toString().padStart(2, '0')
                } else {
                    d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE)
                }
            }
            val avg = if (contributionsByMonth.isNotEmpty()) {
                contributionsByMonth.map { it.second }.average().toLong()
            } else 0L

            val stats = mutableMapOf<Long, AccountStats>()
            for (account in accounts) {
                val rows = monthly.filter { it.accountId == account.id }
                val netContrib = rows.sumOf { it.total }
                val first = rows.minByOrNull { it.year * 12 + it.month }
                val monthsSince = if (first != null) {
                    ((now.year - first.year) * 12 + (now.monthValue - first.month)).coerceAtLeast(1)
                } else 0
                val avgMonthly = if (monthsSince > 0) netContrib / monthsSince else 0L
                stats[account.id] = AccountStats(netContrib, monthsSince, avgMonthly)
            }

            WealthUiState(currency, total, accounts, stats, history, labels, avg)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WealthUiState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WealthScreen(
    onBack: () -> Unit,
    onOpenAccount: (Long) -> Unit = {},
    viewModel: WealthViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileId by viewModel.profileId.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf<Int?>(12) }
    var rate by remember { mutableStateOf(3f) }
    var years by remember { mutableStateOf(10f) }
    val currency = state.currency
    var showAddAccount by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var movementAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var movementAmount by remember { mutableStateOf("") }
    var movementDate by remember { mutableStateOf(LocalDate.now()) }
    var showMovementDatePicker by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf(AccountType.LIVRET_A) }
    var newBalance by remember { mutableStateOf("") }
    var newRate by remember { mutableStateOf("2,4") }
    var newGoal by remember { mutableStateOf("") }
    var newDeadline by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    Text(text = stringResource(R.string.wealth_title), style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = { editingAccount = null; showAddAccount = true }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.common_add))
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(text = stringResource(R.string.wealth_total), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = state.total.format(currency),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.wealth_evolution), modifier = Modifier.padding(horizontal = 16.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(3, 6, 12).forEach { months ->
                    FilterChip(
                        selected = range == months,
                        onClick = { range = months; viewModel.setRange(months) },
                        label = { Text("$months mois") },
                    )
                }
                FilterChip(
                    selected = range == null,
                    onClick = { range = null; viewModel.setRange(null) },
                    label = { Text(stringResource(R.string.common_all)) },
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    TrendLine(points = state.history, color = MaterialTheme.colorScheme.primary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.historyLabels.firstOrNull() ?: "", style = MaterialTheme.typography.labelSmall)
                        Text(state.historyLabels.lastOrNull() ?: "", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item {
            val withBalance = state.accounts.filter { it.balance > 0 }
            if (withBalance.isNotEmpty()) {
                SectionTitle(stringResource(R.string.wealth_distribution), modifier = Modifier.padding(horizontal = 16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    DonutChart(
                        data = withBalance.map { it.name to it.balance.toFloat() },
                        colors = withBalance.map { colorFromHex(it.colorHex) },
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        item { SectionTitle(stringResource(R.string.wealth_goals), modifier = Modifier.padding(horizontal = 16.dp)) }
        items(state.accounts, key = { it.id }) { account ->
            val stats = state.stats[account.id]
            val realized = stats?.realizedReturnPct(account.balance)
            val rateUsed = realized ?: account.annualRatePct
            val monthly = stats?.avgMonthly ?: 0L
            val projected5 = BudgetMath.project(account.balance, monthly, rateUsed, 5)
            val projected10 = BudgetMath.project(account.balance, monthly, rateUsed, 10)
            Card(
                onClick = { onOpenAccount(account.id) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EnvelopeIcon(account.icon, account.colorHex, 40)
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(account.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = account.balance.format(currency) + if (account.annualRatePct > 0) " · ${account.annualRatePct} %/an" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (stats != null) {
                            val gain = account.balance - stats.netContrib
                            val gainSign = if (gain >= 0) "+" else "−"
                            val realizedText = realized?.let {
                                String.format(Locale.FRANCE, " · rendement constaté ≈ %.1f %%/an", it)
                            } ?: ""
                            val statsText = "Versements nets : ${stats.netContrib.format(currency)} · $gainSign${kotlin.math.abs(gain).format(currency)}$realizedText"
                            val rateText = String.format(Locale.FRANCE, "%.1f", rateUsed)
                            val sourceText = if (realized != null) " = rendement constaté" else " = taux du compte"
                            val projText = "Projection : 5 ans ≈ ${projected5.format(currency)} · 10 ans ≈ ${projected10.format(currency)} (${monthly.format(currency)}/mois, taux retenu $rateText %/an$sourceText)"
                            Text(
                                text = statsText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (gain >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = projText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = {
                            movementAccount = account
                            movementAmount = ""
                            movementDate = LocalDate.now()
                        }) {
                            Text("Verser / Reprendre / Ajuster")
                        }
                        if (account.goalTarget != null && account.goalTarget!! > 0) {
                            val progress = (account.balance.toFloat() / account.goalTarget!!.toFloat()).coerceIn(0f, 1f)
                            val deadline = account.goalDeadlineEpochDay?.let { LocalDate.ofEpochDay(it) }
                            val monthsLeft = deadline?.let {
                                ((it.year - LocalDate.now().year) * 12 + (it.monthValue - LocalDate.now().monthValue)).coerceAtLeast(1)
                            } ?: 12
                            val effort = BudgetMath.monthlyEffortForGoal(account.goalTarget!!, account.balance, monthsLeft)
                            Text(
                                text = stringResource(R.string.wealth_monthly_effort, effort.format(currency)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = colorFromHex(account.colorHex),
                            )
                        }
                    }
                    if (account.goalTarget != null && account.goalTarget!! > 0) {
                        RingProgress(
                            progress = (account.balance.toFloat() / account.goalTarget!!.toFloat()).coerceIn(0f, 1f),
                            color = colorFromHex(account.colorHex),
                            modifier = Modifier.size(56.dp),
                            label = "${(account.balance * 100 / account.goalTarget!!).toInt()}%",
                        )
                    }
                    IconButton(onClick = {
                        editingAccount = account
                        newName = account.name
                        newType = account.type
                        newBalance = String.format(Locale.FRANCE, "%.2f", account.balance / 100.0).replace('.', ',')
                        newRate = account.annualRatePct.toString().replace('.', ',')
                        newGoal = account.goalTarget?.let { String.format(Locale.FRANCE, "%.2f", it / 100.0).replace('.', ',') } ?: ""
                        newDeadline = account.goalDeadlineEpochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: ""
                        showAddAccount = true
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_edit))
                    }
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.wealth_projection), modifier = Modifier.padding(horizontal = 16.dp))
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.wealth_projection),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("${stringResource(R.string.wealth_annual_rate)} : ${rate.toInt()} %", style = MaterialTheme.typography.bodyMedium)
                    Slider(value = rate, onValueChange = { rate = it }, valueRange = 0f..12f, steps = 11)
                    Text("${stringResource(R.string.wealth_years)} : ${years.toInt()}", style = MaterialTheme.typography.bodyMedium)
                    Slider(value = years, onValueChange = { years = it }, valueRange = 5f..20f, steps = 14)
                    Spacer(modifier = Modifier.height(8.dp))
                    val projected = BudgetMath.project(state.total, state.avgMonthlySavings, rate.toDouble(), years.toInt())
                    Text(
                        text = "≈ ${projected.format(currency)}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        listOf(5, 10, 20).forEach { y ->
                            val p = BudgetMath.project(state.total, state.avgMonthlySavings, rate.toDouble(), y)
                            Text(
                                text = "$y ans : ${p.format(currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddAccount) {
        AlertDialog(
            onDismissRequest = { showAddAccount = false },
            title = { Text(stringResource(R.string.common_add)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.common_name)) },
                        singleLine = true,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountType.entries.forEach { t ->
                            FilterChip(
                                selected = newType == t,
                                onClick = { newType = t },
                                label = { Text(accountTypeLabel(t)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newBalance,
                        onValueChange = { newBalance = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text("${stringResource(R.string.common_amount)} (${currency})") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newRate,
                        onValueChange = { newRate = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.wealth_annual_rate) + " (%)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newGoal,
                        onValueChange = { newGoal = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.wealth_goals) + " — ${stringResource(R.string.common_amount)} (${currency})") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newDeadline,
                        onValueChange = { newDeadline = it.take(10) },
                        label = { Text("Date cible (AAAA-MM-JJ, optionnel)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pid = profileId ?: return@TextButton
                    val balance = newBalance.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                    val ratePct = newRate.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val goal = newGoal.replace(',', '.').toDoubleOrNull()?.let { euros(it) }
                    val deadline = newDeadline.takeIf { it.isNotBlank() }?.let {
                        runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull()
                    }
                    val name = newName.ifBlank { accountTypeLabel(newType) }
                    val editing = editingAccount
                    if (editing != null) {
                        viewModel.updateAccount(editing, name, newType, balance, ratePct, goal, deadline)
                    } else {
                        viewModel.addAccount(pid, name, newType, balance, ratePct, goal, deadline)
                    }
                    showAddAccount = false
                    editingAccount = null
                    newName = ""
                    newBalance = ""
                    newGoal = ""
                    newDeadline = ""
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddAccount = false; editingAccount = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    if (showMovementDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = movementDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showMovementDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        movementDate = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                    showMovementDatePicker = false
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showMovementDatePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (movementAccount != null) {
        val account = movementAccount!!
        AlertDialog(
            onDismissRequest = { movementAccount = null },
            title = { Text(account.name) },
            text = {
                Column {
                    OutlinedTextField(
                        value = movementAmount,
                        onValueChange = { movementAmount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text("${stringResource(R.string.common_amount)} ($currency)") },
                        singleLine = true,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null)
                        TextButton(onClick = { showMovementDatePicker = true }) {
                            Text(if (movementDate == LocalDate.now()) stringResource(R.string.add_today) else movementDate.toString())
                        }
                    }
                    TextButton(onClick = {
                        val pid = profileId ?: return@TextButton
                        val amount = movementAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                        if (amount > 0) viewModel.movement(pid, account.id, amount, MovementMode.DEPOSIT, movementDate.toEpochDay())
                        movementAccount = null
                    }) { Text("+ Verser sur ce compte") }
                    TextButton(onClick = {
                        val pid = profileId ?: return@TextButton
                        val amount = movementAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                        if (amount > 0) viewModel.movement(pid, account.id, amount, MovementMode.WITHDRAW, movementDate.toEpochDay())
                        movementAccount = null
                    }) { Text("− Reprendre de ce compte") }
                    TextButton(onClick = {
                        val amount = movementAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                        if (amount > 0) viewModel.movement(profileId ?: return@TextButton, account.id, amount, MovementMode.ADJUST_PLUS, movementDate.toEpochDay())
                        movementAccount = null
                    }) { Text("Ajuster + (plus-value, ex. marchés)") }
                    TextButton(onClick = {
                        val amount = movementAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                        if (amount > 0) viewModel.movement(profileId ?: return@TextButton, account.id, amount, MovementMode.ADJUST_MINUS, movementDate.toEpochDay())
                        movementAccount = null
                    }) { Text("Ajuster − (moins-value)") }
                }
            },
            confirmButton = {
                TextButton(onClick = { movementAccount = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

enum class MovementMode { DEPOSIT, WITHDRAW, ADJUST_PLUS, ADJUST_MINUS }

private fun accountTypeLabel(type: AccountType): String = when (type) {
    AccountType.LIVRET_A -> "Livret A"
    AccountType.LDD -> "LDD"
    AccountType.PEA -> "PEA"
    AccountType.ASSURANCE_VIE -> "Assurance-vie"
    AccountType.IMMOBILIER -> "Immobilier"
    AccountType.CRYPTO -> "Crypto"
    AccountType.AUTRE -> "Autre"
}
