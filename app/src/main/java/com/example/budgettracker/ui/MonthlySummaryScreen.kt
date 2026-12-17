package com.example.budgettracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.budgettracker.data.Category
import com.example.budgettracker.data.Expense
import com.example.budgettracker.ui.theme.ExpenseColor
import com.example.budgettracker.ui.theme.IncomeColor
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlySummaryScreen(
    viewModel: BudgetViewModel,
    onBack: () -> Unit,
    isTwoPane: Boolean = false,
    paneGap: Dp = 0.dp,
    showBackButton: Boolean = true
) {
    val selectedMonth by viewModel.selectedMonth.collectAsState()
    val monthlyExpenses by viewModel.selectedMonthExpenses.collectAsState()
    val carryover by viewModel.selectedMonthCarryover.collectAsState()
    val canSelectNextMonth by viewModel.canSelectNextMonth.collectAsState()
    val dailyLimit by viewModel.dailyLimit.collectAsState()
    val currentDate by viewModel.currentDate.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val categorySpending by viewModel.selectedMonthCategorySpending.collectAsState()
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }

    val monthlyTotal = monthlyExpenses.filter { !it.isIncome }.sumOf { it.amount }
    val monthlyIncome = monthlyExpenses.filter { it.isIncome }.sumOf { it.amount }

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

    val daysInMonth = if (selectedMonth.get(Calendar.MONTH) == currentDate.get(Calendar.MONTH) &&
        selectedMonth.get(Calendar.YEAR) == currentDate.get(Calendar.YEAR)
    ) {
        currentDate.get(Calendar.DAY_OF_MONTH)
    } else {
        selectedMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val expectedLimitSoFar = dailyLimit * daysInMonth

    // Add positive remaining money or deduct negative remaining money from the previous month
    val savings = monthlyIncome - monthlyTotal + carryover
    val overspentAmount = if (dailyLimit > 0 && monthlyTotal > expectedLimitSoFar) {
        monthlyTotal - expectedLimitSoFar
    } else {
        0.0
    }

    val monthFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val dayFormat = remember { SimpleDateFormat("MMMM dd", Locale.getDefault()) }
    val monthName = monthFormat.format(selectedMonth.time)

    val aiOverview by viewModel.aiOverview.collectAsState()
    val isGenerating by viewModel.isGeneratingOverview.collectAsState()

    val groupedExpenses = remember(monthlyExpenses) {
        monthlyExpenses.groupBy { dayFormat.format(Date(it.timestamp)) }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.selectPreviousMonth() }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month")
                        }
                        Text(
                            monthName,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(
                            onClick = { viewModel.selectNextMonth() },
                            enabled = canSelectNextMonth
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next Month")
                        }
                    }
                },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    MonthlySummaryCard(
                        savings = savings,
                        carryover = carryover,
                        monthlyIncome = monthlyIncome,
                        monthlyTotal = monthlyTotal
                    )
                    if (categories.isNotEmpty()) {
                        CategoryBudgetsCard(
                            categories = categories,
                            categorySpending = categorySpending
                        )
                    }
                    AiInsightSection(
                        aiOverview = aiOverview,
                        isGenerating = isGenerating,
                        onGenerateClick = { viewModel.generateSpendingOverview(monthlyExpenses, carryover) }
                    )
                    if (overspentAmount > 0) {
                        MonthlyOverspentBanner(overspentAmount = overspentAmount)
                    }
                }

                Spacer(modifier = Modifier.width(paneGap))

                LazyColumn(
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    transactionHistoryItems(
                        monthlyExpenses = monthlyExpenses,
                        groupedExpenses = groupedExpenses,
                        categoryNames = categoryNames,
                        onEdit = { editingExpense = it },
                        onDelete = { viewModel.deleteExpense(it) },
                        isToday = { viewModel.isToday(it) }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)
            ) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    MonthlySummaryCard(
                        savings = savings,
                        carryover = carryover,
                        monthlyIncome = monthlyIncome,
                        monthlyTotal = monthlyTotal
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (categories.isNotEmpty()) {
                    item {
                        CategoryBudgetsCard(
                            categories = categories,
                            categorySpending = categorySpending
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                item {
                    AiInsightSection(
                        aiOverview = aiOverview,
                        isGenerating = isGenerating,
                        onGenerateClick = { viewModel.generateSpendingOverview(monthlyExpenses, carryover) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (overspentAmount > 0) {
                    item {
                        MonthlyOverspentBanner(overspentAmount = overspentAmount)
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                transactionHistoryItems(
                    monthlyExpenses = monthlyExpenses,
                    groupedExpenses = groupedExpenses,
                    categoryNames = categoryNames,
                    onEdit = { editingExpense = it },
                    onDelete = { viewModel.deleteExpense(it) },
                    isToday = { viewModel.isToday(it) }
                )
            }
        }
    }
}

@Composable
private fun CategoryBudgetsCard(
    categories: List<Category>,
    categorySpending: Map<Long, Double>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Category Budgets",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            categories.forEach { category ->
                val spent = categorySpending[category.id] ?: 0.0
                val isExceeded = category.maxLimit > 0.0 && spent > category.maxLimit

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isExceeded) {
                            Surface(
                                color = ExpenseColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Limit Exceeded!",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    color = ExpenseColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (category.maxLimit > 0.0) {
                        val progress = (spent / category.maxLimit).toFloat().coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = if (isExceeded) ExpenseColor else MaterialTheme.colorScheme.primary
                        )
                    }

                    val limitText = if (category.maxLimit > 0.0) {
                        " / Max ₹${String.format(Locale.getDefault(), "%,.0f", category.maxLimit)}"
                    } else {
                        " (No max limit)"
                    }
                    val allocatedText = if (category.allocatedAmount > 0.0) {
                        " • Allocated ₹${String.format(Locale.getDefault(), "%,.0f", category.allocatedAmount)}"
                    } else ""
                    Text(
                        text = "Spent ₹${String.format(Locale.getDefault(), "%,.0f", spent)}$limitText$allocatedText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isExceeded) ExpenseColor else Color.Gray
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlySummaryCard(
    savings: Double,
    carryover: Double,
    monthlyIncome: Double,
    monthlyTotal: Double
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Total Savings", style = MaterialTheme.typography.labelLarge, color = Color.Gray)
            Text(
                "₹${String.format(Locale.getDefault(), "%,.2f", savings)}",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                color = if (savings >= 0) IncomeColor else ExpenseColor
            )

            if (carryover != 0.0) {
                Spacer(modifier = Modifier.height(6.dp))
                val carryoverSign = if (carryover >= 0) "+" else "-"
                val carryoverColor = if (carryover >= 0) IncomeColor else ExpenseColor
                Text(
                    text = "Includes last month carryover: $carryoverSign₹${String.format(Locale.getDefault(), "%,.0f", abs(carryover))}",
                    style = MaterialTheme.typography.labelMedium,
                    color = carryoverColor,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SummaryStat(label = "Income", value = monthlyIncome, color = IncomeColor)
                VerticalDivider(modifier = Modifier.height(40.dp))
                SummaryStat(label = "Expenses", value = monthlyTotal, color = ExpenseColor)
            }
        }
    }
}

@Composable
private fun AiInsightSection(
    aiOverview: String?,
    isGenerating: Boolean,
    onGenerateClick: () -> Unit
) {
    if (aiOverview != null || isGenerating) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Gemini Insight",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.CenterHorizontally),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = aiOverview ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        Button(
            onClick = onGenerateClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Get AI Spending Insight")
        }
    }
}

@Composable
private fun MonthlyOverspentBanner(overspentAmount: Double) {
    Surface(
        color = ExpenseColor.copy(alpha = 0.1f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("⚠️", modifier = Modifier.padding(end = 8.dp))
            Text(
                "You've exceeded your daily limit budget by ₹${String.format(Locale.getDefault(), "%,.0f", overspentAmount)} this month.",
                style = MaterialTheme.typography.bodyMedium,
                color = ExpenseColor
            )
        }
    }
}

private fun LazyListScope.transactionHistoryItems(
    monthlyExpenses: List<Expense>,
    groupedExpenses: Map<String, List<Expense>>,
    categoryNames: Map<Long, String>,
    onEdit: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    isToday: (Long) -> Boolean
) {
    item {
        Text("Transaction History", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (monthlyExpenses.isEmpty()) {
        item {
            Box(modifier = Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                Text("No transactions for this month", color = Color.Gray)
            }
        }
    } else {
        groupedExpenses.forEach { (date, expenses) ->
            item(key = "header_$date") {
                Text(
                    text = date.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                    color = Color.Gray
                )
            }
            items(expenses, key = { it.id }) { expense ->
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
fun SummaryStat(label: String, value: Double, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        Text(
            "₹${String.format(Locale.getDefault(), "%,.0f", value)}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}
