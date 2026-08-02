package com.example.helmfaras.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.example.helmfaras.data.local.entity.Expense

@Dao
interface ExpenseDao {
    @Insert
    suspend fun insertExpense(expense: Expense): Long

    @Query("SELECT * FROM expenses ORDER BY dateTimestamp DESC")
    suspend fun getAllExpenses(): List<Expense>

    @Query("SELECT * FROM expenses WHERE dateTimestamp BETWEEN :start AND :end ORDER BY dateTimestamp DESC")
    suspend fun getExpensesByDateRange(start: Long, end: Long): List<Expense>
    
    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: Int)

    @androidx.room.Update
    suspend fun updateExpense(expense: Expense)

    // Sum Queries for Optimization
    @Query("SELECT SUM(amount) FROM expenses WHERE isIncome = 0 AND paymentMethod = 'Cash'")
    suspend fun getTotalExpenseCashAllTime(): Double?

    @Query("SELECT SUM(amount) FROM expenses WHERE isIncome = 1 AND paymentMethod = 'Cash'")
    suspend fun getTotalManualIncomeCashAllTime(): Double?

    @Query("DELETE FROM expenses WHERE dateTimestamp < :timestamp")
    suspend fun deleteExpensesBefore(timestamp: Long)

    @Query("DELETE FROM expenses WHERE dateTimestamp BETWEEN :start AND :end")
    suspend fun deleteExpensesInRange(start: Long, end: Long)
}

@Dao
interface ProductDao {
    @Insert
    suspend fun insertMaster(master: ProductMaster): Long

    @Insert
    suspend fun insertVariant(variant: ProductVariant): Long

    @Query("SELECT * FROM product_master")
    suspend fun getAllMasters(): List<ProductMaster>

    @Query("SELECT * FROM product_variant WHERE masterId = :masterId")
    suspend fun getVariantsByMaster(masterId: Int): List<ProductVariant>

    @Transaction // Ensure thread safety for combined query if we add relation POJO later
    @Query("SELECT * FROM product_master")
    suspend fun getMasters(): List<ProductMaster>
    
    // Helper to get full product info (can also be done via @Relation)
    @Query("SELECT * FROM product_variant")
    suspend fun getAllVariants(): List<ProductVariant>

    @Query("SELECT * FROM product_master WHERE id = :id")
    suspend fun getMasterById(id: Int): ProductMaster?

    @Query("SELECT DISTINCT brand FROM product_master ORDER BY brand ASC")
    suspend fun getDistinctBrands(): List<String>

    @Query("SELECT DISTINCT color FROM product_variant ORDER BY color ASC")
    suspend fun getDistinctColors(): List<String>

    @Query("SELECT DISTINCT size FROM product_variant ORDER BY size ASC")
    suspend fun getDistinctSizes(): List<String>

    @Query("UPDATE product_master SET brand = :brand, modelName = :model WHERE id = :id")
    suspend fun updateMaster(id: Int, brand: String, model: String)

    @Query("UPDATE product_variant SET price = :price, costPrice = :cost, stock = :stock WHERE id = :id")
    suspend fun updateVariant(id: Int, price: Double, cost: Double, stock: Int)

    @Query("DELETE FROM product_variant WHERE id = :id")
    suspend fun deleteVariant(id: Int)

    @Query("DELETE FROM product_master WHERE id = :id")
    suspend fun deleteMaster(id: Int)

    @Query("DELETE FROM product_variant WHERE masterId = :masterId")
    suspend fun deleteVariantsByMaster(masterId: Int)
}

@Dao
interface TransactionDao {
    @Insert
    suspend fun insertHeader(header: TransactionHeader): Long

    @Insert
    suspend fun insertItems(items: List<TransactionItem>)

    @androidx.room.Update
    suspend fun updateHeader(header: TransactionHeader)

    @Query("SELECT * FROM transaction_header ORDER BY dateTimestamp DESC")
    suspend fun getAllTransactions(): List<TransactionHeader>

    @Query("SELECT * FROM transaction_item WHERE transactionId = :headerId")
    suspend fun getItemsByTransactionId(headerId: Int): List<TransactionItem>

    @Query("SELECT * FROM transaction_header WHERE dateTimestamp BETWEEN :start AND :end ORDER BY dateTimestamp DESC")
    suspend fun getTransactionsByDateRange(start: Long, end: Long): List<TransactionHeader>

    @Query("SELECT * FROM transaction_header WHERE id = :id LIMIT 1")
    suspend fun getHeaderById(id: Int): TransactionHeader?

    @Query("SELECT COUNT(*) FROM transaction_header WHERE dateTimestamp BETWEEN :start AND :end AND id <= :id")
    suspend fun getDailySequenceCount(start: Long, end: Long, id: Int): Int

