package com.example.helmfaras.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "product_master")
data class ProductMaster(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val brand: String,
    val modelName: String
)

@Entity(tableName = "product_variant")
data class ProductVariant(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val masterId: Int, // Foreign key to ProductMaster
    val color: String,
    val size: String,
    val price: Double,
    val costPrice: Double = 0.0, // Harga Modal
    val stock: Int
)

@Entity(tableName = "transaction_header")
data class TransactionHeader(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateTimestamp: Long,
    val totalAmount: Double,
    val paymentMethod: String = "Cash", // "Cash", "QRIS", "Mix", "DP-Cash", "DP-QRIS"
    val cashAmount: Double = 0.0,
    val qrisAmount: Double = 0.0,
    @androidx.room.ColumnInfo(defaultValue = "0") val dpAmount: Double = 0.0,   // DP yang sudah dibayar
    @androidx.room.ColumnInfo(defaultValue = "1") val isPaidOff: Boolean = true  // false = belum lunas
)

@Entity(tableName = "transaction_item")
data class TransactionItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val transactionId: Int, // Foreign key to TransactionHeader
    val variantId: Int, // Reference to keep track, but we store snapshot data too
    val productNameSnapshot: String, // "KYT NFR"
    val variantSnapshot: String, // "Red - L"
    val priceSnapshot: Double,
    val quantity: Int
)

@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "1705622400000") // Provide a default for migrations if needed, or handle via proper migration
    val dateTimestamp: Long,
    val amount: Double,
    val description: String,
    val notes: String? = null,
    val isIncome: Boolean = false, // false = Expense, true = Income
    val paymentMethod: String = "Cash" // "Cash" or "QRIS"
)

data class TopProduct(
    val productName: String,
    val variantName: String,
    val totalQty: Int,
    val totalRevenue: Double
)
