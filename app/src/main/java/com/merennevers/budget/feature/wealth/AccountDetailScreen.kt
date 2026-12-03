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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.AccountEntity
import com.merennevers.budget.data.db.AccountMonthlyRow
import com.merennevers.budget.data.db.TransactionEntity
import com.merennevers.budget.data.db.TxType
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EnvelopeIcon
import com.merennevers.budget.ui.components.SectionTitle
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

data class AccountDetailUiState(
    val currency: String = "EUR",
    val account: AccountEntity? = null,
    val movements: List<TransactionEntity> = emptyList(),
    val history: List<Float> = emptyList(),
    val historyLabels: List<String> = emptyList(),
    val netContrib: Cents = 0L,
)

@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val accountId: Long = savedStateHandle.get<String>("accountId")?.toLongOrNull() ?: 0L

    private val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<AccountDetailUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(AccountDetailUiState())
        else combine(
            prefs.currency,
            repo.accountFlow(accountId),
            repo.accountTransactions(pid, accountId),
            repo.accountMonthly(pid),
        ) { values ->
            val currency = values[0] as String
            @Suppress("UNCHECKED_CAST")
            val account = values[1] as AccountEntity?
            @Suppress("UNCHECKED_CAST")
            val movements = values[2] as List<TransactionEntity>
            @Suppress("UNCHECKED_CAST")
            val monthly = values[3] as List<AccountMonthlyRow>
            if (account == null) {
                AccountDetailUiState(currency = currency)
            } else {
                val rows = monthly.filter { it.accountId == accountId }
                val byMonth = rows
                    .groupBy({ it.year to it.month }, { it.total })
                    .mapValues { (_, v) -> v.sum() }
                    .toList()
                    .sortedWith(compareBy({ it.first.first }, { it.first.second }))
                val now = LocalDate.now()
                val keys = (byMonth.map { (key, _) -> LocalDate.of(key.first, key.second, 1) } + now.withDayOfMonth(1))
                    .distinct()
                    .sorted()
                val history = keys.map { d ->
                    val key = d.year to d.monthValue
                    val after = byMonth.filter { (c, _) -> c.first > key.first || (c.first == key.first && c.second > key.second) }.sumOf { it.second }
                    (account.balance - after).toFloat()
                }
                val labels = keys.map { d ->
                    d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE) + " " + (d.year % 100).toString().padStart(2, '0')
                }
                AccountDetailUiState(
                    currency = currency,
                    account = account,
                    movements = movements,
                    history = history,
                    historyLabels = labels,
                    netContrib = rows.sumOf { it.total },
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AccountDetailUiState())
}

@Composable
fun AccountDetailScreen(
    onBack: () -> Unit,
    viewModel: AccountDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val account = state.account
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                if (account != null) {
                    EnvelopeIcon(account.icon, account.colorHex, 32)
                }
                Text(
                    text = account?.name ?: stringResource(R.string.wealth_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (account != null) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = stringResource(R.string.wealth_total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = account.balance.format(currency),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (account.annualRatePct > 0) {
                        Text(
                            text = "${account.annualRatePct} %/an",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val gain = account.balance - state.netContrib
                    if (state.netContrib > 0) {
                        val sign = if (gain >= 0) "+" else "−"
                        Text(
                            text = "Versements nets : ${state.netContrib.format(currency)} \u00b7 $sign${kotlin.math.abs(gain).format(currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (gain >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            item {
                SectionTitle(stringResource(R.string.wealth_evolution), modifier = Modifier.padding(horizontal = 16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        TrendLine(points = state.history, color = colorFromHex(account.colorHex))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(state.historyLabels.firstOrNull() ?: "", style = MaterialTheme.typography.labelSmall)
                            Text(state.historyLabels.lastOrNull() ?: "", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item { SectionTitle(stringResource(R.string.account_movements), modifier = Modifier.padding(horizontal = 16.dp)) }
        items(state.movements, key = { it.id }) { tx ->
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
                        Text(tx.note.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium)
                        Text(LocalDate.ofEpochDay(tx.epochDay).toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = (if (tx.type == TxType.EXPENSE) "+" else "−") + tx.amount.format(currency),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (tx.type == TxType.EXPENSE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (state.movements.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.account_no_movements),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
