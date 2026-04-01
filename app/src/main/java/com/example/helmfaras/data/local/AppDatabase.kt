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
    version = 9,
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

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "helm_shop_database"
                )
                .addMigrations(MIGRATION_8_9)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
