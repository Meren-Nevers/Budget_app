package com.merennevers.budget.feature.home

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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.ChargeEntity
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.AlertLevel
import com.merennevers.budget.domain.BudgetMath
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.Variance
import com.merennevers.budget.domain.format
import com.merennevers.budget.domain.formatPercent
import com.merennevers.budget.ui.components.BudgetProgressBar
import com.merennevers.budget.ui.components.EnvelopeIcon
import com.merennevers.budget.ui.components.SectionTitle
import com.merennevers.budget.ui.components.alertColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class EnvelopeUi(
    val envelope: EnvelopeEntity,
    val allocated: Cents,
    val spent: Cents,
    val transfersIn: Cents,
    val transfersOut: Cents,
) {
    val effectiveAllocated: Cents get() = allocated + transfersIn - transfersOut
    val remaining: Cents get() = effectiveAllocated - spent
    val level: AlertLevel get() = BudgetMath.alertLevel(spent, effectiveAllocated)
}

data class HomeUiState(
    val loading: Boolean = true,
    val profileName: String = "",
    val currency: String = "EUR",
    val monthLabel: String = "",
    val monthExists: Boolean = false,
    val incomeTotal: Cents = 0L,
    val chargeTotal: Cents = 0L,
    val plannedSavings: Cents = 0L,
    val remainingToAllocate: Cents = 0L,
    val expenses: Cents = 0L,
    val livingLeft: Cents = 0L,
    val expenseVarianceVsM1: Variance? = null,
    val envelopes: List<EnvelopeUi> = emptyList(),
    val upcomingCharges: List<ChargeEntity> = emptyList(),
    val wealth: Cents = 0L,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    private val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val selectedMonth: kotlinx.coroutines.flow.MutableStateFlow<Pair<Int, Int>> =
        kotlinx.coroutines.flow.MutableStateFlow(LocalDate.now().let { it.year to it.monthValue })

    val uiState: StateFlow<HomeUiState> = kotlinx.coroutines.flow.combine(profileId, selectedMonth) { pid, ym ->
        pid to ym
    }
        .flatMapLatest { (pid, ym) ->
            if (pid == null) {
                flowOf(HomeUiState(loading = false))
            } else {
                val (y, m) = ym
                val prev = LocalDate.of(y, m, 1).minusMonths(1)
                combine(
                    listOf(
                        repo.profile(pid),
                        prefs.currency,
                        repo.month(pid, y, m),
                        repo.incomeTotal(pid, y, m),
                        repo.chargeTotal(pid),
                        repo.monthFlowTotals(pid, y, m),
                        repo.monthFlowTotals(pid, prev.year, prev.monthValue),
                        repo.activeEnvelopes(pid),
                        repo.allocations(pid, y, m),
                        repo.spendByEnvelope(pid, y, m),
                        repo.transfersOfMonth(pid, y, m),
                        repo.charges(pid),
                        repo.totalWealth(pid),
                        repo.allTotals(pid),
                    )
                ) { values ->
                    val profile = values[0] as com.merennevers.budget.data.db.ProfileEntity?
                    val currency = values[1] as String
                    val month = values[2] as com.merennevers.budget.data.db.MonthEntity?
                    val incomeTotal = values[3] as Cents
                    val chargeTotal = values[4] as Cents
                    val totals = values[5] as com.merennevers.budget.data.db.MonthFlowTotals
                    val prevTotals = values[6] as com.merennevers.budget.data.db.MonthFlowTotals
                    @Suppress("UNCHECKED_CAST")
                    val envelopes = values[7] as List<EnvelopeEntity>
                    @Suppress("UNCHECKED_CAST")
                    val allocations = values[8] as List<com.merennevers.budget.data.db.AllocationEntity>
                    @Suppress("UNCHECKED_CAST")
                    val spends = values[9] as List<com.merennevers.budget.data.db.EnvelopeSpend>
                    @Suppress("UNCHECKED_CAST")
                    val transfers = values[10] as List<com.merennevers.budget.data.db.TransferEntity>
                    @Suppress("UNCHECKED_CAST")
                    val charges = values[11] as List<ChargeEntity>
                    val wealth = values[12] as Cents
                    @Suppress("UNCHECKED_CAST")
                    val allTotals = values[13] as List<com.merennevers.budget.data.db.MonthTotalsRow>

                    val plannedSavings = month?.plannedSavings ?: 0L
                    val effectiveIncome = month?.incomeTotal ?: incomeTotal
                    val effectiveCharges = month?.chargeTotal ?: chargeTotal
                    val remaining = BudgetMath.remainingToAllocate(effectiveIncome, effectiveCharges, plannedSavings)

                    val allocMap = allocations.associate { it.envelopeId to it.amount }
                    val spendMap = spends.associate { it.envelopeId to it.total }
                    val envelopeUis = envelopes.map { env ->
                        val tin = transfers.filter { it.toEnvelopeId == env.id }.sumOf { it.amount }
                        val tout = transfers.filter { it.fromEnvelopeId == env.id }.sumOf { it.amount }
                        EnvelopeUi(env, allocMap[env.id] ?: 0L, spendMap[env.id] ?: 0L, tin, tout)
                    }.filter { it.allocated > 0 || it.spent > 0 }

                    val today = LocalDate.now()
                    val upcoming = charges
                        .filter { it.dayOfMonth >= today.dayOfMonth }
                        .sortedBy { it.dayOfMonth }

                    val monthKey = y to m
                    val currentRow = allTotals.firstOrNull { it.year == y && it.month == m }
                    val prevRow = allTotals.firstOrNull { it.year == prev.year && it.month == prev.monthValue }
                    val variance = if (currentRow != null && prevRow != null) {
                        BudgetMath.variance(currentRow.expenses, prevRow.expenses)
                    } else {
                        BudgetMath.variance(totals.expenses, prevTotals.expenses)
                    }

                    HomeUiState(
                        loading = false,
                        profileName = profile?.name ?: "",
                        currency = currency,
                        monthLabel = LocalDate.of(y, m, 1).month.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercaseChar() } + " " + y,
                        monthExists = month != null,
                        incomeTotal = effectiveIncome,
                        chargeTotal = effectiveCharges,
                        plannedSavings = plannedSavings,
                        remainingToAllocate = remaining,
                        expenses = totals.expenses,
                        livingLeft = remaining - totals.expenses,
                        expenseVarianceVsM1 = variance,
                        envelopes = envelopeUis,
                        upcomingCharges = upcoming,
                        wealth = wealth,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    fun previousMonth() {
        val (y, m) = selectedMonth.value
        val d = LocalDate.of(y, m, 1).minusMonths(1)
        selectMonth(d.year, d.monthValue)
    }

    fun nextMonth() {
        val (y, m) = selectedMonth.value
        val d = LocalDate.of(y, m, 1).plusMonths(1)
        val limit = LocalDate.now().plusMonths(12)
        if (d.year < limit.year || (d.year == limit.year && d.monthValue <= limit.monthValue)) {
            selectMonth(d.year, d.monthValue)
        }
    }

    private fun selectMonth(y: Int, m: Int) {
        selectedMonth.value = y to m
        viewModelScope.launch {
            profileId.value?.let { repo.ensurePastMonthSnapshot(it, y, m) }
        }
    }
}

@Composable
fun HomeScreen(
    onOpenAllocation: () -> Unit,
    onOpenWealth: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currency = state.currency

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
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    IconButton(onClick = { viewModel.previousMonth() }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = null)
                    }
                    Text(
                        text = state.monthLabel,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    IconButton(onClick = { viewModel.nextMonth() }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null)
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = stringResource(R.string.home_remaining_to_live),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = state.livingLeft.format(currency),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (state.livingLeft < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                val v = state.expenseVarianceVsM1
                val pctText = v?.percent?.let { String.format(Locale.FRANCE, "%+.1f", it) }
                if (pctText != null) {
                    Text(
                        text = "${stringResource(R.string.analysis_expenses)} $pctText % ${stringResource(R.string.home_vs_last_month)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (v.amount <= 0) Color(0xFF2E7D32) else Color(0xFFC62828),
                    )
                }
            }
        }
        item {
            Card(
                onClick = onOpenAllocation,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.home_to_allocate),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = state.remainingToAllocate.format(currency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!state.monthExists) {
                            Text(
                                text = stringResource(R.string.home_allocate_now),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.home_budgets), modifier = Modifier.padding(horizontal = 16.dp))
        }
        items(state.envelopes, key = { it.envelope.id }) { env ->
            Card(
                onClick = onOpenTransactions,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EnvelopeIcon(env.envelope.icon, env.envelope.colorHex, 36)
                            Column(modifier = Modifier.padding(start = 10.dp)) {
                                Text(text = env.envelope.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "${env.spent.format(currency)} / ${env.effectiveAllocated.format(currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val level = env.level
                        Text(
                            text = when (level) {
                                AlertLevel.OK -> env.remaining.format(currency)
                                AlertLevel.WARNING -> stringResource(R.string.home_alert_budget, env.envelope.name, (env.spent * 100 / env.effectiveAllocated.coerceAtLeast(1)).toInt())
                                AlertLevel.CRITICAL -> stringResource(R.string.home_alert_budget, env.envelope.name, 100)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = alertColor(level),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    BudgetProgressBar(
                        spent = env.spent,
                        allocated = env.effectiveAllocated,
                        baseColor = com.merennevers.budget.ui.theme.colorFromHex(env.envelope.colorHex),
                    )
                }
            }
        }
        item {
            if (state.envelopes.isEmpty()) {
                Text(
                    text = stringResource(R.string.common_empty_budgets),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.home_upcoming), modifier = Modifier.padding(horizontal = 16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    val today = LocalDate.now()
                    state.upcomingCharges.forEach { charge ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = "${charge.label} · j ${charge.dayOfMonth}", style = MaterialTheme.typography.bodyMedium)
                            val days = charge.dayOfMonth - today.dayOfMonth
                            Text(
                                text = charge.amount.format(currency) + " · " + when {
                                    days <= 0 -> stringResource(R.string.home_today)
                                    days == 1 -> stringResource(R.string.home_tomorrow)
                                    else -> stringResource(R.string.home_days, days)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (state.upcomingCharges.isEmpty()) {
                        Text(
                            text = "—",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            Card(
                onClick = onOpenWealth,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = stringResource(R.string.home_wealth), style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.wealth.format(currency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
