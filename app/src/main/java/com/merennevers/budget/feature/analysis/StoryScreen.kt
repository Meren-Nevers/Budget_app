package com.merennevers.budget.feature.analysis

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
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
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.MonthEntity
import com.merennevers.budget.data.db.MonthTotalsRow
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.BudgetMath
import com.merennevers.budget.domain.MonthTotals
import com.merennevers.budget.domain.format
import com.merennevers.budget.domain.formatPercent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class StoryUiState(
    val currency: String = "EUR",
    val monthLabel: String = "",
    val incomes: Long = 0,
    val charges: Long = 0,
    val expenses: Long = 0,
    val savings: Long = 0,
    val savingsRate: Double? = null,
    val vsM1: String = "—",
    val topCategories: List<Pair<String, Long>> = emptyList(),
    val bestLabel: String = "—",
)

@HiltViewModel
class StoryViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    private val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<StoryUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(StoryUiState())
        else {
            val now = LocalDate.now()
            val prev = now.minusMonths(1)
            combine(
                prefs.currency,
                repo.month(pid, now.year, now.monthValue),
                repo.allTotals(pid),
                repo.categoryTotals(pid),
            ) { values ->
                val currency = values[0] as String
                val month = values[1] as MonthEntity?
                @Suppress("UNCHECKED_CAST")
                val totals = values[2] as List<MonthTotalsRow>
                @Suppress("UNCHECKED_CAST")
                val categories = values[3] as List<com.merennevers.budget.data.db.CategoryTotalsRow>

                val cur = totals.firstOrNull { it.year == now.year && it.month == now.monthValue }
                val prv = totals.firstOrNull { it.year == prev.year && it.month == prev.monthValue }
                val allMonths = totals.map { MonthTotals(it.year, it.month, month?.incomeTotal ?: it.incomes, 0L, it.expenses, it.savings) }
                val (best, _) = BudgetMath.bestWorstMonth(allMonths)

                StoryUiState(
                    currency = currency,
                    monthLabel = now.month.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercaseChar() } + " " + now.year,
                    incomes = month?.incomeTotal ?: cur?.incomes ?: 0L,
                    charges = month?.chargeTotal ?: 0L,
                    expenses = cur?.expenses ?: 0L,
                    savings = cur?.savings ?: 0L,
                    savingsRate = if ((month?.incomeTotal ?: cur?.incomes ?: 0L) > 0) {
                        (cur?.savings ?: 0L).toDouble() / (month?.incomeTotal ?: cur?.incomes ?: 1L).toDouble()
                    } else null,
                    vsM1 = if (cur != null && prv != null) {
                        val v = BudgetMath.variance(cur.expenses, prv.expenses)
                        (if (v.amount >= 0) "+" else "") + v.amount.format(currency) +
                            (v.percent?.let { " (${if (it >= 0) "+" else ""}${String.format(Locale.FRANCE, "%.1f", it)} %)" } ?: "")
                    } else "—",
                    topCategories = categories
                        .filter { it.year == now.year && it.month == now.monthValue }
                        .sortedByDescending { it.total }
                        .take(5)
                        .map { it.category to it.total },
                    bestLabel = best?.let {
                        LocalDate.of(it.year, it.month, 1).month.getDisplayName(TextStyle.SHORT, Locale.FRANCE) + " " + it.year
                    } ?: "—",
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StoryUiState())

    fun buildText(state: StoryUiState): String {
        val sb = StringBuilder()
        sb.appendLine("Rapport mensuel — ${state.monthLabel}")
        sb.appendLine("Revenus : ${state.incomes.format(state.currency)}")
        sb.appendLine("Charges : ${state.charges.format(state.currency)}")
        sb.appendLine("Dépenses : ${state.expenses.format(state.currency)} (vs M-1 : ${state.vsM1})")
        sb.appendLine("Épargne : ${state.savings.format(state.currency)}")
        sb.appendLine("Taux d'épargne : ${state.savingsRate?.let { formatPercent(it) } ?: "—"}")
        sb.appendLine("Meilleur mois : ${state.bestLabel}")
        sb.appendLine("Top catégories :")
        state.topCategories.forEach { (cat, amount) -> sb.appendLine("  $cat : ${amount.format(state.currency)}") }
        sb.appendLine("Généré par Budget — données 100 % locales.")
        return sb.toString()
    }

    fun exportPdf(context: Context, state: StoryUiState, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "reports").apply { mkdirs() }
                val file = File(dir, "rapport-${state.monthLabel.replace(' ', '_')}.pdf")
                val doc = PdfDocument()
                val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
                val canvas = page.canvas
                val paint = Paint().apply { textSize = 14f; color = android.graphics.Color.BLACK }
                val titlePaint = Paint().apply { textSize = 22f; color = android.graphics.Color.BLACK; isFakeBoldText = true }
                var y = 60f
                canvas.drawText("Rapport mensuel — ${state.monthLabel}", 40f, y, titlePaint)
                y += 40f
                buildText(state).lines().forEach { line ->
                    if (y > 800f) return@forEach
                    canvas.drawText(line, 40f, y, paint)
                    y += 22f
                }
                doc.finishPage(page)
                file.outputStream().use { doc.writeTo(it) }
                doc.close()
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            onDone(uri)
        }
    }
}

@Composable
fun StoryScreen(
    onBack: () -> Unit,
    viewModel: StoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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
                    Text(stringResource(R.string.analysis_story), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(state.monthLabel, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Revenus", style = MaterialTheme.typography.bodyMedium)
                        Text(state.incomes.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Charges", style = MaterialTheme.typography.bodyMedium)
                        Text(state.charges.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.analysis_expenses), style = MaterialTheme.typography.bodyMedium)
                        Text("${state.expenses.format(state.currency)} (vs M-1 : ${state.vsM1})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Épargne", style = MaterialTheme.typography.bodyMedium)
                        Text(state.savings.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.analysis_savings_rate), style = MaterialTheme.typography.bodyMedium)
                        Text(state.savingsRate?.let { formatPercent(it) } ?: "—", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.analysis_best_month), style = MaterialTheme.typography.bodyMedium)
                        Text(state.bestLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    state.topCategories.forEach { (cat, amount) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cat, style = MaterialTheme.typography.bodySmall)
                            Text(amount.format(state.currency), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, viewModel.buildText(state))
                        }
                        context.startActivity(Intent.createChooser(intent, null))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.IosShare, contentDescription = null)
                    Text(stringResource(R.string.analysis_share_image), modifier = Modifier.padding(start = 8.dp))
                }
                Button(
                    onClick = {
                        viewModel.exportPdf(context, state) { uri ->
                            if (uri != null) {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Text(stringResource(R.string.analysis_share_pdf), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
