package com.example.budgettracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.budgettracker.data.BudgetRepository
import com.example.budgettracker.data.Category
import com.example.budgettracker.data.Expense
import com.example.budgettracker.data.GeminiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class CategoryLimitAlert(
    val categoryName: String,
    val spent: Double,
    val maxLimit: Double
)

class BudgetViewModel(
    private val repository: BudgetRepository,
    private val geminiRepository: GeminiRepository
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureDefaultCategories()
        }
    }

    val dailyLimit: StateFlow<Double> = repository.dailyLimit.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val allExpenses: StateFlow<List<Expense>> = repository.getAllExpenses().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val categories: StateFlow<List<Category>> = repository.getAllCategories().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _currentDate = MutableStateFlow(Calendar.getInstance())
    val currentDate: StateFlow<Calendar> = _currentDate.asStateFlow()

    private val _selectedMonth = MutableStateFlow(Calendar.getInstance())
    val selectedMonth: StateFlow<Calendar> = _selectedMonth.asStateFlow()

    private val _categoryLimitAlert = MutableStateFlow<CategoryLimitAlert?>(null)
    val categoryLimitAlert: StateFlow<CategoryLimitAlert?> = _categoryLimitAlert.asStateFlow()

    fun dismissCategoryLimitAlert() {
        _categoryLimitAlert.value = null
    }

    fun refreshDate() {
        _currentDate.value = Calendar.getInstance()
    }

    fun selectPreviousMonth() {
        _selectedMonth.value = (_selectedMonth.value.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        clearAiOverview()
    }

    fun selectNextMonth() {
        if (!canSelectNextMonth.value) return
        _selectedMonth.value = (_selectedMonth.value.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }
        clearAiOverview()
    }

    val canSelectNextMonth: StateFlow<Boolean> = combine(_selectedMonth, _currentDate) { selected, current ->
        val selectedYm = selected.get(Calendar.YEAR) * 12 + selected.get(Calendar.MONTH)
        val currentYm = current.get(Calendar.YEAR) * 12 + current.get(Calendar.MONTH)
        selectedYm < currentYm
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val todayExpenses: StateFlow<List<Expense>> = combine(allExpenses, _currentDate) { expenses, date ->
        val startOfDay = (date.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfDay = (date.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        expenses.filter { it.timestamp in startOfDay..endOfDay }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val todayTotal: StateFlow<Double> = todayExpenses.map { expenses ->
        expenses.filter { !it.isIncome }.sumOf { it.amount }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val monthlyExpenses: StateFlow<List<Expense>> = combine(allExpenses, _currentDate) { expenses, date ->
        filterByMonth(expenses, date)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val monthlyTotal: StateFlow<Double> = monthlyExpenses.map { expenses ->
        expenses.filter { !it.isIncome }.sumOf { it.amount }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val monthlyIncome: StateFlow<Double> = monthlyExpenses.map { expenses ->
        expenses.filter { it.isIncome }.sumOf { it.amount }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val currentMonthCategorySpending: StateFlow<Map<Long, Double>> = monthlyExpenses.map { expenses ->
        aggregateSpendingByCategory(expenses)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyMap()
    )

    val selectedMonthExpenses: StateFlow<List<Expense>> = combine(allExpenses, _selectedMonth) { expenses, month ->
        filterByMonth(expenses, month)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val selectedMonthCategorySpending: StateFlow<Map<Long, Double>> = selectedMonthExpenses.map { expenses ->
        aggregateSpendingByCategory(expenses)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyMap()
    )

    /**
     * Net remaining money (income - expenses) from the month immediately preceding [selectedMonth].
     * Positive values are added to the selected month; negative values are deducted.
     */
    val selectedMonthCarryover: StateFlow<Double> = combine(allExpenses, _selectedMonth) { expenses, month ->
        calculatePreviousMonthCarryover(expenses, month)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    /**
     * Net remaining money (income - expenses) from the month immediately preceding the current month.
     */
    val currentMonthCarryover: StateFlow<Double> = combine(allExpenses, _currentDate) { expenses, current ->
        calculatePreviousMonthCarryover(expenses, current)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    fun calculatePreviousMonthCarryover(expenses: List<Expense>, month: Calendar): Double {
        val previousMonth = (month.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        val prevExpenses = filterByMonth(expenses, previousMonth)
        val income = prevExpenses.filter { it.isIncome }.sumOf { it.amount }
        val spent = prevExpenses.filter { !it.isIncome }.sumOf { it.amount }
        return income - spent
    }

    private fun aggregateSpendingByCategory(expenses: List<Expense>): Map<Long, Double> {
        return expenses
            .filter { !it.isIncome && it.categoryId != null }
            .groupBy { it.categoryId!! }
            .mapValues { (_, items) -> items.sumOf { it.amount } }
    }

    private fun filterByMonth(expenses: List<Expense>, calendar: Calendar): List<Expense> {
        val (startOfMonth, endOfMonth) = monthBounds(calendar)
        return expenses.filter { it.timestamp in startOfMonth until endOfMonth }
    }

    private fun monthBounds(calendar: Calendar): Pair<Long, Long> {
        val startCal = (calendar.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfMonth = startCal.timeInMillis
        startCal.add(Calendar.MONTH, 1)
        val endOfMonth = startCal.timeInMillis
        return startOfMonth to endOfMonth
    }

    fun addExpense(
        title: String,
        amount: Double,
        timestamp: Long,
        isIncome: Boolean = false,
        categoryId: Long? = null,
        incomeSplits: Map<Long, Double> = emptyMap()
    ) {
        refreshDate()
        viewModelScope.launch {
            val expense = Expense(
                title = title,
                amount = amount,
                timestamp = timestamp,
                isIncome = isIncome,
                categoryId = if (isIncome) null else categoryId
            )
            if (isIncome && incomeSplits.isNotEmpty()) {
                repository.addIncomeWithSplits(expense, incomeSplits)
            } else {
                repository.insertExpense(expense)
            }
            if (!isIncome && categoryId != null) {
                checkCategoryLimitExceeded(
                    categoryId = categoryId,
                    timestamp = timestamp,
                    addedAmount = amount,
                    excludingExpenseId = null
                )
            }
        }
    }

    fun updateExpense(expense: Expense) {
        refreshDate()
        viewModelScope.launch {
            repository.updateExpense(expense)
            if (!expense.isIncome && expense.categoryId != null) {
                checkCategoryLimitExceeded(
                    categoryId = expense.categoryId,
                    timestamp = expense.timestamp,
                    addedAmount = expense.amount,
                    excludingExpenseId = expense.id
                )
            }
        }
    }

    private suspend fun checkCategoryLimitExceeded(
        categoryId: Long,
        timestamp: Long,
        addedAmount: Double,
        excludingExpenseId: Long?
    ) {
        val category = categories.value.firstOrNull { it.id == categoryId }
            ?: repository.getCategoryById(categoryId)
            ?: return
        if (category.maxLimit <= 0.0) return

        val expenseMonth = Calendar.getInstance().apply { timeInMillis = timestamp }
        val monthExpenses = filterByMonth(allExpenses.value, expenseMonth)
        val existingSpent = monthExpenses
            .filter { !it.isIncome && it.categoryId == categoryId && it.id != excludingExpenseId }
            .sumOf { it.amount }
        val newTotal = existingSpent + addedAmount
        if (newTotal > category.maxLimit) {
            _categoryLimitAlert.value = CategoryLimitAlert(
                categoryName = category.name,
                spent = newTotal,
                maxLimit = category.maxLimit
            )
        }
    }

    fun addCategory(name: String, maxLimit: Double) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.insertCategory(Category(name = trimmed, maxLimit = maxLimit))
        }
    }

    fun updateCategory(category: Category) {
        viewModelScope.launch {
            repository.updateCategory(category)
        }
    }

    fun deleteCategory(category: Category) {
        viewModelScope.launch {
            repository.deleteCategory(category)
        }
    }

    fun isToday(timestamp: Long): Boolean {
        val today = _currentDate.value
        val expenseDate = Calendar.getInstance().apply { timeInMillis = timestamp }
        return today.get(Calendar.YEAR) == expenseDate.get(Calendar.YEAR) &&
            today.get(Calendar.DAY_OF_YEAR) == expenseDate.get(Calendar.DAY_OF_YEAR)
    }

    fun updateDailyLimit(limit: Double) {
        viewModelScope.launch {
            repository.saveDailyLimit(limit)
        }
    }

    fun deleteExpense(expense: Expense) {
        refreshDate()
        viewModelScope.launch {
            repository.deleteExpense(expense)
        }
    }

    private val _aiOverview = MutableStateFlow<String?>(null)
    val aiOverview: StateFlow<String?> = _aiOverview.asStateFlow()

    private val _isGeneratingOverview = MutableStateFlow(false)
    val isGeneratingOverview: StateFlow<Boolean> = _isGeneratingOverview.asStateFlow()

    fun clearAiOverview() {
        _aiOverview.value = null
    }

    fun generateSpendingOverview(
        expenses: List<Expense>? = null,
        carryover: Double? = null
    ) {
        viewModelScope.launch {
            _isGeneratingOverview.value = true
            val targetExpenses = expenses ?: selectedMonthExpenses.value
            val targetCarryover = carryover ?: selectedMonthCarryover.value
            _aiOverview.value = geminiRepository.getSpendingOverview(targetExpenses, targetCarryover)
            _isGeneratingOverview.value = false
        }
    }
}

class BudgetViewModelFactory(
    private val repository: BudgetRepository,
    private val geminiRepository: GeminiRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BudgetViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BudgetViewModel(repository, geminiRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
