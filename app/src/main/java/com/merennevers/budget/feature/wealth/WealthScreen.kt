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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.BudgetMath
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EnvelopeIcon
import com.merennevers.budget.ui.components.SectionTitle
import com.merennevers.budget.ui.components.charts.RingProgress
import com.merennevers.budget.ui.components.charts.TrendLine
import com.merennevers.budget.ui.theme.colorFromHex
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class WealthUiState(
    val currency: String = "EUR",
    val total: Cents = 0L,
    val accounts: List<AccountEntity> = emptyList(),
    val history: List<Float> = emptyList(),
    val historyLabels: List<String> = emptyList(),
    val avgMonthlySavings: Cents = 0L,
)

@HiltViewModel
class WealthViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    private val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<WealthUiState> = profileId.flatMapLatest { pid ->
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
            val months = (11 downTo 0).map { now.minusMonths(it.toLong()) }
            val history = months.map { d ->
                val key = d.year to d.monthValue
                val after = contributionsByMonth.filter { (c, _) -> c.first > key.first || (c.first == key.first && c.second > key.second) }.sumOf { it.second }
                (total - after).toFloat()
            }
            val labels = months.map { d ->
                d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE)
            }
            val avg = if (contributionsByMonth.isNotEmpty()) {
                contributionsByMonth.map { it.second }.average().toLong()
            } else 0L

            WealthUiState(currency, total, accounts, history, labels, avg)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WealthUiState())
}

@Composable
fun WealthScreen(
    onBack: () -> Unit,
    viewModel: WealthViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var rate by remember { mutableStateOf(3f) }
    var years by remember { mutableStateOf(10f) }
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
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    Text(text = stringResource(R.string.wealth_title), style = MaterialTheme.typography.titleLarge)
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
        item { SectionTitle(stringResource(R.string.wealth_goals), modifier = Modifier.padding(horizontal = 16.dp)) }
        items(state.accounts, key = { it.id }) { account ->
            Card(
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
}
