package com.mehedieh.ventorypro.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        CategoryEntity::class, SupplierEntity::class, CustomerEntity::class, ProductEntity::class,
        StockMovementEntity::class, SaleEntity::class, SaleItemEntity::class, PurchaseEntity::class,
        PurchaseItemEntity::class, ReturnEntity::class, PaymentEntity::class,
        ExpenseCategoryEntity::class, ExpenseEntity::class,
    ],
    version = VentoryDatabase.VERSION,
    exportSchema = true,
)
abstract class VentoryDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun productDao(): ProductDao
    abstract fun movementDao(): MovementDao
    abstract fun partyDao(): PartyDao
    abstract fun saleDao(): SaleDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun returnDao(): ReturnDao
    abstract fun paymentDao(): PaymentDao
    abstract fun expenseDao(): ExpenseDao

    companion object {
        const val VERSION = 1
        const val NAME = "ventory.db"

        /**
         * Add explicit migrations here when the schema changes, e.g.
         * `object : Migration(1, 2) { override fun migrate(db) { db.execSQL(...) } }`.
         * Destructive fallback is deliberately NOT enabled: user data must never be wiped.
         */
        val MIGRATIONS: Array<Migration> = emptyArray()
    }
}
