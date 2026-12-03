package com.merennevers.budget.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.merennevers.budget.R
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.feature.SessionViewModel
import com.merennevers.budget.feature.allocation.AllocationScreen
import com.merennevers.budget.feature.analysis.AnalysisScreen
import com.merennevers.budget.feature.analysis.StoryScreen
import com.merennevers.budget.feature.home.HomeScreen
import com.merennevers.budget.feature.lock.PinLockScreen
import com.merennevers.budget.feature.more.BudgetsScreen
import com.merennevers.budget.feature.more.ImportExportScreen
import com.merennevers.budget.feature.more.MoreScreen
import com.merennevers.budget.feature.more.SettingsScreen
import com.merennevers.budget.feature.more.TransactionsScreen
import com.merennevers.budget.feature.onboarding.OnboardingScreen
import com.merennevers.budget.feature.posts.ExpensePostsScreen
import com.merennevers.budget.feature.quickadd.QuickAddScreen
import com.merennevers.budget.feature.wealth.AccountDetailScreen
import com.merennevers.budget.feature.wealth.WealthScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(
    openQuickAddOnStart: Boolean = false,
    sessionViewModel: SessionViewModel = hiltViewModel(),
) {
    val deps = hiltViewModel<NavDependenciesViewModel>()
    val repo = deps.repo
    val prefs = deps.prefs
    val onboardingDone by sessionViewModel.onboardingDone.collectAsStateWithLifecycle()
    val locked by sessionViewModel.locked.collectAsStateWithLifecycle()
    val profileId by sessionViewModel.profileId.collectAsStateWithLifecycle()
    val profile by (if (profileId != null) repo.profile(profileId!!) else kotlinx.coroutines.flow.flowOf(null))
        .collectAsStateWithLifecycle(null)

    if (!onboardingDone) {
        OnboardingScreen(onDone = {})
        return
    }

    if (locked && profile?.pinHash != null) {
        PinLockScreen(onUnlock = {})
        return
    }

    val navController = rememberNavController()
    var showDeleteDialog by remember { mutableStateOf(false) }

    fun navigateToTab(route: String) {
        if (!navController.popBackStack(route, inclusive = false)) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(openQuickAddOnStart) {
        if (openQuickAddOnStart) {
            navController.navigate(Routes.QUICK_ADD)
        }
    }

    Scaffold(
        bottomBar = {
            BottomAppBar(
                actions = {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = { navigateToTab(Routes.HOME) },
                        icon = { Icon(Icons.Default.Home, contentDescription = stringResource(R.string.tab_home)) },
                        label = { Text(stringResource(R.string.tab_home)) },
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.ANALYSIS,
                        onClick = { navigateToTab(Routes.ANALYSIS) },
                        icon = { Icon(Icons.Default.Analytics, contentDescription = stringResource(R.string.tab_analysis)) },
                        label = { Text(stringResource(R.string.tab_analysis)) },
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.WEALTH,
                        onClick = { navigateToTab(Routes.WEALTH) },
                        icon = { Icon(Icons.Default.Savings, contentDescription = stringResource(R.string.tab_wealth)) },
                        label = { Text(stringResource(R.string.tab_wealth)) },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    NavigationBarItem(
                        selected = currentRoute == Routes.MORE,
                        onClick = { navigateToTab(Routes.MORE) },
                        icon = { Icon(Icons.Default.MoreHoriz, contentDescription = stringResource(R.string.tab_more)) },
                        label = { Text(stringResource(R.string.tab_more)) },
                    )
                },
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = { navController.navigate(Routes.QUICK_ADD) },
                        shape = CircleShape,
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.quick_add), modifier = Modifier.size(32.dp))
                    }
                },
            )
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenAllocation = { navController.navigate(Routes.ALLOCATION) },
                    onOpenWealth = { navController.navigate(Routes.WEALTH) },
                    onOpenTransactions = { navController.navigate(Routes.TRANSACTIONS) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                )
            }
            composable(Routes.ANALYSIS) {
                AnalysisScreen(onOpenStory = { navController.navigate(Routes.STORY) })
            }
            composable(Routes.MORE) {
                MoreScreen(
                    profileName = profile?.name ?: "",
                    onOpenWealth = { navController.navigate(Routes.WEALTH) },
                    onOpenBudgets = { navController.navigate(Routes.BUDGETS) },
                    onOpenTransactions = { navController.navigate(Routes.TRANSACTIONS) },
                    onOpenImportExport = { navController.navigate(Routes.IMPORT_EXPORT) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenLock = { navController.navigate(Routes.SETTINGS) },
                    onOpenExpensePosts = { navController.navigate(Routes.EXPENSE_POSTS) },
                    onDeleteProfile = { showDeleteDialog = true },
                )
            }
            dialog(Routes.QUICK_ADD) {
                QuickAddScreen(onClose = { navController.popBackStack() })
            }
            composable(Routes.ALLOCATION) {
                AllocationScreen(
                    onBack = { navController.popBackStack() },
                    onNewBudget = { navController.navigate(Routes.BUDGETS) },
                )
            }
            composable(Routes.WEALTH) {
                WealthScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAccount = { accountId -> navController.navigate(Routes.ACCOUNT_DETAIL.replace("{accountId}", accountId.toString())) },
                )
            }
            composable(Routes.ACCOUNT_DETAIL) {
                AccountDetailScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.EXPENSE_POSTS) {
                ExpensePostsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.BUDGETS) {
                BudgetsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.TRANSACTIONS) {
                TransactionsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.IMPORT_EXPORT) {
                ImportExportScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.STORY) {
                StoryScreen(onBack = { navController.popBackStack() })
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.more_delete_profile)) },
            text = { Text(stringResource(R.string.more_privacy)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    val pid = profileId
                    if (pid != null) {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            repo.deleteProfileCompletely(pid)
                            prefs.clearActiveProfile()
                            prefs.resetOnboarding()
                        }
                    }
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

@dagger.hilt.android.lifecycle.HiltViewModel
class NavDependenciesViewModel @javax.inject.Inject constructor(
    val repo: BudgetRepository,
    val prefs: AppPreferences,
) : androidx.lifecycle.ViewModel()
