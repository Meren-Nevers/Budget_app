package com.merennevers.budget.feature.allocation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.merennevers.budget.data.db.AllocationEntity
import com.merennevers.budget.data.db.ChargeEntity
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.db.IncomeEntity
import com.merennevers.budget.data.db.MonthEntity
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.BudgetMath
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.euros
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EnvelopeIcon
import com.merennevers.budget.ui.components.SectionTitle
import com.merennevers.budget.ui.components.charts.Waterfall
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
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class AllocationUiState(
    val currency: String = "EUR",
    val monthLabel: String = "",
    val year: Int = 0,
    val month: Int = 0,
    val incomes: List<IncomeEntity> = emptyList(),
    val charges: List<ChargeEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val plannedSavings: Cents = 0L,
    val existingAllocations: Map<Long, Cents> = emptyMap(),
    val lastMonthAllocations: Map<Long, Cents> = emptyMap(),
    val existingMonth: MonthEntity? = null,
)

@HiltViewModel
class AllocationViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<AllocationUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(AllocationUiState())
        else {
            val now = LocalDate.now()
            val prev = now.minusMonths(1)
            combine(
                prefs.currency,
                repo.incomes(pid, now.year, now.monthValue),
                repo.charges(pid),
                repo.activeEnvelopes(pid),
                repo.allocations(pid, now.year, now.monthValue),
                repo.allocations(pid, prev.year, prev.monthValue),
                repo.month(pid, now.year, now.monthValue),
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                AllocationUiState(
                    currency = values[0] as String,
                    monthLabel = now.month.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercaseChar() } + " " + now.year,
                    year = now.year,
                    month = now.monthValue,
                    incomes = values[1] as List<IncomeEntity>,
                    charges = values[2] as List<ChargeEntity>,
                    envelopes = values[3] as List<EnvelopeEntity>,
                    plannedSavings = (values[6] as MonthEntity?)?.plannedSavings ?: 50000L,
                    existingAllocations = (values[4] as List<AllocationEntity>).associate { it.envelopeId to it.amount },
                    lastMonthAllocations = (values[5] as List<AllocationEntity>).associate { it.envelopeId to it.amount },
                    existingMonth = values[6] as MonthEntity?,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AllocationUiState())

    fun addIncome(pid: Long, year: Int, month: Int, label: String, amount: Cents) {
        viewModelScope.launch { repo.addIncome(IncomeEntity(profileId = pid, year = year, month = month, label = label, amount = amount)) }
    }

    fun deleteIncome(income: IncomeEntity) {
        viewModelScope.launch { repo.deleteIncome(income) }
    }

    fun addCharge(pid: Long, label: String, amount: Cents, day: Int) {
        viewModelScope.launch { repo.addCharge(ChargeEntity(profileId = pid, label = label, amount = amount, dayOfMonth = day)) }
    }

    fun validate(
        pid: Long,
        year: Int,
        month: Int,
        incomeTotal: Cents,
        chargeTotal: Cents,
        plannedSavings: Cents,
        allocations: Map<Long, Cents>,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            repo.upsertMonth(MonthEntity(pid, year, month, incomeTotal, chargeTotal, plannedSavings, closed = false))
            repo.setAllocations(pid, year, month, allocations)
            onDone()
        }
    }
}

