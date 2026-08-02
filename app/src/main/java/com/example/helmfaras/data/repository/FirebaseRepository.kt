package com.example.helmfaras.data.repository

import com.example.helmfaras.data.local.entity.Expense
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.local.entity.TopProduct
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class FirebaseRepository(private val firestore: FirebaseFirestore) {

    private suspend fun getNextId(collectionName: String): Int {
        val snapshot = firestore.collection(collectionName)
            .orderBy("id", Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .await()
        
        return if (snapshot.isEmpty) {
            1
        } else {
            val maxId = snapshot.documents[0].getLong("id")?.toInt() ?: 0
            maxId + 1
        }
    }

    // Product methods
    suspend fun addProductMaster(master: ProductMaster): Long {
        val newId = if (master.id == 0) getNextId("product_master") else master.id
        val data = mapOf(
            "id" to newId,
            "brand" to master.brand,
            "modelName" to master.modelName
        )
        firestore.collection("product_master").document(newId.toString()).set(data).await()
        return newId.toLong()
    }

    suspend fun addProductVariant(variant: ProductVariant) {
        val newId = if (variant.id == 0) getNextId("product_variant") else variant.id
        val data = mapOf(
            "id" to newId,
            "masterId" to variant.masterId,
            "color" to variant.color,
            "size" to variant.size,
            "price" to variant.price,
            "costPrice" to variant.costPrice,
            "stock" to variant.stock
        )
        firestore.collection("product_variant").document(newId.toString()).set(data).await()
    }

    suspend fun getAllMasters(): List<ProductMaster> {
        val snapshot = firestore.collection("product_master").get().await()
        return snapshot.documents.map { doc ->
            ProductMaster(
                id = doc.getLong("id")?.toInt() ?: 0,
                brand = doc.getString("brand") ?: "",
                modelName = doc.getString("modelName") ?: ""
            )
        }
    }

    suspend fun getVariantsByMaster(masterId: Int): List<ProductVariant> {
        val snapshot = firestore.collection("product_variant")
            .whereEqualTo("masterId", masterId)
            .get()
            .await()
        return snapshot.documents.map { doc ->
            ProductVariant(
                id = doc.getLong("id")?.toInt() ?: 0,
                masterId = doc.getLong("masterId")?.toInt() ?: 0,
                color = doc.getString("color") ?: "",
                size = doc.getString("size") ?: "",
                price = doc.getDouble("price") ?: 0.0,
                costPrice = doc.getDouble("costPrice") ?: 0.0,
                stock = doc.getLong("stock")?.toInt() ?: 0
            )
        }
    }
    
    suspend fun getAllVariants(): List<ProductVariant> {
        val snapshot = firestore.collection("product_variant").get().await()
        return snapshot.documents.map { doc ->
            ProductVariant(
                id = doc.getLong("id")?.toInt() ?: 0,
                masterId = doc.getLong("masterId")?.toInt() ?: 0,
                color = doc.getString("color") ?: "",
                size = doc.getString("size") ?: "",
                price = doc.getDouble("price") ?: 0.0,
                costPrice = doc.getDouble("costPrice") ?: 0.0,
                stock = doc.getLong("stock")?.toInt() ?: 0
            )
        }
    }
    
    suspend fun getMasterById(id: Int): ProductMaster? {
        val doc = firestore.collection("product_master").document(id.toString()).get().await()
        if (!doc.exists()) return null
        return ProductMaster(
            id = doc.getLong("id")?.toInt() ?: 0,
            brand = doc.getString("brand") ?: "",
            modelName = doc.getString("modelName") ?: ""
        )
    }

    suspend fun getDistinctBrands(): List<String> {
        val masters = getAllMasters()
        return masters.map { it.brand }.distinct().sorted()
    }

    suspend fun getDistinctColors(): List<String> {
        val variants = getAllVariants()
        return variants.map { it.color }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    suspend fun getDistinctSizes(): List<String> {
        val variants = getAllVariants()
        return variants.map { it.size }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    suspend fun updateProductMaster(id: Int, brand: String, model: String) {
        val data = mapOf(
            "brand" to brand,
            "modelName" to model
        )
        firestore.collection("product_master").document(id.toString()).update(data).await()
    }

    suspend fun updateProductVariant(id: Int, price: Double, cost: Double, stock: Int) {
        val data = mapOf(
            "price" to price,
            "costPrice" to cost,
            "stock" to stock
        )
        firestore.collection("product_variant").document(id.toString()).update(data).await()
    }

    suspend fun deleteProductVariant(id: Int) {
        firestore.collection("product_variant").document(id.toString()).delete().await()
    }

    suspend fun deleteProductMaster(id: Int) {
        firestore.collection("product_master").document(id.toString()).delete().await()
        // delete variants
        val variants = getVariantsByMaster(id)
        for (v in variants) {
            deleteProductVariant(v.id)
        }
    }

    // Transaction methods
    suspend fun saveTransaction(header: TransactionHeader, items: List<TransactionItem>): Int {
        val newHeaderId = if (header.id == 0) getNextId("transaction_header") else header.id
        val headerData = mapOf(
            "id" to newHeaderId,
            "dateTimestamp" to header.dateTimestamp,
            "totalAmount" to header.totalAmount,
            "paymentMethod" to header.paymentMethod,
            "cashAmount" to header.cashAmount,
            "qrisAmount" to header.qrisAmount,
            "dpAmount" to header.dpAmount,
            "isPaidOff" to header.isPaidOff,
            "notes" to header.notes,
            "cashierName" to header.cashierName,
            "isExchange" to header.isExchange,
            "originalTransactionId" to header.originalTransactionId
        )
        firestore.collection("transaction_header").document(newHeaderId.toString()).set(headerData).await()

        for (item in items) {
            val newItemId = if (item.id == 0) getNextId("transaction_item") else item.id
            val itemData = mapOf(
                "id" to newItemId,
                "transactionId" to newHeaderId,
                "variantId" to item.variantId,
                "productNameSnapshot" to item.productNameSnapshot,
                "variantSnapshot" to item.variantSnapshot,
                "priceSnapshot" to item.priceSnapshot,
                "costPriceSnapshot" to item.costPriceSnapshot,
                "quantity" to item.quantity,
                "notes" to item.notes
            )
            firestore.collection("transaction_item").document(newItemId.toString()).set(itemData).await()
        }
        
        return newHeaderId
    }

    private fun mapHeader(doc: com.google.firebase.firestore.DocumentSnapshot): TransactionHeader {
        return TransactionHeader(
            id = doc.getLong("id")?.toInt() ?: 0,
            dateTimestamp = doc.getLong("dateTimestamp") ?: 0L,
            totalAmount = doc.getDouble("totalAmount") ?: 0.0,
            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
            cashAmount = doc.getDouble("cashAmount") ?: 0.0,
            qrisAmount = doc.getDouble("qrisAmount") ?: 0.0,
            dpAmount = doc.getDouble("dpAmount") ?: 0.0,
            isPaidOff = doc.getBoolean("isPaidOff") ?: true,
            notes = doc.getString("notes"),
            cashierName = doc.getString("cashierName") ?: "Admin",
            isExchange = doc.getBoolean("isExchange") ?: false,
            originalTransactionId = doc.getLong("originalTransactionId")?.toInt() ?: 0
        )
    }

    private fun mapItem(doc: com.google.firebase.firestore.DocumentSnapshot): TransactionItem {
        return TransactionItem(
            id = doc.getLong("id")?.toInt() ?: 0,
            transactionId = doc.getLong("transactionId")?.toInt() ?: 0,
            variantId = doc.getLong("variantId")?.toInt() ?: 0,
            productNameSnapshot = doc.getString("productNameSnapshot") ?: "",
            variantSnapshot = doc.getString("variantSnapshot") ?: "",
            priceSnapshot = doc.getDouble("priceSnapshot") ?: 0.0,
            costPriceSnapshot = doc.getDouble("costPriceSnapshot") ?: 0.0,
            quantity = doc.getLong("quantity")?.toInt() ?: 0,
            notes = doc.getString("notes")
        )
    }

    suspend fun getAllTransactions(): List<TransactionHeader> {
        val snapshot = firestore.collection("transaction_header").get().await()
        return snapshot.documents.map { mapHeader(it) }
    }

    suspend fun getTransactionsByDateRange(start: Long, end: Long): List<TransactionHeader> {
        val snapshot = firestore.collection("transaction_header")
            .whereGreaterThanOrEqualTo("dateTimestamp", start)
            .whereLessThanOrEqualTo("dateTimestamp", end)
            .get()
            .await()
        return snapshot.documents.map { mapHeader(it) }.sortedByDescending { it.dateTimestamp }
    }

    suspend fun getTransactionsByDate(timestamp: Long): List<TransactionHeader> {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = timestamp
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val start = calendar.timeInMillis
        
        calendar.set(Calendar.HOUR_OF_DAY, 23)
        calendar.set(Calendar.MINUTE, 59)
        calendar.set(Calendar.SECOND, 59)
        val end = calendar.timeInMillis
        
        return getTransactionsByDateRange(start, end)
    }

    suspend fun getTransactionItems(headerId: Int): List<TransactionItem> {
        val snapshot = firestore.collection("transaction_item")
            .whereEqualTo("transactionId", headerId)
            .get()
            .await()
        return snapshot.documents.map { mapItem(it) }
    }

    suspend fun getAllTransactionItems(): List<TransactionItem> {
        val snapshot = firestore.collection("transaction_item").get().await()
        return snapshot.documents.map { mapItem(it) }
    }

    suspend fun getItemsForTransactions(transactionIds: List<Int>): List<TransactionItem> {
        if (transactionIds.isEmpty()) return emptyList()
        // Firestore 'in' query supports max 10 items. Workaround:
        val result = mutableListOf<TransactionItem>()
        for (chunk in transactionIds.chunked(10)) {
            val snapshot = firestore.collection("transaction_item")
                .whereIn("transactionId", chunk)
                .get()
                .await()
            result.addAll(snapshot.documents.map { mapItem(it) })
        }
        return result
    }

    suspend fun updateTransactionPrice(headerId: Int, items: List<TransactionItem>) {
        var newTotal = 0.0
        items.forEach { item ->
            firestore.collection("transaction_item").document(item.id.toString())
                .update("priceSnapshot", item.priceSnapshot).await()
            newTotal += (item.priceSnapshot * item.quantity)
        }

        val header = getHeaderById(headerId)
        if (header != null) {
            val newCash: Double
            val newQris: Double
            when (header.paymentMethod) {
                "Cash" -> { newCash = newTotal; newQris = 0.0 }
                "QRIS" -> { newCash = 0.0; newQris = newTotal }
                "Mix"  -> {
                    val delta = newTotal - header.totalAmount
                    newCash = (header.cashAmount + delta).coerceAtLeast(0.0)
                    newQris = header.qrisAmount
                }
                else   -> { newCash = header.cashAmount; newQris = header.qrisAmount }
            }
            firestore.collection("transaction_header").document(headerId.toString()).update(
                mapOf(
                    "totalAmount" to newTotal,
                    "cashAmount" to newCash,
                    "qrisAmount" to newQris
                )
            ).await()
        }
    }

    suspend fun updateDpStatus(id: Int, dp: Double, paid: Boolean, cash: Double, qris: Double) {
        val data = mapOf(
            "dpAmount" to dp,
            "isPaidOff" to paid,
            "cashAmount" to cash,
            "qrisAmount" to qris
        )
        firestore.collection("transaction_header").document(id.toString()).update(data).await()
    }

    suspend fun updateTransactionHeader(header: TransactionHeader) {
        val headerData = mapOf(
            "id" to header.id,
            "dateTimestamp" to header.dateTimestamp,
            "totalAmount" to header.totalAmount,
            "paymentMethod" to header.paymentMethod,
            "cashAmount" to header.cashAmount,
            "qrisAmount" to header.qrisAmount,
            "dpAmount" to header.dpAmount,
            "isPaidOff" to header.isPaidOff,
            "notes" to header.notes,
            "cashierName" to header.cashierName,
            "isExchange" to header.isExchange,
            "originalTransactionId" to header.originalTransactionId
        )
        firestore.collection("transaction_header").document(header.id.toString()).set(headerData).await()
    }

    suspend fun getPendingDpTransactions(): List<TransactionHeader> {
        val snapshot = firestore.collection("transaction_header")
            .whereEqualTo("isPaidOff", false)
            .get()
            .await()
        return snapshot.documents.map { mapHeader(it) }.sortedByDescending { it.dateTimestamp }
    }

    suspend fun getHeaderById(id: Int): TransactionHeader? {
        val doc = firestore.collection("transaction_header").document(id.toString()).get().await()
        if (!doc.exists()) return null
        return mapHeader(doc)
    }

    suspend fun deleteTransaction(headerId: Int) {
        val items = getTransactionItems(headerId)
        for (item in items) {
            firestore.collection("transaction_item").document(item.id.toString()).delete().await()
        }
        firestore.collection("transaction_header").document(headerId.toString()).delete().await()
    }
    
    suspend fun getTopSellingProducts(): List<TopProduct> {
        // Compute manually from all items
        val allItems = firestore.collection("transaction_item").get().await().documents.map { mapItem(it) }
        return computeTopProducts(allItems)
    }
    
    suspend fun getTopSellingProductsInRange(start: Long, end: Long): List<TopProduct> {
        val headers = getTransactionsByDateRange(start, end)
        val headerIds = headers.map { it.id }
        val items = getItemsForTransactions(headerIds)
        return computeTopProducts(items)
    }

    private fun computeTopProducts(items: List<TransactionItem>): List<TopProduct> {
        val grouped = items.groupBy { it.variantId }
        return grouped.map { (vId, vItems) ->
            val first = vItems.first()
            val totalQty = vItems.sumOf { it.quantity }
            val totalRev = vItems.sumOf { it.priceSnapshot * it.quantity }
            val totalCost = vItems.sumOf { it.costPriceSnapshot * it.quantity }
            TopProduct(
                variantId = vId,
                productName = first.productNameSnapshot,
                variantName = first.variantSnapshot,
                totalQty = totalQty,
                totalRevenue = totalRev,
                totalProfit = totalRev - totalCost
            )
        }.sortedByDescending { it.totalQty }
    }

    suspend fun getTransactionsByVariantInRange(vId: Int, start: Long, end: Long): List<TransactionHeader> {
        val headers = getTransactionsByDateRange(start, end)
        val headerIds = headers.map { it.id }
        val items = getItemsForTransactions(headerIds).filter { it.variantId == vId }
        val matchingHeaderIds = items.map { it.transactionId }.distinct()
        return headers.filter { it.id in matchingHeaderIds }
    }

    suspend fun getTransactionsByMonth(month: Int, year: Int): List<TransactionHeader> {
        val calendar = Calendar.getInstance()
        calendar.set(year, month, 1, 0, 0, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val start = calendar.timeInMillis
        calendar.add(Calendar.MONTH, 1)
        val end = calendar.timeInMillis - 1
        return getTransactionsByDateRange(start, end)
    }

    // Expense Methods
    private fun mapExpense(doc: com.google.firebase.firestore.DocumentSnapshot): Expense {
        return Expense(
            id = doc.getLong("id")?.toInt() ?: 0,
            dateTimestamp = doc.getLong("dateTimestamp") ?: 0L,
            amount = doc.getDouble("amount") ?: 0.0,
            description = doc.getString("description") ?: "",
            notes = doc.getString("notes"),
            isIncome = doc.getBoolean("isIncome") ?: false,
            paymentMethod = doc.getString("paymentMethod") ?: "Cash"
        )
    }

    suspend fun addExpense(expense: Expense) {
        val newId = if (expense.id == 0) getNextId("expenses") else expense.id
        val data = mapOf(
            "id" to newId,
            "dateTimestamp" to expense.dateTimestamp,
            "amount" to expense.amount,
            "description" to expense.description,
            "notes" to expense.notes,
            "isIncome" to expense.isIncome,
            "paymentMethod" to expense.paymentMethod
        )
        firestore.collection("expenses").document(newId.toString()).set(data).await()
    }

    suspend fun getAllExpenses(): List<Expense> {
        val snapshot = firestore.collection("expenses").get().await()
        return snapshot.documents.map { mapExpense(it) }.sortedByDescending { it.dateTimestamp }
    }

    suspend fun getExpensesByDateRange(start: Long, end: Long): List<Expense> {
        val snapshot = firestore.collection("expenses")
            .whereGreaterThanOrEqualTo("dateTimestamp", start)
            .whereLessThanOrEqualTo("dateTimestamp", end)
            .get()
            .await()
        return snapshot.documents.map { mapExpense(it) }.sortedByDescending { it.dateTimestamp }
    }
    
    suspend fun deleteExpense(id: Int) {
        firestore.collection("expenses").document(id.toString()).delete().await()
    }

    suspend fun updateExpense(expense: Expense) {
        val data = mapOf(
            "dateTimestamp" to expense.dateTimestamp,
            "amount" to expense.amount,
            "description" to expense.description,
            "notes" to expense.notes,
            "isIncome" to expense.isIncome,
            "paymentMethod" to expense.paymentMethod
        )
        firestore.collection("expenses").document(expense.id.toString()).update(data).await()
    }

    suspend fun getTotalExpenseCashAllTime(): Double {
        val expenses = getAllExpenses()
        return expenses.filter { !it.isIncome && it.paymentMethod == "Cash" }.sumOf { it.amount }
    }

    suspend fun getTotalManualIncomeCashAllTime(): Double {
        val expenses = getAllExpenses()
        return expenses.filter { it.isIncome && it.paymentMethod == "Cash" }.sumOf { it.amount }
    }

    suspend fun getTotalCashIncomeAllTime(): Double {
        val headers = getAllTransactions()
        return headers.sumOf { it.cashAmount }
    }

    suspend fun purgeHistory(beforeTimestamp: Long) {
        val headers = firestore.collection("transaction_header")
            .whereLessThan("dateTimestamp", beforeTimestamp).get().await()
        for (doc in headers) deleteTransaction(doc.getLong("id")!!.toInt())
        
        val expenses = firestore.collection("expenses")
            .whereLessThan("dateTimestamp", beforeTimestamp).get().await()
        for (doc in expenses) deleteExpense(doc.getLong("id")!!.toInt())
    }
    
    suspend fun purgeHistoryInRange(start: Long, end: Long) {
        val headers = getTransactionsByDateRange(start, end)
        for (h in headers) deleteTransaction(h.id)
        
        val expenses = getExpensesByDateRange(start, end)
        for (e in expenses) deleteExpense(e.id)
    }

}
