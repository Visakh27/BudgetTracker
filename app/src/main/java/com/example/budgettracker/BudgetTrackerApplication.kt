package com.example.budgettracker

import android.app.Application
import com.example.budgettracker.data.AppDatabase
import com.example.budgettracker.data.BudgetRepository
import com.example.budgettracker.data.GeminiRepository
import com.example.budgettracker.data.UserPreferencesRepository

class BudgetTrackerApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getDatabase(this) }
    val repository: BudgetRepository by lazy {
        BudgetRepository(
            database.expenseDao(),
            database.categoryDao(),
            UserPreferencesRepository(this)
        )
    }
    val geminiRepository: GeminiRepository by lazy {
        GeminiRepository(apiKey = BuildConfig.GEMINI_API_KEY)
    }
}
