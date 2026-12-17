package com.example.budgettracker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.budgettracker.data.Category
import com.example.budgettracker.data.Expense
import com.example.budgettracker.ui.theme.ExpenseColor
import com.example.budgettracker.ui.theme.IncomeColor
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.floor

private val DECIMAL_INPUT_REGEX = Regex("^\\d*\\.?\\d{0,2}$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseDialog(
    expense: Expense? = null,
    categories: List<Category> = emptyList(),
    categorySpendingThisMonth: Map<Long, Double> = emptyMap(),
    onDismiss: () -> Unit,
    onConfirm: (String, Double, Long, Boolean, Long?, Map<Long, Double>) -> Unit
) {
    var title by rememberSaveable(expense?.id) { mutableStateOf(expense?.title ?: "") }
    var amount by rememberSaveable(expense?.id) {
        mutableStateOf(
            expense?.amount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var timestamp by rememberSaveable(expense?.id) { mutableLongStateOf(expense?.timestamp ?: System.currentTimeMillis()) }
    var isIncome by rememberSaveable(expense?.id) { mutableStateOf(expense?.isIncome ?: false) }
    var selectedCategoryId by rememberSaveable(expense?.id) {
        mutableStateOf(expense?.categoryId ?: categories.firstOrNull()?.id)
    }
    var splitInputs by remember(expense?.id) { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showValidationError by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(categories) {
        if (selectedCategoryId == null && categories.isNotEmpty()) {
            selectedCategoryId = categories.first().id
        }
    }

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = localMillisToUtcDateMillis(timestamp)
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utcDateMillis ->
                        timestamp = mergeUtcDateWithLocalTime(utcDateMillis, timestamp)
                    }
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val sdf = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val amountDouble = amount.toDoubleOrNull() ?: 0.0
    val parsedSplits = splitInputs.mapValues { it.value.toDoubleOrNull() ?: 0.0 }.filterValues { it > 0.0 }
    val totalSplit = parsedSplits.values.sum()
    val isSplitExceedingIncome = isIncome && expense == null && totalSplit > amountDouble + 0.001

    val isTitleInvalid = showValidationError && title.isBlank()
    val isAmountInvalid = showValidationError && amountDouble <= 0.0

    val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId }
    val existingCategorySpent = if (selectedCategory != null) {
        val raw = categorySpendingThisMonth[selectedCategory.id] ?: 0.0
        if (expense != null && !expense.isIncome && expense.categoryId == selectedCategory.id) {
            (raw - expense.amount).coerceAtLeast(0.0)
        } else {
            raw
        }
    } else 0.0
    val willExceedCategoryLimit = !isIncome &&
        selectedCategory != null &&
        selectedCategory.maxLimit > 0.0 &&
        amountDouble > 0.0 &&
        (existingCategorySpent + amountDouble) > selectedCategory.maxLimit

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (expense != null) "Edit ${if (isIncome) "Income" else "Expense"}"
                else if (isIncome) "Add Income" else "Add Expense"
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilterChip(
                        selected = !isIncome,
                        onClick = { isIncome = false },
                        label = { Text("Expense") }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilterChip(
                        selected = isIncome,
                        onClick = { isIncome = true },
                        label = { Text("Income") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (showValidationError && it.isNotBlank()) showValidationError = false
                    },
                    label = { Text("Title (e.g. Salary, Rent)") },
                    isError = isTitleInvalid,
                    supportingText = if (isTitleInvalid) {
                        { Text("Please enter a title") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { input ->
                        if (DECIMAL_INPUT_REGEX.matches(input)) {
                            amount = input
                            if (showValidationError && (input.toDoubleOrNull() ?: 0.0) > 0.0) {
                                showValidationError = false
                            }
                        }
                    },
                    label = { Text("Amount (₹)") },
                    isError = isAmountInvalid,
                    supportingText = if (isAmountInvalid) {
                        { Text("Enter an amount greater than 0") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isIncome && categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Category", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { category ->
                            FilterChip(
                                selected = selectedCategoryId == category.id,
                                onClick = { selectedCategoryId = category.id },
                                label = { Text(category.name) }
                            )
                        }
                    }
                    if (willExceedCategoryLimit && selectedCategory != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Warning: Exceeds ${selectedCategory.name} limit of ₹${String.format(Locale.getDefault(), "%,.0f", selectedCategory.maxLimit)}!",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExpenseColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (isIncome && expense == null && categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Split Income by Category",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (amountDouble > 0.0) {
                            TextButton(
                                onClick = {
                                    val share = floor((amountDouble / categories.size) * 100.0) / 100.0
                                    val formatted = if (share % 1.0 == 0.0) share.toLong().toString() else share.toString()
                                    splitInputs = categories.associate { it.id to formatted }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Split Equally", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    val remainingToSplit = amountDouble - totalSplit
                    Text(
                        text = if (isSplitExceedingIncome) {
                            "Split exceeds income by ₹${String.format(Locale.getDefault(), "%,.2f", -remainingToSplit)}"
                        } else {
                            "Remaining unallocated: ₹${String.format(Locale.getDefault(), "%,.2f", remainingToSplit.coerceAtLeast(0.0))}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSplitExceedingIncome) ExpenseColor else IncomeColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    categories.forEach { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = splitInputs[category.id] ?: "",
                                onValueChange = { input ->
                                    if (DECIMAL_INPUT_REGEX.matches(input)) {
                                        splitInputs = splitInputs + (category.id to input)
                                    }
                                },
                                placeholder = { Text("0") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Date: ${sdf.format(Date(timestamp))}", style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Select Date")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && amountDouble > 0 && !isSplitExceedingIncome) {
                        onConfirm(
                            title.trim(),
                            amountDouble,
                            timestamp,
                            isIncome,
                            if (isIncome) null else selectedCategoryId,
                            if (isIncome && expense == null) parsedSplits else emptyMap()
                        )
                    } else {
                        showValidationError = true
                    }
                }
            ) {
                Text(if (expense != null) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Converts a local timestamp to UTC midnight of the same calendar date,
 * matching Material 3 DatePicker's UTC-based date representation.
 */
internal fun localMillisToUtcDateMillis(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH)
        )
    }
    return utcCal.timeInMillis
}

/**
 * Merges a UTC date picked from DatePicker with the local time-of-day from [baseLocalMillis].
 */
internal fun mergeUtcDateWithLocalTime(utcDateMillis: Long, baseLocalMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcDateMillis
    }
    return Calendar.getInstance().apply {
        timeInMillis = baseLocalMillis
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}
