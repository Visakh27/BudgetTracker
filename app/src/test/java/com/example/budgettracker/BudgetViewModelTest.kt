package com.example.budgettracker

import com.example.budgettracker.data.BudgetRepository
import com.example.budgettracker.data.Category
import com.example.budgettracker.data.Expense
import com.example.budgettracker.data.GeminiRepository
import com.example.budgettracker.ui.BudgetViewModel
import com.example.budgettracker.ui.localMillisToUtcDateMillis
import com.example.budgettracker.ui.mergeUtcDateWithLocalTime
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var expensesFlow: MutableStateFlow<List<Expense>>
    private lateinit var categoriesFlow: MutableStateFlow<List<Category>>
    private lateinit var dailyLimitFlow: MutableStateFlow<Double>
    private lateinit var repository: BudgetRepository
    private lateinit var geminiRepository: GeminiRepository
    private lateinit var viewModel: BudgetViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        expensesFlow = MutableStateFlow(emptyList())
        categoriesFlow = MutableStateFlow(
            listOf(
                Category(id = 1L, name = "Food", maxLimit = 500.0),
                Category(id = 2L, name = "Transport", maxLimit = 300.0)
            )
        )
        dailyLimitFlow = MutableStateFlow(500.0)
        repository = mockk(relaxed = true) {
            every { getAllExpenses() } returns expensesFlow
            every { getAllCategories() } returns categoriesFlow
            every { dailyLimit } returns dailyLimitFlow
        }
        geminiRepository = mockk(relaxed = true)
        viewModel = BudgetViewModel(repository, geminiRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun timestampFor(monthsOffset: Int, dayOfMonth: Int = 10): Long {
        return Calendar.getInstance().apply {
            add(Calendar.MONTH, monthsOffset)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `todayTotal sums only today's expenses and excludes income`() = runTest {
        val now = System.currentTimeMillis()
        val lastMonth = timestampFor(-1)

        expensesFlow.value = listOf(
            Expense(id = 1, title = "Coffee", amount = 150.0, isIncome = false, timestamp = now),
            Expense(id = 2, title = "Lunch", amount = 250.0, isIncome = false, timestamp = now),
            Expense(id = 3, title = "Bonus", amount = 1000.0, isIncome = true, timestamp = now),
            Expense(id = 4, title = "Old Expense", amount = 500.0, isIncome = false, timestamp = lastMonth)
        )

        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.todayTotal.collect {} }
        assertEquals(400.0, viewModel.todayTotal.value, 0.001)
        job.cancel()
    }

    @Test
    fun `positive last month remaining money is carried over to current month`() = runTest {
        val lastMonth = timestampFor(-1)
        val currentMonth = System.currentTimeMillis()

        expensesFlow.value = listOf(
            Expense(id = 1, title = "Last Month Salary", amount = 5000.0, isIncome = true, timestamp = lastMonth),
            Expense(id = 2, title = "Last Month Rent", amount = 3200.0, isIncome = false, timestamp = lastMonth),
            Expense(id = 3, title = "Current Expense", amount = 200.0, isIncome = false, timestamp = currentMonth)
        )

        val carryoverJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.selectedMonthCarryover.collect {} }
        assertEquals(1800.0, viewModel.selectedMonthCarryover.value, 0.001)
        carryoverJob.cancel()
    }

    @Test
    fun `negative last month remaining money is deducted from current month`() = runTest {
        val lastMonth = timestampFor(-1)

        expensesFlow.value = listOf(
            Expense(id = 1, title = "Last Month Income", amount = 1000.0, isIncome = true, timestamp = lastMonth),
            Expense(id = 2, title = "Last Month Expense", amount = 1450.0, isIncome = false, timestamp = lastMonth)
        )

        val carryoverJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.selectedMonthCarryover.collect {} }
        assertEquals(-450.0, viewModel.selectedMonthCarryover.value, 0.001)
        carryoverJob.cancel()
    }

    @Test
    fun `month navigation updates selectedMonth and prevents navigating to future months`() = runTest {
        val navJob = launch { viewModel.canSelectNextMonth.collect {} }
        assertFalse(viewModel.canSelectNextMonth.value)

        viewModel.selectPreviousMonth()
        assertTrue(viewModel.canSelectNextMonth.first())

        viewModel.selectNextMonth()
        assertFalse(viewModel.canSelectNextMonth.value)
        navJob.cancel()
    }

    @Test
    fun `isToday returns true for today and false for yesterday`() {
        val now = System.currentTimeMillis()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis

        assertTrue(viewModel.isToday(now))
        assertFalse(viewModel.isToday(yesterday))
    }

    @Test
    fun `date picker utc conversion preserves local calendar date and time of day`() {
        val original = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 15, 14, 35, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val utcMidnight = localMillisToUtcDateMillis(original)
        val roundTripped = mergeUtcDateWithLocalTime(utcMidnight, original)

        val resultCal = Calendar.getInstance().apply { timeInMillis = roundTripped }
        assertEquals(2026, resultCal.get(Calendar.YEAR))
        assertEquals(Calendar.NOVEMBER, resultCal.get(Calendar.MONTH))
        assertEquals(15, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(14, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(35, resultCal.get(Calendar.MINUTE))
    }

    @Test
    fun `adding income with splits delegates to addIncomeWithSplits`() = runTest {
        val now = System.currentTimeMillis()
        val splits = mapOf(1L to 2000.0, 2L to 1000.0)

        viewModel.addExpense(
            title = "Salary",
            amount = 5000.0,
            timestamp = now,
            isIncome = true,
            incomeSplits = splits
        )

        coVerify {
            repository.addIncomeWithSplits(
                match { it.title == "Salary" && it.amount == 5000.0 && it.isIncome },
                splits
            )
        }
    }

    @Test
    fun `exceeding category maxLimit triggers categoryLimitAlert and dismiss clears it`() = runTest {
        val now = System.currentTimeMillis()
        val catJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.categories.collect {} }
        val expJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.allExpenses.collect {} }

        expensesFlow.value = listOf(
            Expense(id = 1, title = "Groceries", amount = 400.0, isIncome = false, timestamp = now, categoryId = 1L)
        )

        viewModel.addExpense(
            title = "Dinner",
            amount = 200.0,
            timestamp = now,
            isIncome = false,
            categoryId = 1L
        )

        val alert = viewModel.categoryLimitAlert.value
        assertEquals("Food", alert?.categoryName)
        assertEquals(600.0, alert?.spent ?: 0.0, 0.001)
        assertEquals(500.0, alert?.maxLimit ?: 0.0, 0.001)

        viewModel.dismissCategoryLimitAlert()
        assertEquals(null, viewModel.categoryLimitAlert.value)

        catJob.cancel()
        expJob.cancel()
    }
}
