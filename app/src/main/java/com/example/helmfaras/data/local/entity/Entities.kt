package com.example.helmfaras.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "product_master")
data class ProductMaster(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val brand: String = "",
    val modelName: String = ""
)

@Entity(
    tableName = "product_variant",
    indices = [androidx.room.Index(value = ["masterId"])]
)
data class ProductVariant(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val masterId: Int = 0, // Foreign key to ProductMaster
    val color: String = "",
    val size: String = "",
    val price: Double = 0.0,
    val costPrice: Double = 0.0, // Harga Modal
    val stock: Int = 0
)

@Entity(
    tableName = "transaction_header",
    indices = [androidx.room.Index(value = ["dateTimestamp"])]
)
data class TransactionHeader(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateTimestamp: Long = 0L,
    val totalAmount: Double = 0.0,
    val paymentMethod: String = "Cash", // "Cash", "QRIS", "Mix", "DP-Cash", "DP-QRIS"
    val cashAmount: Double = 0.0,
    val qrisAmount: Double = 0.0,
    @androidx.room.ColumnInfo(defaultValue = "0") val dpAmount: Double = 0.0,   // DP yang sudah dibayar
    @androidx.room.ColumnInfo(defaultValue = "1") val isPaidOff: Boolean = true,  // false = belum lunas
    val notes: String? = null,
    val cashierName: String = "Admin",
    @androidx.room.ColumnInfo(defaultValue = "0") val isExchange: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val originalTransactionId: Int = 0
)

@Entity(
    tableName = "transaction_item",
    indices = [androidx.room.Index(value = ["transactionId"])]
)
data class TransactionItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val transactionId: Int = 0, // Foreign key to TransactionHeader
    val variantId: Int = 0, // Reference to keep track, but we store snapshot data too
    val productNameSnapshot: String = "", // "KYT NFR"
    val variantSnapshot: String = "", // "Red - L"
    val priceSnapshot: Double = 0.0,
    val costPriceSnapshot: Double = 0.0,
    val quantity: Int = 0,
    val notes: String? = null
)

@Entity(
    tableName = "expenses",
    indices = [androidx.room.Index(value = ["dateTimestamp"])]
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "1705622400000") // Provide a default for migrations if needed, or handle via proper migration
    val dateTimestamp: Long = 0L,
    val amount: Double = 0.0,
    val description: String = "",
    val notes: String? = null,
    val isIncome: Boolean = false, // false = Expense, true = Income
    val paymentMethod: String = "Cash" // "Cash" or "QRIS"
)

data class TopProduct(
    val variantId: Int,
    val productName: String,
    val variantName: String,
    val totalQty: Int,
    val totalRevenue: Double,
    val totalProfit: Double
)
