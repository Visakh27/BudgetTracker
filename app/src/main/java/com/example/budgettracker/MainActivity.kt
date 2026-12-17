package com.example.budgettracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.budgettracker.ui.AddExpenseDialog
import com.example.budgettracker.ui.BudgetViewModel
import com.example.budgettracker.ui.BudgetViewModelFactory
import com.example.budgettracker.ui.HomeScreen
import com.example.budgettracker.ui.MonthlySummaryScreen
import com.example.budgettracker.ui.SettingsScreen
import com.example.budgettracker.ui.theme.BudgetTrackerTheme

enum class Screen {
    Home,
    Settings,
    MonthlySummary
}

class MainActivity : ComponentActivity() {
    private val viewModel: BudgetViewModel by viewModels {
        val app = application as BudgetTrackerApplication
        BudgetViewModelFactory(app.repository, app.geminiRepository)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BudgetTrackerTheme {
                var currentScreen by rememberSaveable { mutableStateOf(Screen.Home) }
                var showAddDialog by rememberSaveable { mutableStateOf(false) }

                BackHandler(enabled = currentScreen != Screen.Home) {
                    currentScreen = Screen.Home
                }

                LaunchedEffect(intent) {
                    if (intent?.getStringExtra("screen") == "summary") {
                        currentScreen = Screen.MonthlySummary
                        viewModel.generateSpendingOverview()
                    }
                }

                val adaptiveInfo = currentWindowAdaptiveInfo()
                val verticalHinge = adaptiveInfo.windowPosture.hingeList.firstOrNull {
                    it.isVertical && it.isSeparating
                }
                val hingeGap = with(LocalDensity.current) {
                    (verticalHinge?.bounds?.width?.toDp() ?: 0.dp).coerceAtLeast(16.dp)
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isExpandedWidth = maxWidth >= 600.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isExpandedWidth) {
                            NavigationRail(
                                header = {
                                    FloatingActionButton(
                                        onClick = { showAddDialog = true },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(top = 12.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add")
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                            ) {
                                NavigationRailItem(
                                    selected = currentScreen == Screen.Home,
                                    onClick = { currentScreen = Screen.Home },
                                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                                    label = { Text("Home") }
                                )
                                NavigationRailItem(
                                    selected = currentScreen == Screen.MonthlySummary,
                                    onClick = { currentScreen = Screen.MonthlySummary },
                                    icon = { Icon(Icons.Default.ShowChart, contentDescription = "Summary") },
                                    label = { Text("Summary") }
                                )
                                NavigationRailItem(
                                    selected = currentScreen == Screen.Settings,
                                    onClick = { currentScreen = Screen.Settings },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                    label = { Text("Settings") }
                                )
                            }
                        }

                        when (currentScreen) {
                            Screen.Home -> HomeScreen(
                                viewModel = viewModel,
                                onAddExpenseClick = { showAddDialog = true },
                                onSettingsClick = { currentScreen = Screen.Settings },
                                onMonthlySummaryClick = { currentScreen = Screen.MonthlySummary },
                                isTwoPane = isExpandedWidth,
                                paneGap = if (isExpandedWidth) hingeGap else 0.dp
                            )
                            Screen.Settings -> SettingsScreen(
                                viewModel = viewModel,
                                onBack = { currentScreen = Screen.Home },
                                showBackButton = !isExpandedWidth
                            )
                            Screen.MonthlySummary -> MonthlySummaryScreen(
                                viewModel = viewModel,
                                onBack = { currentScreen = Screen.Home },
                                isTwoPane = isExpandedWidth,
                                paneGap = if (isExpandedWidth) hingeGap else 0.dp,
                                showBackButton = !isExpandedWidth
                            )
                        }
                    }
                }

                val categories by viewModel.categories.collectAsState()
                val currentMonthCategorySpending by viewModel.currentMonthCategorySpending.collectAsState()
                val categoryLimitAlert by viewModel.categoryLimitAlert.collectAsState()

                if (showAddDialog) {
                    AddExpenseDialog(
                        categories = categories,
                        categorySpendingThisMonth = currentMonthCategorySpending,
                        onDismiss = { showAddDialog = false },
                        onConfirm = { title, amount, timestamp, isIncome, categoryId, incomeSplits ->
                            viewModel.addExpense(
                                title = title,
                                amount = amount,
                                timestamp = timestamp,
                                isIncome = isIncome,
                                categoryId = categoryId,
                                incomeSplits = incomeSplits
                            )
                            showAddDialog = false
                        }
                    )
                }

                categoryLimitAlert?.let { alert ->
                    val excess = alert.spent - alert.maxLimit
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissCategoryLimitAlert() },
                        title = { Text("Category Limit Exceeded") },
                        text = {
                            Text(
                                "You have spent ₹${String.format(Locale.getDefault(), "%,.0f", alert.spent)} in ${alert.categoryName}, " +
                                    "exceeding your ₹${String.format(Locale.getDefault(), "%,.0f", alert.maxLimit)} limit by " +
                                    "₹${String.format(Locale.getDefault(), "%,.0f", excess)}."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissCategoryLimitAlert() }) {
                                Text("OK")
                            }
                        }
                    )
                }
            }
        }
    }
}
