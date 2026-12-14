package com.mehedieh.ventorypro.data.db

/** Read models returned by queries. */

data class ProductListItem(
    val id: Long,
    val name: String,
    val sku: String,
    val barcode: String?,
    val unit: String,
    val qtyMilli: Long,
    val minStockMilli: Long,
    val sellingPrice: Long,
    val avgCost: Long,
    val imagePath: String?,
    val categoryName: String?,
    /** Net stock change over the trend window (signed). */
    val recentDeltaMilli: Long,
) {
    val status: StockStatus
        get() = when {
            qtyMilli <= 0 -> StockStatus.OUT
            qtyMilli <= minStockMilli -> StockStatus.LOW
            else -> StockStatus.IN
        }
}

enum class StockStatus { IN, LOW, OUT }

data class InventoryTotals(
    val productCount: Int,
    val totalQtyMilli: Long,
    /** Σ qty × avgCost / 1000 for positive stock, minor units. */
    val stockValue: Long,
    val retailValue: Long,
    val outCount: Int,
    val lowCount: Int,
)

data class SalesAgg(
    val count: Int,
    val netSales: Long,   // Σ (subtotal - discount)
    val gross: Long,      // Σ total (incl. tax)
    val tax: Long,
    val cogs: Long,
    val paid: Long,
    val discount: Long,
)

data class ReturnsAgg(val amount: Long, val revenue: Long, val cost: Long)

data class MovementCostAgg(val type: String, val qtyMilli: Long, val costTimesMilli: Long)

data class MovementRow(
    val id: Long,
    val productId: Long,
    val productName: String,
    val unit: String,
    val type: String,
    val qtyMilli: Long,
    val unitCost: Long,
    val balanceAfterMilli: Long,
    val refType: String?,
    val refId: Long?,
    val note: String,
    val createdAt: Long,
)

data class PartyBalance(
    val id: Long,
    val name: String,
    val phone: String,
    val docCount: Int,
    val totalAmount: Long,
    val due: Long,
)

data class ProductPerformance(
    val productId: Long,
    val productName: String,
    val unit: String,
    val qtyMilli: Long,
    val revenue: Long,
    val cost: Long,
)

data class CategoryTotal(val name: String?, val total: Long)

data class ExpenseRow(
    val id: Long,
    val categoryId: Long?,
    val categoryName: String?,
    val amount: Long,
    val description: String,
    val date: Long,
    val paymentMethod: String,
)
