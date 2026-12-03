package com.merennevers.budget.feature.analysis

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.merennevers.budget.data.db.MonthEntity
import com.merennevers.budget.data.db.MonthTotalsRow
import com.merennevers.budget.data.db.CategoryTotalsRow
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.PostTxTotalsRow
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.BudgetMath
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.MonthTotals
import com.merennevers.budget.domain.PeriodComparison
import com.merennevers.budget.domain.YearComparison
import com.merennevers.budget.domain.format
import com.merennevers.budget.domain.formatPercent
import com.merennevers.budget.ui.components.SectionTitle
import com.merennevers.budget.ui.components.StatCard
import com.merennevers.budget.ui.components.charts.ComparisonBars
import com.merennevers.budget.ui.components.charts.StackedBars
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class AnalysisUiState(
    val loading: Boolean = true,
    val currency: String = "EUR",
    val monthLabel: String = "",
    val year: Int = 0,
    val month: Int = 0,
    val allMonths: List<MonthTotals> = emptyList(),
    val vsM1: PeriodComparison? = null,
    val vsN1: PeriodComparison? = null,
    val yearly: YearComparison? = null,
    val categoryBars: List<Triple<String, Float, Float>> = emptyList(),
    val postBars: List<Triple<String, Float, Float>> = emptyList(),
    val stackedSeries: Map<String, List<Float>> = emptyMap(),
    val stackedLabels: List<String> = emptyList(),
    val bestMonthLabel: String = "—",
    val worstMonthLabel: String = "—",
    val topIncreases: List<Pair<String, com.merennevers.budget.domain.Variance>> = emptyList(),
    val topDecreases: List<Pair<String, com.merennevers.budget.domain.Variance>> = emptyList(),
)

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    private val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val selectedMonth: MutableStateFlow<Pair<Int, Int>> = MutableStateFlow(
        LocalDate.now().let { it.year to it.monthValue }
    )

    val uiState: StateFlow<AnalysisUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(AnalysisUiState(loading = false))
        else combine(
            prefs.currency,
            repo.months(pid),
            repo.allTotals(pid),
            repo.categoryTotals(pid),
            selectedMonth,
            repo.expensePosts(pid),
            repo.expensePostTxTotals(pid),
        ) { values ->
            val currency = values[0] as String
            @Suppress("UNCHECKED_CAST")
            val months = values[1] as List<MonthEntity>
            @Suppress("UNCHECKED_CAST")
            val totals = values[2] as List<MonthTotalsRow>
            @Suppress("UNCHECKED_CAST")
            val categories = values[3] as List<CategoryTotalsRow>
            val selection = values[4] as Pair<Int, Int>
            @Suppress("UNCHECKED_CAST")
            val posts = values[5] as List<ExpensePostEntity>
            @Suppress("UNCHECKED_CAST")
            val postTotals = values[6] as List<PostTxTotalsRow>
            selectedMonth.value = selection
            buildState(pid, currency, months, totals, categories, posts, postTotals)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AnalysisUiState())

    private fun buildState(
        pid: Long,
        currency: String,
        months: List<MonthEntity>,
        totals: List<MonthTotalsRow>,
        categories: List<CategoryTotalsRow>,
        posts: List<ExpensePostEntity>,
        postTxTotals: List<PostTxTotalsRow>,
    ): AnalysisUiState {
        val monthMap = months.associateBy { it.year to it.month }
        val allMonths = totals.map { row ->
            val m = monthMap[row.year to row.month]
            MonthTotals(
                year = row.year,
                month = row.month,
                incomes = m?.incomeTotal ?: row.incomes,
                fixedCharges = m?.chargeTotal ?: 0L,
                expenses = row.expenses,
                savings = row.savings,
                byCategory = categories
                    .filter { it.year == row.year && it.month == row.month }
                    .associate { it.category to it.total },
            )
        }.sortedWith(compareBy({ it.year }, { it.month }))

        var (selYear, selMonth) = selectedMonth.value
        if (allMonths.isNotEmpty() && allMonths.none { it.year == selYear && it.month == selMonth }) {
            val last = allMonths.last()
            selYear = last.year
            selMonth = last.month
        }

        fun find(y: Int, m: Int) = allMonths.firstOrNull { it.year == y && it.month == m }
        val current = find(selYear, selMonth) ?: return AnalysisUiState(loading = false, currency = currency, allMonths = allMonths)
        val prev = LocalDate.of(selYear, selMonth, 1).minusMonths(1)
        val yearAgo = LocalDate.of(selYear, selMonth, 1).minusYears(1)

        val vsM1 = PeriodComparison("M-1", current, find(prev.year, prev.monthValue))
        val vsN1 = PeriodComparison("N-1", current, find(yearAgo.year, yearAgo.monthValue))
        val yearly = YearComparison(
            selYear,
            selYear - 1,
            BudgetMath.aggregateYear(allMonths, selYear),
            BudgetMath.aggregateYear(allMonths, selYear - 1),
        )

        val (best, worst) = BudgetMath.bestWorstMonth(allMonths)
        fun label(m: MonthTotals?) = m?.let {
            LocalDate.of(it.year, it.month, 1).month.getDisplayName(TextStyle.SHORT, Locale.FRANCE) + " " + it.year
        } ?: "—"

        val base = vsM1.base?.byCategory ?: emptyMap()
        val movers = BudgetMath.topMovers(current.byCategory, base, 6)

        val catBars = (current.byCategory.keys + (vsM1.base?.byCategory?.keys ?: emptySet()) + (vsN1.base?.byCategory?.keys ?: emptySet()))
            .map { cat ->
                Triple(
                    cat,
                    (current.byCategory[cat] ?: 0L).toFloat(),
                    ((vsM1.base?.byCategory?.get(cat) ?: 0L) + (vsN1.base?.byCategory?.get(cat) ?: 0L)).toFloat() / if (vsM1.base != null && vsN1.base != null) 2f else 1f,
                )
            }
            .sortedByDescending { it.second }
            .take(6)

        val postName = posts.associate { it.id to it.label }
        fun postTotalsFor(y: Int, m: Int) =
            postTxTotals.filter { it.year == y && it.month == m }.associate { it.postId to it.total }
        val curPosts = postTotalsFor(selYear, selMonth)
        val prevPosts = postTotalsFor(prev.year, prev.monthValue)
        val postBars = (curPosts.keys + prevPosts.keys)
            .map { postId ->
                Triple(
                    postName[postId] ?: "?",
                    (curPosts[postId] ?: 0L).toFloat(),
                    (prevPosts[postId] ?: 0L).toFloat(),
                )
            }
            .sortedByDescending { it.second }
            .take(6)

        val last12 = allMonths.takeLast(12)
        val stacked = last12.firstOrNull()?.byCategory?.keys?.union(last12.flatMap { it.byCategory.keys })?.toList() ?: emptyList()
        val series = stacked.associateWith { cat -> last12.map { (it.byCategory[cat] ?: 0L).toFloat() } }
        val labels12 = last12.map { LocalDate.of(it.year, it.month, 1).month.getDisplayName(TextStyle.SHORT, Locale.FRANCE) }

        return AnalysisUiState(
            loading = false,
            currency = currency,
            monthLabel = LocalDate.of(selYear, selMonth, 1).month.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercaseChar() } + " $selYear",
            year = selYear,
            month = selMonth,
            allMonths = allMonths,
            vsM1 = vsM1,
            vsN1 = vsN1,
            yearly = yearly,
            categoryBars = catBars,
            postBars = postBars,
            stackedSeries = series,
            stackedLabels = labels12,
            bestMonthLabel = label(best),
            worstMonthLabel = label(worst),
            topIncreases = movers.filter { it.second.amount > 0 },
            topDecreases = movers.filter { it.second.amount < 0 },
        )
    }

    fun previousMonth() {
        val (y, m) = selectedMonth.value
        val d = LocalDate.of(y, m, 1).minusMonths(1)
        selectedMonth.value = d.year to d.monthValue
    }

    fun nextMonth() {
        val (y, m) = selectedMonth.value
        val d = LocalDate.of(y, m, 1).plusMonths(1)
        val now = LocalDate.now()
        if (d.year < now.year || (d.year == now.year && d.monthValue <= now.monthValue)) {
            selectedMonth.value = d.year to d.monthValue
        }
    }
}

