package com.merennevers.budget.feature.posts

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.PostCategoryTotalsRow
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.euros
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.components.EmptyState
import com.merennevers.budget.ui.components.SectionTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class ExpensePostsUiState(
    val currency: String = "EUR",
    val monthLabel: String = "",
    val year: Int = 0,
    val month: Int = 0,
    val posts: List<ExpensePostEntity> = emptyList(),
    val categoryTotals: List<Pair<String, Cents>> = emptyList(),
    val monthTotal: Cents = 0L,
    val assignedMonth: Map<Long, Cents> = emptyMap(),
)

@HiltViewModel
class ExpensePostsViewModel @Inject constructor(
    private val repo: BudgetRepository,
    prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val selected = MutableStateFlow(LocalDate.now().let { it.year to it.monthValue })

    val uiState: StateFlow<ExpensePostsUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(ExpensePostsUiState())
        else combine(
            prefs.currency,
            selected,
            repo.expensePosts(pid),
            repo.expensePostCategoryTotals(pid),
            repo.expensePostTxTotals(pid),
        ) { c, ym, posts, cats, txTotals ->
            val (y, m) = ym
            val monthPosts = posts.filter { post ->
                val d = LocalDate.ofEpochDay(post.epochDay)
                d.year == y && d.monthValue == m
            }
            val monthCats = cats
                .filter { it.year == y && it.month == m }
                .sortedByDescending { it.total }
                .map { it.category to it.total }
            val assigned = txTotals
                .filter { it.year == y && it.month == m }
                .associate { it.postId to it.total }
            val d = LocalDate.of(y, m, 1)
            ExpensePostsUiState(
                currency = c,
                year = y,
                month = m,
                monthLabel = d.month.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercaseChar() } + " " + y,
                posts = monthPosts,
                categoryTotals = monthCats,
                monthTotal = monthPosts.sumOf { it.amount },
                assignedMonth = assigned,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ExpensePostsUiState())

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

    fun addPost(pid: Long, label: String, amount: Cents, epochDay: Long, category: String) {
        viewModelScope.launch {
            repo.addExpensePost(
                ExpensePostEntity(
                    profileId = pid,
                    epochDay = epochDay,
                    label = label,
                    amount = amount,
                    category = category.ifBlank { "divers" },
                )
            )
        }
    }

    fun delete(post: ExpensePostEntity) {
        viewModelScope.launch { repo.deleteExpensePost(post) }
    }

    fun updatePost(post: ExpensePostEntity) {
        viewModelScope.launch { repo.updateExpensePost(post) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensePostsScreen(
    onBack: () -> Unit,
    viewModel: ExpensePostsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileId by viewModel.profileId.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingPost by remember { mutableStateOf<ExpensePostEntity?>(null) }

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
                    Text(stringResource(R.string.posts_title), style = MaterialTheme.typography.titleLarge)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.previousMonth() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    Text(state.monthLabel, style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { viewModel.nextMonth() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) }
                    IconButton(onClick = {
                        editingPost = null
                        label = ""
                        amountText = ""
                        category = ""
                        selectedDate = LocalDate.now()
                        showDialog = true
                    }) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.posts_add)) }
                }
            }
        }
        if (state.categoryTotals.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.posts_by_category), modifier = Modifier.padding(horizontal = 16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        state.categoryTotals.forEach { (cat, total) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cat, style = MaterialTheme.typography.bodyMedium)
                                Text(total.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.analysis_expenses), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(state.monthTotal.format(state.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        items(state.posts, key = { it.id }) { post ->
            Card(
                onClick = {
                    editingPost = post
                    label = post.label
                    amountText = if (post.amount > 0) String.format(Locale.FRANCE, "%.2f", post.amount / 100.0).replace('.', ',') else ""
                    category = post.category
                    selectedDate = LocalDate.ofEpochDay(post.epochDay)
                    showDialog = true
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(post.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = LocalDate.ofEpochDay(post.epochDay).toString() + " · " + post.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.assignedMonth[post.id]?.let { assigned ->
                            Text(
                                text = stringResource(R.string.posts_assigned_month, assigned.format(state.currency)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (post.amount > 0) "\u2212" + post.amount.format(state.currency) else "\u2014",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = { viewModel.delete(post) }) { Text(stringResource(R.string.common_delete)) }
                    }
                }
            }
        }
        if (state.posts.isEmpty()) {
            item { EmptyState(stringResource(R.string.posts_empty)) }
        }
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

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false; editingPost = null },
            title = { Text(stringResource(if (editingPost != null) R.string.posts_edit else R.string.posts_add)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(stringResource(R.string.posts_label_hint)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text(stringResource(R.string.posts_amount_optional)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(stringResource(R.string.posts_category_hint)) },
                        singleLine = true,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null)
                        TextButton(onClick = { showDatePicker = true }) {
                            Text(if (selectedDate == LocalDate.now()) stringResource(R.string.add_today) else selectedDate.toString())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pid = profileId ?: return@TextButton
                    val amount = amountText.replace(',', '.').toDoubleOrNull()?.let { euros(it) } ?: 0L
                    if (label.isNotBlank()) {
                        val editing = editingPost
                        if (editing != null) {
                            viewModel.updatePost(
                                editing.copy(
                                    label = label.trim(),
                                    amount = amount.coerceAtLeast(0L),
                                    epochDay = selectedDate.toEpochDay(),
                                    category = category.trim().ifBlank { "divers" },
                                )
                            )
                        } else {
                            viewModel.addPost(pid, label.trim(), amount.coerceAtLeast(0L), selectedDate.toEpochDay(), category.trim())
                        }
                        editingPost = null
                        showDialog = false
                    }
                }) { Text(stringResource(if (editingPost != null) R.string.common_save else R.string.common_add)) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false; editingPost = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}