    @Query("UPDATE transaction_header SET totalAmount = :newTotal WHERE id = :id")
    suspend fun updateHeaderTotal(id: Int, newTotal: Double)

    @Query("UPDATE transaction_header SET totalAmount = :newTotal, cashAmount = :cash, qrisAmount = :qris WHERE id = :id")
    suspend fun updateHeaderTotalAndPayment(id: Int, newTotal: Double, cash: Double, qris: Double)

    // === DP (Down Payment) Queries ===
    @Query("UPDATE transaction_header SET dpAmount = :dp, isPaidOff = :paid, cashAmount = :cash, qrisAmount = :qris WHERE id = :id")
    suspend fun updateDpStatus(id: Int, dp: Double, paid: Boolean, cash: Double, qris: Double)

    @Query("SELECT * FROM transaction_header WHERE isPaidOff = 0 ORDER BY dateTimestamp DESC")
    suspend fun getPendingDpTransactions(): List<TransactionHeader>

    // Cash income = sum of cashAmount from non-QRIS transactions (Cash full + Mix cash portion)
    // QRIS-only transactions have cashAmount=0 so this is technically correct already,
    // but we add the filter for clarity and safety
    @Query("SELECT SUM(cashAmount) FROM transaction_header WHERE paymentMethod != 'QRIS'")
    suspend fun getTotalCashIncomeAllTime(): Double?


    @Query("UPDATE transaction_item SET priceSnapshot = :newPrice WHERE id = :itemId")
    suspend fun updateItemPrice(itemId: Int, newPrice: Double)

    @Query("DELETE FROM transaction_header WHERE id = :id")
    suspend fun deleteHeader(id: Int)

    @Query("DELETE FROM transaction_item WHERE transactionId = :headerId")
    suspend fun deleteItemsByTransactionId(headerId: Int)

    @Query("""
        SELECT i.variantId, i.productNameSnapshot as productName, i.variantSnapshot as variantName, 
               SUM(i.quantity) as totalQty, SUM(i.priceSnapshot * i.quantity) as totalRevenue,
               SUM((i.priceSnapshot - CASE WHEN i.costPriceSnapshot > 0 THEN i.costPriceSnapshot ELSE COALESCE(v.costPrice, 0) END) * i.quantity) as totalProfit
        FROM transaction_item i
        LEFT JOIN product_variant v ON i.variantId = v.id
        GROUP BY i.variantId 
        ORDER BY totalQty DESC
    """)
    suspend fun getTopSellingItems(): List<com.example.helmfaras.data.local.entity.TopProduct>

    @Query("""
        SELECT i.variantId, i.productNameSnapshot as productName, i.variantSnapshot as variantName, 
               SUM(i.quantity) as totalQty, SUM(i.priceSnapshot * i.quantity) as totalRevenue,
               SUM((i.priceSnapshot - CASE WHEN i.costPriceSnapshot > 0 THEN i.costPriceSnapshot ELSE COALESCE(v.costPrice, 0) END) * i.quantity) as totalProfit
        FROM transaction_item i 
        JOIN transaction_header h ON i.transactionId = h.id 
        LEFT JOIN product_variant v ON i.variantId = v.id
        WHERE h.dateTimestamp BETWEEN :start AND :end 
        GROUP BY i.variantId 
        ORDER BY totalQty DESC
    """)
    suspend fun getTopSellingItemsInRange(start: Long, end: Long): List<com.example.helmfaras.data.local.entity.TopProduct>

    @Query("DELETE FROM transaction_header WHERE dateTimestamp < :timestamp")
    suspend fun deleteHeadersBefore(timestamp: Long)

    @Query("DELETE FROM transaction_item WHERE transactionId IN (SELECT id FROM transaction_header WHERE dateTimestamp < :timestamp)")
    suspend fun deleteItemsBefore(timestamp: Long)

    @Query("DELETE FROM transaction_header WHERE dateTimestamp BETWEEN :start AND :end")
    suspend fun deleteHeadersInRange(start: Long, end: Long)

    @Query("DELETE FROM transaction_item WHERE transactionId IN (SELECT id FROM transaction_header WHERE dateTimestamp BETWEEN :start AND :end)")
    suspend fun deleteItemsInRange(start: Long, end: Long)

    @Query("""
        SELECT h.* FROM transaction_header h
        JOIN transaction_item i ON h.id = i.transactionId
        WHERE i.variantId = :vId AND h.dateTimestamp BETWEEN :start AND :end
        ORDER BY h.dateTimestamp DESC
    """)
    suspend fun getTransactionsByVariantInRange(vId: Int, start: Long, end: Long): List<com.example.helmfaras.data.local.entity.TransactionHeader>

    @Query("SELECT * FROM transaction_item WHERE transactionId IN (:transactionIds)")
    suspend fun getItemsForTransactions(transactionIds: List<Int>): List<TransactionItem>
}
