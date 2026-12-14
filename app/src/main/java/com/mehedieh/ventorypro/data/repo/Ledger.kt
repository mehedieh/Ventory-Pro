package com.mehedieh.ventorypro.data.repo

import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.ProductEntity
import com.mehedieh.ventorypro.data.db.StockMovementEntity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** User-facing validation / business-rule failure. */
class VentoryException(message: String) : Exception(message)

/** Receives product ids whose stock changed after a committed transaction. */
fun interface StockAlertSink {
    suspend fun onStockChanged(productIds: Collection<Long>)
}

/** Free-tier limits. `null` means unlimited. */
interface FeaturePolicy {
    suspend fun maxProducts(): Int?
}

/** Supplies the negative-stock rule (kept separate so tests need no DataStore). */
fun interface StockRules {
    suspend fun allowNegativeStock(): Boolean
}

/**
 * The only place product quantities change. Every call writes the product and an audit
 * movement; callers must already be inside a database transaction.
 */
@Singleton
class StockLedger @Inject constructor(private val db: VentoryDatabase) {

    suspend fun move(
        product: ProductEntity,
        deltaMilli: Long,
        unitCost: Long,
        type: String,
        allowNegative: Boolean,
        refType: String? = null,
        refId: Long? = null,
        note: String = "",
        at: Long = System.currentTimeMillis(),
        newAvg: Long = product.avgCost,
        transform: (ProductEntity) -> ProductEntity = { it },
    ): ProductEntity {
        require(deltaMilli != 0L) { "Stock movement must change quantity" }
        val newQty = product.qtyMilli + deltaMilli
        if (deltaMilli < 0 && newQty < 0 && !allowNegative) {
            throw VentoryException(
                "Not enough stock for ${product.name}: ${Qty.format(product.qtyMilli)} ${product.unit} available"
            )
        }
        val updated = transform(product.copy(qtyMilli = newQty, avgCost = newAvg, updatedAt = System.currentTimeMillis()))
        db.productDao().update(updated)
        db.movementDao().insert(
            StockMovementEntity(
                productId = product.id, type = type, qtyMilli = deltaMilli, unitCost = unitCost,
                balanceAfterMilli = newQty, refType = refType, refId = refId, note = note, createdAt = at,
            )
        )
        return updated
    }
}
