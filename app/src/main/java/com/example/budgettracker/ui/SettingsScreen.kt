package com.example.budgettracker.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.budgettracker.data.Category
import java.util.Locale

private val LIMIT_INPUT_REGEX = Regex("^\\d*\\.?\\d{0,2}$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: BudgetViewModel,
    onBack: () -> Unit,
    showBackButton: Boolean = true
) {
    val dailyLimit by viewModel.dailyLimit.collectAsState()
    val categories by viewModel.categories.collectAsState()

    var limitInput by rememberSaveable { mutableStateOf("") }
    var hasInitialized by rememberSaveable { mutableStateOf(false) }

    var showCategoryDialog by rememberSaveable { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    LaunchedEffect(dailyLimit) {
        if (!hasInitialized) {
            limitInput = if (dailyLimit == 0.0) {
                ""
            } else if (dailyLimit % 1.0 == 0.0) {
                dailyLimit.toLong().toString()
            } else {
                dailyLimit.toString()
            }
            if (dailyLimit > 0.0) {
                hasInitialized = true
            }
        }
    }

    if (showCategoryDialog || editingCategory != null) {
        CategoryEditDialog(
            category = editingCategory,
            onDismiss = {
                showCategoryDialog = false
                editingCategory = null
            },
            onConfirm = { name, maxLimit ->
                val target = editingCategory
                if (target != null) {
                    viewModel.updateCategory(target.copy(name = name, maxLimit = maxLimit))
                } else {
                    viewModel.addCategory(name = name, maxLimit = maxLimit)
                }
                showCategoryDialog = false
                editingCategory = null
            }
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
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
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Text(
                    "Daily Spending Limit",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    "Set how much you want to spend per day. We'll track your expenses against this.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { input ->
                        if (LIMIT_INPUT_REGEX.matches(input)) {
                            hasInitialized = true
                            limitInput = input
                        }
                    },
                    label = { Text("Daily Limit (₹)") },
                    placeholder = { Text("e.g. 500") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val limit = limitInput.toDoubleOrNull() ?: 0.0
                        viewModel.updateDailyLimit(limit)
                        onBack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Save Daily Limit", style = MaterialTheme.typography.titleMedium)
                }

                Spacer(modifier = Modifier.height(32.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Category Limits",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Set a monthly maximum spending limit for each category.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalIconButton(onClick = { showCategoryDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add Category")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (categories.isEmpty()) {
                    Text(
                        "No categories yet. Tap + to add one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    categories.forEach { category ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 2.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        category.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val limitText = if (category.maxLimit > 0.0) {
                                        "Max Limit: ₹${String.format(Locale.getDefault(), "%,.0f", category.maxLimit)}"
                                    } else {
                                        "No limit set"
                                    }
                                    val allocatedText = if (category.allocatedAmount > 0.0) {
                                        " • Allocated: ₹${String.format(Locale.getDefault(), "%,.0f", category.allocatedAmount)}"
                                    } else ""
                                    Text(
                                        text = limitText + allocatedText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingCategory = category }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit ${category.name}")
                                }
                                IconButton(onClick = { viewModel.deleteCategory(category) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete ${category.name}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryEditDialog(
    category: Category? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, Double) -> Unit
) {
    var name by remember(category?.id) { mutableStateOf(category?.name ?: "") }
    var maxLimitInput by remember(category?.id) {
        mutableStateOf(
            category?.maxLimit?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (category != null) "Edit Category" else "Add Category") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showError && it.isNotBlank()) showError = false
                    },
                    label = { Text("Category Name") },
                    isError = showError && name.isBlank(),
                    supportingText = if (showError && name.isBlank()) {
                        { Text("Please enter a category name") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = maxLimitInput,
                    onValueChange = { input ->
                        if (LIMIT_INPUT_REGEX.matches(input)) {
                            maxLimitInput = input
                        }
                    },
                    label = { Text("Max Monthly Limit (₹)") },
                    placeholder = { Text("0 for no limit") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name.trim(), maxLimitInput.toDoubleOrNull() ?: 0.0)
                    } else {
                        showError = true
                    }
                }
            ) {
                Text(if (category != null) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
