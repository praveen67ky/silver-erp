package com.example.data.local

import androidx.room.*
import com.example.data.model.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY createdAt DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE shopId = :shopId ORDER BY createdAt DESC")
    fun getTransactionsByShop(shopId: Long): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE date = :date ORDER BY createdAt DESC")
    fun getTransactionsByDate(date: String): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): Transaction?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: Transaction): Long

    @Update
    suspend fun updateTransaction(transaction: Transaction)

    @Delete
    suspend fun deleteTransaction(transaction: Transaction)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Query(
        """
        UPDATE transactions
        SET shopId = (
            SELECT s.id FROM shops s
            WHERE LOWER(TRIM(s.shopName)) = LOWER(TRIM(transactions.shopName))
            LIMIT 1
        )
        WHERE shopId NOT IN (SELECT id FROM shops)
          AND EXISTS (
            SELECT 1 FROM shops s
            WHERE LOWER(TRIM(s.shopName)) = LOWER(TRIM(transactions.shopName))
          )
        """
    )
    suspend fun repairMismatchedShopIds(): Int
}