@Composable
fun varianceText(variance: com.merennevers.budget.domain.Variance?, currency: String): String {
    if (variance == null) return "—"
    val sign = if (variance.amount >= 0) "+" else ""
    val pct = variance.percent?.let { " (${if (it >= 0) "+" else ""}${String.format(Locale.FRANCE, "%.1f", it)} %)" } ?: ""
    return "$sign${variance.amount.format(currency)}$pct"
}

@Composable
fun AnalysisScreen(
    onOpenStory: () -> Unit,
    viewModel: AnalysisViewModel = hiltViewModel(),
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
                Text(text = stringResource(R.string.analysis_title), style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.previousMonth() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                    Text(state.monthLabel, style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { viewModel.nextMonth() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard(
                        title = stringResource(R.string.analysis_expenses) + " · " + stringResource(R.string.analysis_vs_prev),
                        value = varianceText(state.vsM1?.expenseVariance, currency),
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        title = stringResource(R.string.analysis_expenses) + " · " + stringResource(R.string.analysis_vs_last_year),
                        value = varianceText(state.vsN1?.expenseVariance, currency),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard(
                        title = stringResource(R.string.analysis_savings_rate),
                        value = state.vsM1?.savingsRate?.let { formatPercent(it) } ?: "—",
                        subtitle = "M-1 : " + (state.vsM1?.baseSavingsRate?.let { formatPercent(it) } ?: "—") +
                            " · N-1 : " + (state.vsN1?.baseSavingsRate?.let { formatPercent(it) } ?: "—"),
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        title = stringResource(R.string.analysis_best_month) + " / " + stringResource(R.string.analysis_worst_month),
                        value = state.bestMonthLabel,
                        subtitle = state.worstMonthLabel,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.analysis_by_post_category) + " — " + stringResource(R.string.analysis_vs_prev), modifier = Modifier.padding(horizontal = 16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ComparisonBars(
                        data = state.categoryBars,
                        colorA = MaterialTheme.colorScheme.primary,
                        colorB = MaterialTheme.colorScheme.tertiary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "■ ${state.monthLabel}   ■ M-1",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (state.postBars.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.posts_title) + " — " + stringResource(R.string.analysis_vs_prev), modifier = Modifier.padding(horizontal = 16.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        ComparisonBars(
                            data = state.postBars,
                            colorA = MaterialTheme.colorScheme.secondary,
                            colorB = MaterialTheme.colorScheme.tertiary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "■ ${state.monthLabel}   ■ M-1",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.analysis_by_post_category) + " — 12 mois", modifier = Modifier.padding(horizontal = 16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                StackedBars(
                    series = state.stackedSeries,
                    labels = state.stackedLabels,
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                        MaterialTheme.colorScheme.secondary,
                        Color(0xFFEF6C00),
                        Color(0xFF7B1FA2),
                        Color(0xFF00897B),
                    ),
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.analysis_top_increase), modifier = Modifier.padding(horizontal = 16.dp))
            state.topIncreases.forEach { (cat, v) ->
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat, style = MaterialTheme.typography.bodyMedium)
                    Text(varianceText(v, currency), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC62828))
                }
            }
            SectionTitle(stringResource(R.string.analysis_top_decrease), modifier = Modifier.padding(horizontal = 16.dp))
            state.topDecreases.forEach { (cat, v) ->
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat, style = MaterialTheme.typography.bodyMedium)
                    Text(varianceText(v, currency), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF2E7D32))
                }
            }
        }
        item {
            val y = state.yearly
            if (y != null) {
                SectionTitle(stringResource(R.string.analysis_yearly) + " ${y.year}" + (y.baseYear?.let { " vs $it" } ?: ""), modifier = Modifier.padding(horizontal = 16.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.analysis_expenses), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                y.totals.expenses.format(currency) + "  (" + varianceText(y.expenseVariance, currency) + ")",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.analysis_monthly_avg), style = MaterialTheme.typography.bodyMedium)
                            Text(y.monthlyAverageExpenses.format(currency), style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.analysis_savings_rate), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                (y.savingsRate?.let { formatPercent(it) } ?: "—") + " / " + (y.baseSavingsRate?.let { formatPercent(it) } ?: "—"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        item {
            TextButton(onClick = onOpenStory, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.analysis_story))
            }
        }
    }
}
