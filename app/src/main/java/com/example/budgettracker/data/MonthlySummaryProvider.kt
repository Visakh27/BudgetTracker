package com.example.budgettracker.data

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.util.Calendar

class MonthlySummaryProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.example.budgettracker.provider"
        private const val CODE_MONTHLY_EXPENSES = 1
        private const val CODE_EXPENSES = 2
        private const val CODE_EXPENSE_ID = 3
        private const val CODE_CATEGORIES = 4

        private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "monthly_expenses", CODE_MONTHLY_EXPENSES)
            addURI(AUTHORITY, "expenses", CODE_EXPENSES)
            addURI(AUTHORITY, "expenses/#", CODE_EXPENSE_ID)
            addURI(AUTHORITY, "categories", CODE_CATEGORIES)
        }
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val db = AppDatabase.getDatabase(ctx.applicationContext)

        return when (uriMatcher.match(uri)) {
            CODE_MONTHLY_EXPENSES -> queryMonthlyExpenses(uri, db.expenseDao())
            CODE_EXPENSES -> queryExpenses(uri, db.expenseDao())
            CODE_CATEGORIES -> queryCategories(db.categoryDao())
            else -> null
        }
    }

    private fun queryMonthlyExpenses(uri: Uri, dao: ExpenseDao): Cursor {
        val cal = Calendar.getInstance()
        val year = uri.getQueryParameter("year")?.toIntOrNull() ?: cal.get(Calendar.YEAR)
        val month = uri.getQueryParameter("month")?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)

        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
            add(Calendar.MILLISECOND, -1)
        }

        val totalExpense = dao.getTotalExpenseBetweenSync(
            startCal.timeInMillis,
            endCal.timeInMillis
        )
        val expenseCount = dao.getExpenseCountBetweenSync(
            startCal.timeInMillis,
            endCal.timeInMillis
        )

        val cursor = MatrixCursor(arrayOf("year", "month", "totalExpense", "expenseCount"))
        cursor.addRow(arrayOf(year, month, totalExpense, expenseCount))
        return cursor
    }

    private fun queryExpenses(uri: Uri, dao: ExpenseDao): Cursor {
        val now = System.currentTimeMillis()
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val startMs = uri.getQueryParameter("startMs")?.toLongOrNull() ?: (now - thirtyDaysMs)
        val endMs = uri.getQueryParameter("endMs")?.toLongOrNull() ?: now
        val categoryIdFilter = uri.getQueryParameter("categoryId")?.toLongOrNull()

        val rows = dao.getExpensesBetweenSync(startMs, endMs).let { list ->
            if (categoryIdFilter != null) list.filter { it.categoryId == categoryIdFilter } else list
        }

        val cursor = MatrixCursor(arrayOf("id", "title", "amount", "isIncome", "timestamp", "categoryId"))
        for (e in rows) {
            cursor.addRow(
                arrayOf<Any?>(
                    e.id,
                    e.title,
                    e.amount,
                    if (e.isIncome) 1 else 0,
                    e.timestamp,
                    e.categoryId
                )
            )
        }
        return cursor
    }

    private fun queryCategories(dao: CategoryDao): Cursor {
        val categories = dao.getAllCategoriesSync()
        val cursor = MatrixCursor(arrayOf("id", "name", "maxLimit", "allocatedAmount"))
        for (c in categories) {
            cursor.addRow(arrayOf(c.id, c.name, c.maxLimit, c.allocatedAmount))
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = when (uriMatcher.match(uri)) {
        CODE_MONTHLY_EXPENSES -> "vnd.android.cursor.item/vnd.$AUTHORITY.monthly_expenses"
        CODE_EXPENSES -> "vnd.android.cursor.dir/vnd.$AUTHORITY.expenses"
        CODE_EXPENSE_ID -> "vnd.android.cursor.item/vnd.$AUTHORITY.expenses"
        CODE_CATEGORIES -> "vnd.android.cursor.dir/vnd.$AUTHORITY.categories"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val ctx = context ?: return null
        if (uriMatcher.match(uri) != CODE_EXPENSES || values == null) return null

        val title = values.getAsString("title")?.takeIf { it.isNotBlank() } ?: return null
        val amount = values.getAsDouble("amount") ?: return null
        val isIncome = values.getAsBoolean("isIncome") ?: false
        val timestamp = values.getAsLong("timestamp") ?: System.currentTimeMillis()

        val db = AppDatabase.getDatabase(ctx.applicationContext)
        var categoryId = values.getAsLong("categoryId")
        if (categoryId == null) {
            val categoryName = values.getAsString("categoryName")?.trim()
            if (!categoryName.isNullOrEmpty()) {
                categoryId = db.categoryDao().getCategoryByNameSync(categoryName)?.id
            }
        }

        val newId = db.expenseDao().insertSync(
            Expense(
                title = title,
                amount = amount,
                isIncome = isIncome,
                timestamp = timestamp,
                categoryId = categoryId
            )
        )
        ctx.contentResolver.notifyChange(uri, null)
        return ContentUris.withAppendedId(uri, newId)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val ctx = context ?: return 0
        if (uriMatcher.match(uri) != CODE_EXPENSE_ID) return 0
        val id = ContentUris.parseId(uri)
        val deleted = AppDatabase.getDatabase(ctx.applicationContext).expenseDao().deleteByIdSync(id)
        if (deleted > 0) {
            ctx.contentResolver.notifyChange(uri, null)
        }
        return deleted
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
