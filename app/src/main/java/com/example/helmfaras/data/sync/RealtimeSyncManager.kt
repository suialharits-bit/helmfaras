package com.example.helmfaras.data.sync

import android.util.Log
import com.example.helmfaras.data.repository.FirebaseRealtimeRepository
import com.example.helmfaras.data.repository.HelmRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class RealtimeSyncManager(
    private val helmRepository: HelmRepository,
    private val firebaseRealtimeRepository: FirebaseRealtimeRepository,
    private val externalScope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {

    fun startSync() {
        // 1. Sync Product Masters
        externalScope.launch {
            firebaseRealtimeRepository.observeProductMasters()
                .catch { e -> Log.e("SyncManager", "Error in master sync", e) }
                .collectLatest { remoteMasters ->
                    val localMasterIds = helmRepository.getAllMasters().map { it.id }.toSet()
                    remoteMasters.filter { it.id !in localMasterIds }.forEach { master ->
                        try {
                            helmRepository.addProductMaster(master)
                        } catch (e: Exception) {
                            Log.e("SyncManager", "Insert master error: ${e.message}")
                        }
                    }
                }
        }

        // 2. Sync Product Variants
        externalScope.launch {
            firebaseRealtimeRepository.observeProductVariants()
                .catch { e -> Log.e("SyncManager", "Error in variant sync", e) }
                .collectLatest { remoteVariants ->
                    val localVariantIds = helmRepository.getAllVariants().map { it.id }.toSet()
                    remoteVariants.filter { it.id !in localVariantIds }.forEach { variant ->
                        try {
                            helmRepository.addProductVariant(variant)
                        } catch (e: Exception) {
                            Log.e("SyncManager", "Insert variant error: ${e.message}")
                        }
                    }
                }
        }

        // 3. Sync Transaction Headers & Items
        externalScope.launch {
            firebaseRealtimeRepository.observeTransactionHeaders()
                .catch { e -> Log.e("SyncManager", "Error in header sync", e) }
                .collectLatest { remoteHeaders ->
                    val localHeaderIds = helmRepository.getAllTransactions().map { it.id }.toSet()
                    val newHeaders = remoteHeaders.filter { it.id !in localHeaderIds }
                    if (newHeaders.isNotEmpty()) {
                        val remoteItems = try {
                            firebaseRealtimeRepository.getAllTransactionItems()
                        } catch (e: Exception) {
                            emptyList()
                        }
                        newHeaders.forEach { header ->
                            try {
                                val items = remoteItems.filter { it.transactionId == header.id }
                                helmRepository.saveTransaction(header, items)
                            } catch (e: Exception) {
                                Log.e("SyncManager", "Insert header error: ${e.message}")
                            }
                        }
                    }
                }
        }

        // 4. Sync Expenses
        externalScope.launch {
            firebaseRealtimeRepository.observeExpenses()
                .catch { e -> Log.e("SyncManager", "Error in expense sync", e) }
                .collectLatest { remoteExpenses ->
                    val localExpenseIds = helmRepository.getAllExpenses().map { it.id }.toSet()
                    remoteExpenses.filter { it.id !in localExpenseIds }.forEach { expense ->
                        try {
                            helmRepository.addExpense(expense)
                        } catch (e: Exception) {
                            Log.e("SyncManager", "Insert expense error: ${e.message}")
                        }
                    }
                }
        }
    }
}
