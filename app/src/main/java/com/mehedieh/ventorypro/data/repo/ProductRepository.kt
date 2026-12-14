package com.mehedieh.ventorypro.data.repo

import androidx.room.withTransaction
import com.mehedieh.ventorypro.data.db.CategoryEntity
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.db.ProductEntity
import com.mehedieh.ventorypro.data.db.ProductListItem
import com.mehedieh.ventorypro.data.db.SupplierEntity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.domain.Costing
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class ProductInput(
    val name: String,
    val description: String = "",
    val sku: String = "",
    val barcode: String = "",
    val categoryName: String = "",
    val supplierName: String = "",
    val unit: String = "pcs",
    val purchasePrice: Long = 0,
    val sellingPrice: Long = 0,
    val minStockMilli: Long = 0,
    val imagePath: String? = null,
)

enum class AdjustKind(val label: String) {
    ADD("Add stock"), REMOVE("Remove stock"), DAMAGED("Damaged"), RETURNED("Returned"), COUNT("Stock count")
}

enum class DeleteResult { DELETED, ARCHIVED }

@Singleton
class ProductRepository @Inject constructor(
    private val db: VentoryDatabase,
    private val ledger: StockLedger,
    private val policy: FeaturePolicy,
    private val rules: StockRules,
    private val alerts: StockAlertSink,
) {
    private val dao get() = db.productDao()

    fun observeList(query: String, filter: Int, sort: Int, categoryId: Long?, trendDays: Int = 7): Flow<List<ProductListItem>> {
        val since = System.currentTimeMillis() - trendDays * 86_400_000L
        return dao.observeList(query.trim(), filter, sort, categoryId, since)
    }

    fun observe(id: Long) = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)
    fun observeActive() = dao.observeActive()
    fun observeCategories(): Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    fun observeTotals() = dao.observeTotals()
    fun observeAttention() = dao.observeAttention()
    suspend fun findByBarcode(code: String) = dao.findByBarcode(code.trim())
    suspend fun categoryName(id: Long): String? = db.categoryDao().get(id)?.name

    suspend fun create(input: ProductInput, openingQtyMilli: Long = 0): Long {
        validate(input, openingQtyMilli)
        val limit = policy.maxProducts()
        if (limit != null && dao.activeCount() >= limit) {
            throw VentoryException("The free plan allows up to $limit products. Upgrade to Premium for unlimited products.")
        }
        val id = db.withTransaction {
            val sku = input.sku.trim().ifEmpty { generateSku(input.name) }
            ensureUnique(sku, input.barcode.trim().ifEmpty { null }, excludeId = null)
            val now = System.currentTimeMillis()
            val product = ProductEntity(
                name = input.name.trim(), description = input.description.trim(), sku = sku,
                barcode = input.barcode.trim().ifEmpty { null },
                categoryId = categoryIdFor(input.categoryName), supplierId = supplierIdFor(input.supplierName),
                unit = input.unit.trim().ifEmpty { "pcs" }, purchasePrice = input.purchasePrice,
                sellingPrice = input.sellingPrice, avgCost = input.purchasePrice, qtyMilli = 0,
                minStockMilli = input.minStockMilli, imagePath = input.imagePath, createdAt = now, updatedAt = now,
            )
            val newId = dao.insert(product)
            if (openingQtyMilli > 0) {
                ledger.move(
                    product.copy(id = newId), openingQtyMilli, input.purchasePrice, MovementType.OPENING,
                    allowNegative = false, note = "Opening stock", newAvg = input.purchasePrice,
                )
            }
            newId
        }
        alerts.onStockChanged(listOf(id))
        return id
    }

    suspend fun update(id: Long, input: ProductInput) {
        validate(input, 0)
        db.withTransaction {
            val cur = dao.get(id) ?: throw VentoryException("Product not found")
            val sku = input.sku.trim().ifEmpty { cur.sku }
            val barcode = input.barcode.trim().ifEmpty { null }
            ensureUnique(sku, barcode, excludeId = id)
            dao.update(
                cur.copy(
                    name = input.name.trim(), description = input.description.trim(), sku = sku, barcode = barcode,
                    categoryId = categoryIdFor(input.categoryName), supplierId = supplierIdFor(input.supplierName),
                    unit = input.unit.trim().ifEmpty { "pcs" }, purchasePrice = input.purchasePrice,
                    sellingPrice = input.sellingPrice, minStockMilli = input.minStockMilli,
                    // If the product has never had a cost basis, adopt the entered purchase price.
                    avgCost = if (cur.avgCost == 0L) input.purchasePrice else cur.avgCost,
                    imagePath = input.imagePath, updatedAt = System.currentTimeMillis(),
                )
            )
        }
        alerts.onStockChanged(listOf(id))
    }

    /** Products with transaction history are archived (hidden) rather than deleted, preserving the audit trail. */
    suspend fun delete(id: Long): DeleteResult = db.withTransaction {
        val p = dao.get(id) ?: throw VentoryException("Product not found")
        if (db.movementDao().nonOpeningCount(id) > 0) {
            dao.update(p.copy(archived = true, barcode = null, sku = "${p.sku}~${p.id}", updatedAt = System.currentTimeMillis()))
            DeleteResult.ARCHIVED
        } else {
            db.movementDao().deleteForProduct(id)
            dao.deleteById(id)
            DeleteResult.DELETED
        }
    }

    suspend fun adjust(id: Long, kind: AdjustKind, qtyMilli: Long, unitCost: Long?, note: String) {
        if (qtyMilli < 0 || (kind != AdjustKind.COUNT && qtyMilli == 0L)) throw VentoryException("Enter a quantity greater than zero")
        val allowNeg = rules.allowNegativeStock()
        db.withTransaction {
            val p = dao.get(id) ?: throw VentoryException("Product not found")
            val baseCost = if (p.avgCost > 0) p.avgCost else p.purchasePrice
            when (kind) {
                AdjustKind.ADD -> {
                    val cost = unitCost ?: baseCost
                    ledger.move(p, qtyMilli, cost, MovementType.ADJUST_IN, allowNeg, note = note,
                        newAvg = Costing.receive(p.qtyMilli, p.avgCost, qtyMilli, cost))
                }
                AdjustKind.RETURNED -> ledger.move(p, qtyMilli, baseCost, MovementType.RETURN_IN, allowNeg, note = note,
                    newAvg = Costing.receive(p.qtyMilli, p.avgCost, qtyMilli, baseCost))
                AdjustKind.REMOVE -> ledger.move(p, -qtyMilli, baseCost, MovementType.ADJUST_OUT, allowNeg, note = note)
                AdjustKind.DAMAGED -> ledger.move(p, -qtyMilli, baseCost, MovementType.DAMAGED, allowNeg, note = note)
                AdjustKind.COUNT -> {
                    val delta = qtyMilli - p.qtyMilli
                    if (delta == 0L) throw VentoryException("Counted quantity matches current stock")
                    val label = note.ifBlank { "Stock count correction" }
                    if (delta > 0) ledger.move(p, delta, baseCost, MovementType.ADJUST_IN, true, note = label,
                        newAvg = Costing.receive(p.qtyMilli, p.avgCost, delta, baseCost))
                    else ledger.move(p, delta, baseCost, MovementType.ADJUST_OUT, true, note = label)
                }
            }
        }
        alerts.onStockChanged(listOf(id))
    }

    suspend fun addCategory(name: String): Long {
        val n = name.trim()
        if (n.isEmpty()) throw VentoryException("Category name is required")
        db.categoryDao().findByName(n)?.let { return it.id }
        return db.categoryDao().insert(CategoryEntity(name = n))
    }

    suspend fun renameCategory(c: CategoryEntity, name: String) {
        val n = name.trim()
        if (n.isEmpty()) throw VentoryException("Category name is required")
        val existing = db.categoryDao().findByName(n)
        if (existing != null && existing.id != c.id) throw VentoryException("A category named \"$n\" already exists")
        db.categoryDao().update(c.copy(name = n))
    }

    suspend fun deleteCategory(c: CategoryEntity) = db.categoryDao().delete(c)

    private fun validate(input: ProductInput, opening: Long) {
        if (input.name.isBlank()) throw VentoryException("Product name is required")
        if (input.name.length > 120) throw VentoryException("Product name is too long")
        if (input.purchasePrice < 0 || input.sellingPrice < 0) throw VentoryException("Prices cannot be negative")
        if (input.minStockMilli < 0) throw VentoryException("Minimum stock cannot be negative")
        if (opening < 0) throw VentoryException("Opening quantity cannot be negative")
        if (input.sku.length > 40) throw VentoryException("SKU is too long")
    }

    private suspend fun ensureUnique(sku: String, barcode: String?, excludeId: Long?) {
        dao.findBySku(sku)?.let { if (it.id != excludeId) throw VentoryException("SKU \"$sku\" is already used by ${it.name}") }
        if (barcode != null) dao.findByBarcode(barcode)?.let {
            if (it.id != excludeId) throw VentoryException("Barcode is already assigned to ${it.name}")
        }
    }

    private suspend fun generateSku(name: String): String {
        val letters = name.uppercase().filter { it in 'A'..'Z' }.take(3).padEnd(3, 'X')
        val year = LocalDate.now().year
        var n = (dao.maxId() ?: 0) + 1
        while (true) {
            val sku = "$letters-$year-${n.toString().padStart(3, '0')}"
            if (dao.findBySku(sku) == null) return sku
            n++
        }
    }

    private suspend fun categoryIdFor(name: String): Long? {
        val n = name.trim()
        if (n.isEmpty()) return null
        return db.categoryDao().findByName(n)?.id ?: db.categoryDao().insert(CategoryEntity(name = n))
    }

    private suspend fun supplierIdFor(name: String): Long? {
        val n = name.trim()
        if (n.isEmpty()) return null
        return db.partyDao().findSupplierByName(n)?.id ?: db.partyDao().insertSupplier(SupplierEntity(name = n))
    }
}
