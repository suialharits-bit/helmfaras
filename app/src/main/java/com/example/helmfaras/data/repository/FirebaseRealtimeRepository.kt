package com.example.helmfaras.data.repository

import android.util.Log
import com.example.helmfaras.data.local.entity.Expense
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirebaseRealtimeRepository(private val database: FirebaseDatabase) {

    private val masterRef = database.getReference("product_master")
    private val variantRef = database.getReference("product_variant")
    private val transactionHeaderRef = database.getReference("transaction_header")
    private val transactionItemRef = database.getReference("transaction_item")
    private val expenseRef = database.getReference("expense")

    // --- SAVE / UPDATE METHODS ---

    suspend fun saveProductMaster(master: ProductMaster) {
        masterRef.child(master.id.toString()).setValue(master)
    }

    suspend fun saveProductVariant(variant: ProductVariant) {
        variantRef.child(variant.id.toString()).setValue(variant)
    }

    suspend fun saveTransaction(header: TransactionHeader, items: List<TransactionItem>) {
        transactionHeaderRef.child(header.id.toString()).setValue(header)
        items.forEach { item ->
            val itemId = if (item.id == 0) "${header.id}_${item.variantId}" else item.id.toString()
            transactionItemRef.child(itemId).setValue(item)
        }
    }

    suspend fun saveExpense(expense: Expense) {
        expenseRef.child(expense.id.toString()).setValue(expense)
    }

    suspend fun deleteProductMaster(masterId: Int) {
        masterRef.child(masterId.toString()).removeValue().await()
    }

    suspend fun deleteProductVariant(variantId: Int) {
        variantRef.child(variantId.toString()).removeValue().await()
    }

    suspend fun deleteTransaction(headerId: Int) {
        transactionHeaderRef.child(headerId.toString()).removeValue().await()
    }

    suspend fun deleteExpense(expenseId: Int) {
        expenseRef.child(expenseId.toString()).removeValue().await()
    }

    // --- REALTIME LISTENERS (FOR MULTI-DEVICE SYNC) ---

    fun observeProductMasters(): Flow<List<ProductMaster>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<ProductMaster>()
                for (child in snapshot.children) {
                    try {
                        val item = child.getValue(ProductMaster::class.java)
                        if (item != null) list.add(item)
                    } catch (e: Exception) {
                        Log.e("FirebaseRealtime", "Error parsing ProductMaster: ${e.message}")
                    }
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FirebaseRealtime", "ProductMasters cancelled: ${error.message}")
            }
        }
        masterRef.addValueEventListener(listener)
        awaitClose { masterRef.removeEventListener(listener) }
    }

    fun observeProductVariants(): Flow<List<ProductVariant>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<ProductVariant>()
                for (child in snapshot.children) {
                    try {
                        val item = child.getValue(ProductVariant::class.java)
                        if (item != null) list.add(item)
                    } catch (e: Exception) {
                        Log.e("FirebaseRealtime", "Error parsing ProductVariant: ${e.message}")
                    }
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FirebaseRealtime", "ProductVariants cancelled: ${error.message}")
            }
        }
        variantRef.addValueEventListener(listener)
        awaitClose { variantRef.removeEventListener(listener) }
    }

    fun observeTransactionHeaders(): Flow<List<TransactionHeader>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<TransactionHeader>()
                for (child in snapshot.children) {
                    try {
                        val item = child.getValue(TransactionHeader::class.java)
                        if (item != null) list.add(item)
                    } catch (e: Exception) {
                        Log.e("FirebaseRealtime", "Error parsing TransactionHeader: ${e.message}")
                    }
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FirebaseRealtime", "TransactionHeaders cancelled: ${error.message}")
            }
        }
        transactionHeaderRef.addValueEventListener(listener)
        awaitClose { transactionHeaderRef.removeEventListener(listener) }
    }

    fun observeTransactionItems(): Flow<List<TransactionItem>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<TransactionItem>()
                for (child in snapshot.children) {
                    try {
                        val item = child.getValue(TransactionItem::class.java)
                        if (item != null) list.add(item)
                    } catch (e: Exception) {
                        Log.e("FirebaseRealtime", "Error parsing TransactionItem: ${e.message}")
                    }
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FirebaseRealtime", "TransactionItems cancelled: ${error.message}")
            }
        }
        transactionItemRef.addValueEventListener(listener)
        awaitClose { transactionItemRef.removeEventListener(listener) }
    }

    fun observeExpenses(): Flow<List<Expense>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<Expense>()
                for (child in snapshot.children) {
                    try {
                        val item = child.getValue(Expense::class.java)
                        if (item != null) list.add(item)
                    } catch (e: Exception) {
                        Log.e("FirebaseRealtime", "Error parsing Expense: ${e.message}")
                    }
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FirebaseRealtime", "Expenses cancelled: ${error.message}")
            }
        }
        expenseRef.addValueEventListener(listener)
        awaitClose { expenseRef.removeEventListener(listener) }
    }

    // --- ONE-TIME GET METHODS ---

    suspend fun getAllMasters(): List<ProductMaster> {
        val snapshot = masterRef.get().await()
        return snapshot.children.mapNotNull { it.getValue(ProductMaster::class.java) }
    }

    suspend fun getAllVariants(): List<ProductVariant> {
        val snapshot = variantRef.get().await()
        return snapshot.children.mapNotNull { it.getValue(ProductVariant::class.java) }
    }

    suspend fun getAllTransactions(): List<TransactionHeader> {
        val snapshot = transactionHeaderRef.get().await()
        return snapshot.children.mapNotNull { it.getValue(TransactionHeader::class.java) }
    }

    suspend fun getAllTransactionItems(): List<TransactionItem> {
        val snapshot = transactionItemRef.get().await()
        return snapshot.children.mapNotNull { it.getValue(TransactionItem::class.java) }
    }

    suspend fun getAllExpenses(): List<Expense> {
        val snapshot = expenseRef.get().await()
        return snapshot.children.mapNotNull { it.getValue(Expense::class.java) }
    }
}
