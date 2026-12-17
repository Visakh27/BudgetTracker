package com.example.budgettracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: Expense)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertSync(expense: Expense): Long

    @Update
    suspend fun update(expense: Expense)

    @Delete
    suspend fun delete(expense: Expense)

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    fun getAllExpenses(): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay")
    fun getExpensesBetween(startOfDay: Long, endOfDay: Long): Flow<List<Expense>>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM expenses WHERE isIncome = 0 AND timestamp >= :startMs AND timestamp <= :endMs")
    fun getTotalExpenseBetweenSync(startMs: Long, endMs: Long): Double

    @Query("SELECT COUNT(*) FROM expenses WHERE isIncome = 0 AND timestamp >= :startMs AND timestamp <= :endMs")
    fun getExpenseCountBetweenSync(startMs: Long, endMs: Long): Int

    @Query("SELECT * FROM expenses WHERE timestamp >= :startMs AND timestamp <= :endMs ORDER BY timestamp DESC")
    fun getExpensesBetweenSync(startMs: Long, endMs: Long): List<Expense>

    @Query("DELETE FROM expenses WHERE id = :id")
    fun deleteByIdSync(id: Long): Int
}
