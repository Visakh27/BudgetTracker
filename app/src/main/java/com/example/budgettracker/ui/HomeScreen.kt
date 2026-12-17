package com.example.budgettracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.budgettracker.data.Expense
import com.example.budgettracker.ui.theme.ExpenseColor
import com.example.budgettracker.ui.theme.IncomeColor
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: BudgetViewModel,
    onAddExpenseClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onMonthlySummaryClick: () -> Unit,
    isTwoPane: Boolean = false,
    paneGap: Dp = 0.dp
) {
    val dailyLimit by viewModel.dailyLimit.collectAsState()
    val todayTotal by viewModel.todayTotal.collectAsState()
    val todayExpenses by viewModel.todayExpenses.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val categorySpending by viewModel.currentMonthCategorySpending.collectAsState()
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }

    var editingExpense by remember { mutableStateOf<Expense?>(null) }

    if (editingExpense != null) {
        AddExpenseDialog(
            expense = editingExpense,
            categories = categories,
            categorySpendingThisMonth = categorySpending,
            onDismiss = { editingExpense = null },
            onConfirm = { title, amount, timestamp, isIncome, categoryId, _ ->
                viewModel.updateExpense(
                    editingExpense!!.copy(
                        title = title,
                        amount = amount,
                        timestamp = timestamp,
                        isIncome = isIncome,
                        categoryId = categoryId
                    )
                )
                editingExpense = null
            }
        )
    }

    val remaining = dailyLimit - todayTotal
    val isOverspent = dailyLimit > 0 && todayTotal > dailyLimit

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "My Budget",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    if (!isTwoPane) {
                        IconButton(onClick = onMonthlySummaryClick) {
                            Icon(Icons.Default.ShowChart, contentDescription = "Summary", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onSettingsClick) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        floatingActionButton = {
            if (!isTwoPane) {
                LargeFloatingActionButton(
                    onClick = onAddExpenseClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add", modifier = Modifier.size(36.dp))
                }
            }
        }
    ) { padding ->
        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BalanceSummaryCard(
                        remaining = remaining,
                        dailyLimit = dailyLimit,
                        todayTotal = todayTotal
                    )
                    if (isOverspent) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OverspentBadge()
                    }
                }

                Spacer(modifier = Modifier.width(paneGap))

                Column(modifier = Modifier.weight(1.2f).fillMaxHeight()) {
                    RecentActivityHeader(showOverspentBadge = false)
                    Spacer(modifier = Modifier.height(12.dp))
                    TodayExpensesList(
                        todayExpenses = todayExpenses,
                        categoryNames = categoryNames,
                        onEdit = { editingExpense = it },
                        onDelete = { viewModel.deleteExpense(it) },
                        isToday = { viewModel.isToday(it) },
                        bottomPadding = 24.dp
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                BalanceSummaryCard(
                    remaining = remaining,
                    dailyLimit = dailyLimit,
                    todayTotal = todayTotal
                )
                Spacer(modifier = Modifier.height(32.dp))
                RecentActivityHeader(showOverspentBadge = isOverspent)
                Spacer(modifier = Modifier.height(16.dp))
                TodayExpensesList(
                    todayExpenses = todayExpenses,
                    categoryNames = categoryNames,
                    onEdit = { editingExpense = it },
                    onDelete = { viewModel.deleteExpense(it) },
                    isToday = { viewModel.isToday(it) },
                    bottomPadding = 80.dp
                )
            }
        }
    }
}

@Composable
private fun BalanceSummaryCard(
    remaining: Double,
    dailyLimit: Double,
    todayTotal: Double
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                    )
                )
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.Start
            ) {
                Text("Remaining Balance", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
                Text(
                    "₹${String.format(Locale.getDefault(), "%,.2f", remaining)}",
                    color = Color.White,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black)
                )

                Spacer(modifier = Modifier.weight(1f))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Daily Limit", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        Text("₹${String.format(Locale.getDefault(), "%,.0f", dailyLimit)}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Today's Spend", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        Text("₹${String.format(Locale.getDefault(), "%,.0f", todayTotal)}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentActivityHeader(showOverspentBadge: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Recent Activity", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        Spacer(modifier = Modifier.weight(1f))
        if (showOverspentBadge) {
            OverspentBadge()
        }
    }
}

@Composable
private fun OverspentBadge() {
    Surface(
        color = ExpenseColor.copy(alpha = 0.1f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            "Overspent!",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = ExpenseColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TodayExpensesList(
    todayExpenses: List<Expense>,
    categoryNames: Map<Long, String>,
    onEdit: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    isToday: (Long) -> Boolean,
    bottomPadding: Dp
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        if (todayExpenses.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillParentMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No transactions today", color = Color.Gray, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(todayExpenses, key = { it.id }) { expense ->
                ExpenseItem(
                    expense = expense,
                    categoryName = expense.categoryId?.let { categoryNames[it] },
                    onEdit = { onEdit(expense) },
                    onDelete = { onDelete(expense) },
                    isEditable = isToday(expense.timestamp)
                )
            }
        }
    }
}

@Composable
fun ExpenseItem(
    expense: Expense,
    categoryName: String? = null,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    isEditable: Boolean = false
) {
    val sdf = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val timeString = sdf.format(Date(expense.timestamp))
    val color = if (expense.isIncome) IncomeColor else MaterialTheme.colorScheme.onSurface
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (expense.isIncome) IncomeColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (expense.isIncome) "↓" else "↑",
                    color = if (expense.isIncome) IncomeColor else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(expense.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                val subtitle = if (!categoryName.isNullOrBlank()) "$timeString • $categoryName" else timeString
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }

            Text(
                text = "${if (expense.isIncome) "+" else "-"} ₹${String.format(Locale.getDefault(), "%,.0f", expense.amount)}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = color
            )

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (isEditable) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            onClick = {
                                showMenu = false
                                onEdit()
                            },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            showMenu = false
                            onDelete()
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                    )
                }
            }
        }
    }
}
