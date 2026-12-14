package com.mehedieh.ventorypro.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/* Money fields are Long minor units; quantity fields are Long milli-units. */

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "suppliers", indices = [Index("name")])
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "customers", indices = [Index("name")])
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["sku"], unique = true),
        Index(value = ["barcode"], unique = true),
        Index("categoryId"), Index("supplierId"), Index("name"), Index("archived"),
    ],
    foreignKeys = [
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(SupplierEntity::class, ["id"], ["supplierId"], onDelete = ForeignKey.SET_NULL),
    ],
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val sku: String,
    val barcode: String? = null,
    val categoryId: Long? = null,
    val supplierId: Long? = null,
    val unit: String = "pcs",
    /** Last/standard purchase price per unit. */
    val purchasePrice: Long = 0,
    val sellingPrice: Long = 0,
    /** Weighted-average cost per unit; drives valuation and COGS. */
    val avgCost: Long = 0,
    val qtyMilli: Long = 0,
    val minStockMilli: Long = 0,
    val imagePath: String? = null,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

object MovementType {
    const val OPENING = "OPENING"
    const val PURCHASE = "PURCHASE"
    const val PURCHASE_RETURN = "PURCHASE_RETURN"
    const val PURCHASE_CANCEL = "PURCHASE_CANCEL"
    const val SALE = "SALE"
    const val SALE_RETURN = "SALE_RETURN"
    const val SALE_CANCEL = "SALE_CANCEL"
    const val ADJUST_IN = "ADJUST_IN"
    const val ADJUST_OUT = "ADJUST_OUT"
    const val DAMAGED = "DAMAGED"
    const val RETURN_IN = "RETURN_IN"

    fun label(t: String) = when (t) {
        OPENING -> "Opening stock"
        PURCHASE -> "Purchase"
        PURCHASE_RETURN -> "Purchase return"
        PURCHASE_CANCEL -> "Purchase cancelled"
        SALE -> "Sale"
        SALE_RETURN -> "Sale return"
        SALE_CANCEL -> "Sale cancelled"
        ADJUST_IN -> "Stock added"
        ADJUST_OUT -> "Stock removed"
        DAMAGED -> "Damaged"
        RETURN_IN -> "Returned stock"
        else -> t
    }
}

@Entity(
    tableName = "stock_movements",
    indices = [Index("productId"), Index("createdAt"), Index(value = ["refType", "refId"])],
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val type: String,
    /** Signed: positive adds stock, negative removes it. */
    val qtyMilli: Long,
    /** Cost per unit used for this movement (minor units). */
    val unitCost: Long,
    val balanceAfterMilli: Long,
    val refType: String? = null,
    val refId: Long? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

object DocStatus {
    const val ACTIVE = "ACTIVE"
    const val CANCELLED = "CANCELLED"
}

@Entity(
    tableName = "sales",
    indices = [Index(value = ["invoiceNo"], unique = true), Index("date"), Index("customerId"), Index("status")],
    foreignKeys = [ForeignKey(CustomerEntity::class, ["id"], ["customerId"], onDelete = ForeignKey.SET_NULL)],
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNo: String,
    val customerId: Long? = null,
    val customerName: String = "",
    val date: Long,
    val subtotal: Long,
    val discount: Long,
    val taxRateBp: Int,
    val tax: Long,
    val total: Long,
    val paid: Long,
    val paymentMethod: String,
    /** Cost of goods sold at the time of sale (weighted average). */
    val cogs: Long,
    val returnedAmount: Long = 0,
    val status: String = DocStatus.ACTIVE,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sale_items",
    indices = [Index("saleId"), Index("productId")],
    foreignKeys = [ForeignKey(SaleEntity::class, ["id"], ["saleId"], onDelete = ForeignKey.CASCADE)],
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val productId: Long,
    val productName: String,
    val unit: String,
    val qtyMilli: Long,
    val unitPrice: Long,
    val unitCost: Long,
    val lineTotal: Long,
    val returnedQtyMilli: Long = 0,
)

@Entity(
    tableName = "purchases",
    indices = [Index(value = ["refNo"], unique = true), Index("date"), Index("supplierId"), Index("status")],
    foreignKeys = [ForeignKey(SupplierEntity::class, ["id"], ["supplierId"], onDelete = ForeignKey.SET_NULL)],
)
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val refNo: String,
    val supplierId: Long? = null,
    val supplierName: String = "",
    val date: Long,
    val subtotal: Long,
    /** Freight, customs, handling — capitalised into product cost. */
    val extraCost: Long,
    val total: Long,
    val paid: Long,
    val paymentMethod: String,
    val returnedAmount: Long = 0,
    val status: String = DocStatus.ACTIVE,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "purchase_items",
    indices = [Index("purchaseId"), Index("productId")],
    foreignKeys = [ForeignKey(PurchaseEntity::class, ["id"], ["purchaseId"], onDelete = ForeignKey.CASCADE)],
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val productId: Long,
    val productName: String,
    val unit: String,
    val qtyMilli: Long,
    val unitCost: Long,
    /** unitCost + allocated share of extraCost. */
    val landedUnitCost: Long,
    val lineTotal: Long,
    val returnedQtyMilli: Long = 0,
)

object ReturnKind {
    const val SALE = "SALE"
    const val PURCHASE = "PURCHASE"
}

@Entity(tableName = "returns", indices = [Index("date"), Index(value = ["kind", "refId"]), Index("productId")])
data class ReturnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val refId: Long,
    val itemId: Long,
    val productId: Long,
    val qtyMilli: Long,
    /** Amount credited to the customer / by the supplier (incl. tax for sales). */
    val amount: Long,
    /** Sale returns: revenue reversed (excl. tax). Purchase returns: equal to amount. */
    val revenueAmount: Long,
    /** Inventory cost value of the returned goods. */
    val cost: Long,
    val date: Long,
    val note: String = "",
)

object PartyType {
    const val CUSTOMER = "CUSTOMER"
    const val SUPPLIER = "SUPPLIER"
}

@Entity(tableName = "payments", indices = [Index(value = ["partyType", "partyId"]), Index(value = ["refType", "refId"]), Index("date")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyType: String,
    val partyId: Long?,
    val refType: String,
    val refId: Long,
    /** Positive: money received from customer / paid to supplier. Negative: refund. */
    val amount: Long,
    val method: String,
    val date: Long,
    val note: String = "",
)

@Entity(tableName = "expense_categories", indices = [Index(value = ["name"], unique = true)])
data class ExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "expenses",
    indices = [Index("date"), Index("categoryId")],
    foreignKeys = [ForeignKey(ExpenseCategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL)],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long?,
    val amount: Long,
    val description: String,
    val date: Long,
    val paymentMethod: String,
    val createdAt: Long = System.currentTimeMillis(),
)
