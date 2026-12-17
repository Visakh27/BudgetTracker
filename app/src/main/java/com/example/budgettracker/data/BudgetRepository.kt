package com.example.budgettracker.data

import kotlinx.coroutines.flow.Flow

class BudgetRepository(
    private val expenseDao: ExpenseDao,
    private val categoryDao: CategoryDao,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    fun getAllExpenses(): Flow<List<Expense>> = expenseDao.getAllExpenses()

    fun getExpensesBetween(start: Long, end: Long): Flow<List<Expense>> =
        expenseDao.getExpensesBetween(start, end)

    suspend fun insertExpense(expense: Expense) = expenseDao.insert(expense)

    suspend fun updateExpense(expense: Expense) = expenseDao.update(expense)

    suspend fun deleteExpense(expense: Expense) = expenseDao.delete(expense)

    fun getAllCategories(): Flow<List<Category>> = categoryDao.getAllCategories()

    suspend fun insertCategory(category: Category): Long = categoryDao.insert(category)

    suspend fun updateCategory(category: Category) = categoryDao.update(category)

    suspend fun deleteCategory(category: Category) = categoryDao.delete(category)

    suspend fun getCategoryById(id: Long): Category? = categoryDao.getCategoryById(id)

    suspend fun addIncomeWithSplits(expense: Expense, splits: Map<Long, Double>) {
        expenseDao.insert(expense)
        splits.forEach { (categoryId, amount) ->
            if (amount > 0) {
                categoryDao.addAllocatedAmount(categoryId, amount)
            }
        }
    }

    suspend fun ensureDefaultCategories() {
        if (categoryDao.getCategoryCount() == 0) {
            listOf("Food", "Transport", "Bills", "Shopping", "Other").forEach { name ->
                categoryDao.insert(Category(name = name))
            }
        }
    }

    val dailyLimit: Flow<Double> = userPreferencesRepository.dailyLimit

    suspend fun saveDailyLimit(limit: Double) = userPreferencesRepository.saveDailyLimit(limit)
}
