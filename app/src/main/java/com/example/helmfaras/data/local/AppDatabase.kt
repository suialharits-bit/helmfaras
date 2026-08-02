package com.example.helmfaras.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.helmfaras.data.local.dao.ProductDao
import com.example.helmfaras.data.local.dao.TransactionDao
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.data.local.entity.TransactionItem
import com.example.helmfaras.data.local.entity.Expense
import com.example.helmfaras.data.local.dao.ExpenseDao

@Database(
    entities = [ProductMaster::class, ProductVariant::class, TransactionHeader::class, TransactionItem::class, Expense::class],
    version = 15,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun transactionDao(): TransactionDao
    abstract fun expenseDao(): ExpenseDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        // Migrasi aman: hanya menambah kolom baru, data lama tetap aman
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transaction_header ADD COLUMN dpAmount REAL NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE transaction_header ADD COLUMN isPaidOff INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transaction_header ADD COLUMN notes TEXT")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transaction_item ADD COLUMN costPriceSnapshot REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transaction_header ADD COLUMN cashierName TEXT NOT NULL DEFAULT 'Admin'")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE INDEX IF NOT EXISTS index_product_variant_masterId ON product_variant(masterId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_header_dateTimestamp ON transaction_header(dateTimestamp)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_item_transactionId ON transaction_item(transactionId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_dateTimestamp ON expenses(dateTimestamp)")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transaction_header ADD COLUMN isExchange INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE transaction_header ADD COLUMN originalTransactionId INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transaction_item ADD COLUMN notes TEXT")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "helm_shop_database"
                )
                .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
