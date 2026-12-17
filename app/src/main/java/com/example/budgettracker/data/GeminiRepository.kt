package com.example.budgettracker.data

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content

class GeminiRepository(private val apiKey: String) {
    private val generativeModel = GenerativeModel(
        modelName = "gemini-3.1-flash-lite",
        apiKey = apiKey
    )

    suspend fun getSpendingOverview(
        expenses: List<Expense>,
        lastMonthCarryover: Double = 0.0
    ): String {
        if (apiKey.isBlank()) {
            return "Gemini API key is not configured. Add GEMINI_API_KEY to local.properties to enable AI insights."
        }
        if (expenses.isEmpty() && lastMonthCarryover == 0.0) {
            return "No expenses recorded yet."
        }

        val carryoverLine = if (lastMonthCarryover != 0.0) {
            "Carryover from last month: ₹${String.format(java.util.Locale.getDefault(), "%.2f", lastMonthCarryover)}\n\n"
        } else {
            ""
        }

        val prompt = "You are a financial assistant. Analyze the following budget data and provide a concise, insightful overview of spending habits and actionable tips for saving.\n\n" +
            carryoverLine +
            expenses.joinToString("\n") {
                "- ${it.title}: ₹${it.amount} (${if (it.isIncome) "Income" else "Expense"})"
            }

        return try {
            val response = generativeModel.generateContent(prompt)
            response.text ?: "Sorry, I couldn't generate a summary at this time."
        } catch (e: Exception) {
            e.printStackTrace()
            val errorMessage = when {
                e.message?.contains("404") == true -> "Model not found. Please check your API key and model name."
                e.message?.contains("401") == true || e.message?.contains("403") == true -> "Invalid API key or permission denied."
                else -> "Error (${e.javaClass.simpleName}): ${e.message}"
            }
            "Gemini Error: $errorMessage"
        }
    }
}
