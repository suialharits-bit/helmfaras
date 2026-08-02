package com.example.helmfaras.data.repository

import com.example.helmfaras.data.local.dao.ProductDao
import com.example.helmfaras.data.local.dao.TransactionDao
import com.example.helmfaras.data.local.dao.ExpenseDao
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.example.helmfaras.data.local.entity.Expense

class HelmRepository(
    private val productDao: ProductDao,
    private val transactionDao: TransactionDao,
    private val expenseDao: ExpenseDao
) {

    // Product methods
    suspend fun addProductMaster(master: ProductMaster): Long {
        return productDao.insertMaster(master)
    }

    suspend fun addProductVariant(variant: ProductVariant): Long {
        return productDao.insertVariant(variant)
    }

    suspend fun getAllMasters(): List<ProductMaster> {
        return productDao.getAllMasters()
    }

    suspend fun getVariantsByMaster(masterId: Int): List<ProductVariant> {
        return productDao.getVariantsByMaster(masterId)
    }
    
    suspend fun getAllVariants(): List<ProductVariant> {
        return productDao.getAllVariants()
    }
    
    suspend fun getMasterById(id: Int): ProductMaster? {
        return productDao.getMasterById(id)
    }

    suspend fun getDistinctBrands(): List<String> = productDao.getDistinctBrands()
    suspend fun getDistinctColors(): List<String> = productDao.getDistinctColors()
    suspend fun getDistinctSizes(): List<String> = productDao.getDistinctSizes()

    suspend fun updateProductMaster(id: Int, brand: String, model: String) {
        productDao.updateMaster(id, brand, model)
    }

    suspend fun updateProductVariant(id: Int, price: Double, cost: Double, stock: Int) {
        productDao.updateVariant(id, price, cost, stock)
    }

    suspend fun deleteProductVariant(id: Int) = productDao.deleteVariant(id)
    suspend fun deleteProductMaster(id: Int) {
        productDao.deleteVariantsByMaster(id)
        productDao.deleteMaster(id)
    }

    // Transaction methods
    suspend fun saveTransaction(
        header: TransactionHeader,
        items: List<TransactionItem>
    ): Int {
        val headerId = transactionDao.insertHeader(header).toInt() 

        val itemsWithId = items.map { it.copy(transactionId = headerId) }
        transactionDao.insertItems(itemsWithId)
        
        return headerId
    }

    suspend fun getAllTransactions(): List<TransactionHeader> {
        return transactionDao.getAllTransactions()
    }

    suspend fun getTransactionsByDateRange(start: Long, end: Long): List<TransactionHeader> {
        return transactionDao.getTransactionsByDateRange(start, end)
    }

    suspend fun getTransactionsByDate(timestamp: Long): List<TransactionHeader> {
        // Calculate start and end of day
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = timestamp
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val start = calendar.timeInMillis
        
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 23)
        calendar.set(java.util.Calendar.MINUTE, 59)
        calendar.set(java.util.Calendar.SECOND, 59)
        val end = calendar.timeInMillis
        
        return transactionDao.getTransactionsByDateRange(start, end)
    }

    suspend fun getTransactionItems(headerId: Int): List<TransactionItem> {
        return transactionDao.getItemsByTransactionId(headerId)
    }

    suspend fun getItemsForTransactions(transactionIds: List<Int>): List<TransactionItem> {
        return transactionDao.getItemsForTransactions(transactionIds)
    }

    suspend fun updateTransactionPrice(headerId: Int, items: List<TransactionItem>) {
        var newTotal = 0.0
        items.forEach { item ->
            transactionDao.updateItemPrice(item.id, item.priceSnapshot)
            newTotal += (item.priceSnapshot * item.quantity)
        }

        // Ambil header untuk tahu metode bayar, lalu sesuaikan cashAmount/qrisAmount
        val header = transactionDao.getHeaderById(headerId)
        if (header != null) {
            val newCash: Double
            val newQris: Double
            when (header.paymentMethod) {
                "Cash" -> { newCash = newTotal; newQris = 0.0 }
                "QRIS" -> { newCash = 0.0; newQris = newTotal }
                "Mix"  -> {
                    // Selisih perubahan diterapkan ke cash; qris tetap
                    val delta = newTotal - header.totalAmount
                    newCash = (header.cashAmount + delta).coerceAtLeast(0.0)
                    newQris = header.qrisAmount
                }
                else   -> { newCash = header.cashAmount; newQris = header.qrisAmount }
            }
            transactionDao.updateHeaderTotalAndPayment(headerId, newTotal, newCash, newQris)
        } else {
            transactionDao.updateHeaderTotal(headerId, newTotal)
        }
    }

    suspend fun updateTransactionHeader(header: TransactionHeader) {
        transactionDao.updateHeader(header)
    }

    suspend fun updateTransactionItemPrice(itemId: Int, price: Double) {
        transactionDao.updateItemPrice(itemId, price)
    }

    // === DP (Down Payment) Methods ===
    suspend fun updateDpStatus(id: Int, dp: Double, paid: Boolean, cash: Double, qris: Double) {
        transactionDao.updateDpStatus(id, dp, paid, cash, qris)
    }

    suspend fun getPendingDpTransactions(): List<TransactionHeader> {
        return transactionDao.getPendingDpTransactions()
    }

    suspend fun getHeaderById(id: Int): TransactionHeader? {
        return transactionDao.getHeaderById(id)
    }

    suspend fun deleteTransaction(headerId: Int) {
        transactionDao.deleteItemsByTransactionId(headerId)
        transactionDao.deleteHeader(headerId)
    }
    
    suspend fun getTopSellingProducts() = transactionDao.getTopSellingItems()
    
    suspend fun getTopSellingProductsInRange(start: Long, end: Long) = 
        transactionDao.getTopSellingItemsInRange(start, end)

    suspend fun getTransactionsByVariantInRange(vId: Int, start: Long, end: Long) = 
        transactionDao.getTransactionsByVariantInRange(vId, start, end)

    suspend fun getTransactionsByMonth(month: Int, year: Int): List<TransactionHeader> {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(year, month, 1, 0, 0, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val start = calendar.timeInMillis
        
        // Go to next month, day 1, minus 1ms
        calendar.add(java.util.Calendar.MONTH, 1)
        val end = calendar.timeInMillis - 1
        
        return transactionDao.getTransactionsByDateRange(start, end)
    }

    // Expense Methods
    suspend fun addExpense(expense: Expense): Long = expenseDao.insertExpense(expense)

    suspend fun getAllExpenses() = expenseDao.getAllExpenses()

    suspend fun getExpensesByDateRange(start: Long, end: Long) = expenseDao.getExpensesByDateRange(start, end)
    
    suspend fun deleteExpense(id: Int) = expenseDao.deleteExpense(id)
    suspend fun updateExpense(expense: Expense) = expenseDao.updateExpense(expense)

    // Optimization Sums
    suspend fun getTotalExpenseCashAllTime(): Double = expenseDao.getTotalExpenseCashAllTime() ?: 0.0
    suspend fun getTotalManualIncomeCashAllTime(): Double = expenseDao.getTotalManualIncomeCashAllTime() ?: 0.0
    suspend fun getTotalCashIncomeAllTime(): Double = transactionDao.getTotalCashIncomeAllTime() ?: 0.0

    suspend fun purgeHistory(beforeTimestamp: Long) {
        transactionDao.deleteItemsBefore(beforeTimestamp)
        transactionDao.deleteHeadersBefore(beforeTimestamp)
        expenseDao.deleteExpensesBefore(beforeTimestamp)
    }
    
    suspend fun purgeHistoryInRange(start: Long, end: Long) {
        transactionDao.deleteItemsInRange(start, end)
        transactionDao.deleteHeadersInRange(start, end)
        expenseDao.deleteExpensesInRange(start, end)
    }

}