@Composable
fun AllocationScreen(
    onBack: () -> Unit,
    onNewBudget: () -> Unit,
    viewModel: AllocationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileId by viewModel.profileId.collectAsStateWithLifecycle()
    var savingsText by remember(state.year, state.month) { mutableStateOf((state.plannedSavings / 100.0).toString().replace('.', ',')) }
    var showIncomeDialog by remember { mutableStateOf(false) }
    var showChargeDialog by remember { mutableStateOf(false) }
    var newIncomeLabel by remember { mutableStateOf("") }
    var newIncomeAmount by remember { mutableStateOf("") }
    var newChargeLabel by remember { mutableStateOf("") }
    var newChargeAmount by remember { mutableStateOf("") }
    var newChargeDay by remember { mutableStateOf("1") }

    val amounts = remember(state.year, state.month, state.existingAllocations) {
        mutableStateMapOf<Long, Cents>().apply {
            state.envelopes.forEach { env -> put(env.id, state.existingAllocations[env.id] ?: env.defaultAmount) }
        }
    }

    val incomeTotal = state.incomes.sumOf { it.amount }
    val chargeTotal = state.charges.sumOf { it.amount }
    val plannedSavings = savingsText.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
    val allocatedTotal = amounts.values.sum()
    val remaining = BudgetMath.remainingToAllocate(incomeTotal, chargeTotal, plannedSavings)
    val left = remaining - allocatedTotal

    val suggestions = state.envelopes.mapNotNull { env ->
        state.lastMonthAllocations[env.id]?.let { env.name to it }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Text(text = "${stringResource(R.string.alloc_title)} — ${state.monthLabel}", style = MaterialTheme.typography.titleLarge)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Waterfall(
                        steps = listOf(
                            stringResource(R.string.alloc_incomes) to incomeTotal.toFloat(),
                            stringResource(R.string.alloc_charges) to -chargeTotal.toFloat(),
                            stringResource(R.string.alloc_savings) to -plannedSavings.toFloat(),
                            stringResource(R.string.alloc_remaining) to remaining.toFloat(),
                        ),
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.error,
                            MaterialTheme.colorScheme.tertiary,
                            MaterialTheme.colorScheme.secondary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.alloc_incomes), style = MaterialTheme.typography.bodyMedium)
                        Text(incomeTotal.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.alloc_charges), style = MaterialTheme.typography.bodyMedium)
                        Text(chargeTotal.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.alloc_savings), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = savingsText,
                            onValueChange = { savingsText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                            modifier = Modifier.fillMaxWidth(0.4f),
                            singleLine = true,
                            suffix = { Text(state.currency) },
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.alloc_remaining), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(remaining.format(state.currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            SectionTitle(stringResource(R.string.alloc_incomes))
            state.incomes.forEach { income ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(income.label, style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(income.amount.format(state.currency), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { viewModel.deleteIncome(income) }) { Text(stringResource(R.string.common_delete)) }
                    }
                }
            }
            TextButton(onClick = { showIncomeDialog = true }) { Text("+ ${stringResource(R.string.add_income)}") }

            SectionTitle(stringResource(R.string.alloc_charges))
            state.charges.forEach { charge ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${charge.label} · j ${charge.dayOfMonth}", style = MaterialTheme.typography.bodyMedium)
                    Text(charge.amount.format(state.currency), style = MaterialTheme.typography.bodyMedium)
                }
            }
            TextButton(onClick = { showChargeDialog = true }) { Text("+ ${stringResource(R.string.alloc_charges)}") }

            if (suggestions.isNotEmpty()) {
                SectionTitle(stringResource(R.string.alloc_suggestions))
                Text(
                    text = stringResource(R.string.alloc_last_month_suggestion, suggestions.joinToString(", ") { "${it.first} ${it.second.format(state.currency)}" }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionTitle(stringResource(R.string.home_budgets))
            state.envelopes.forEach { env ->
                val value = amounts[env.id] ?: 0L
                val maxSlider = maxOf(100000f, (remaining + value).toFloat() * 1.2f, (state.lastMonthAllocations[env.id] ?: 0L).toFloat() * 1.5f)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EnvelopeIcon(env.icon, env.colorHex, 32)
                                Text(env.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                            }
                            Text(value.format(state.currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        val last = state.lastMonthAllocations[env.id]
                        if (last != null && last != value) {
                            Text(
                                text = "M-1 : ${last.format(state.currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Slider(
                            value = value.toFloat().coerceIn(0f, maxSlider),
                            onValueChange = { amounts[env.id] = (it / 500f).toInt() * 500L },
                            valueRange = 0f..maxSlider,
                            steps = 199,
                        )
                    }
                }
            }
            TextButton(onClick = onNewBudget) { Text("+ ${stringResource(R.string.alloc_new_budget)}") }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${stringResource(R.string.alloc_left)} : ${left.format(state.currency)}",
                style = MaterialTheme.typography.titleMedium,
                color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Button(
            onClick = {
                val pid = profileId ?: return@Button
                viewModel.validate(
                    pid = pid,
                    year = state.year,
                    month = state.month,
                    incomeTotal = incomeTotal,
                    chargeTotal = chargeTotal,
                    plannedSavings = plannedSavings,
                    allocations = amounts.toMap(),
                    onDone = onBack,
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(stringResource(R.string.alloc_validate))
        }
    }

    if (showIncomeDialog) {
        AlertDialog(
            onDismissRequest = { showIncomeDialog = false },
            title = { Text(stringResource(R.string.add_income)) },
            text = {
                Column {
                    OutlinedTextField(value = newIncomeLabel, onValueChange = { newIncomeLabel = it }, label = { Text(stringResource(R.string.common_name)) })
                    OutlinedTextField(
                        value = newIncomeAmount,
                        onValueChange = { newIncomeAmount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.common_amount)) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amount = newIncomeAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                    viewModel.addIncome(
                        pid = profileId ?: return@TextButton,
                        year = state.year,
                        month = state.month,
                        label = newIncomeLabel,
                        amount = amount,
                    )
                    showIncomeDialog = false
                }) { Text(stringResource(R.string.common_add)) }
            },
            dismissButton = { TextButton(onClick = { showIncomeDialog = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (showChargeDialog) {
        AlertDialog(
            onDismissRequest = { showChargeDialog = false },
            title = { Text(stringResource(R.string.alloc_charges)) },
            text = {
                Column {
                    OutlinedTextField(value = newChargeLabel, onValueChange = { newChargeLabel = it }, label = { Text(stringResource(R.string.common_name)) })
                    OutlinedTextField(
                        value = newChargeAmount,
                        onValueChange = { newChargeAmount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.common_amount)) },
                    )
                    OutlinedTextField(
                        value = newChargeDay,
                        onValueChange = { newChargeDay = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Jour (1-31)") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amount = newChargeAmount.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                    viewModel.addCharge(
                        pid = profileId ?: return@TextButton,
                        label = newChargeLabel,
                        amount = amount,
                        day = newChargeDay.toIntOrNull()?.coerceIn(1, 31) ?: 1,
                    )
                    showChargeDialog = false
                }) { Text(stringResource(R.string.common_add)) }
            },
            dismissButton = { TextButton(onClick = { showChargeDialog = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
