package com.mehedieh.ventorypro.data.repo

import androidx.room.withTransaction
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.db.PartyType
import com.mehedieh.ventorypro.data.db.PaymentEntity
import com.mehedieh.ventorypro.data.db.PurchaseEntity
import com.mehedieh.ventorypro.data.db.PurchaseItemEntity
import com.mehedieh.ventorypro.data.db.ReturnEntity
import com.mehedieh.ventorypro.data.db.ReturnKind
import com.mehedieh.ventorypro.data.db.SupplierEntity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.domain.Costing
import javax.inject.Inject
import javax.inject.Singleton

data class PurchaseInput(
    val supplierId: Long?,
    val newSupplierName: String = "",
    val date: Long,
    /** unitPrice here is the supplier's unit cost. */
    val lines: List<LineInput>,
    val extraCost: Long,
    val paid: Long,
    val paymentMethod: String,
    val note: String = "",
    val refPrefix: String = "PO-",
)

@Singleton
class PurchaseRepository @Inject constructor(
    private val db: VentoryDatabase,
    private val ledger: StockLedger,
    private val rules: StockRules,
    private val alerts: StockAlertSink,
) {
    private val dao get() = db.purchaseDao()

    fun observeList(start: Long, end: Long, supplierId: Long?, query: String) = dao.observeList(start, end, supplierId, query.trim())
    fun observe(id: Long) = dao.observe(id)
    fun observeItems(id: Long) = dao.observeItems(id)
    fun observePayments(id: Long) = db.paymentDao().observeFor(REF_PURCHASE, id)
    fun observeReturns(id: Long) = db.returnDao().observeFor(ReturnKind.PURCHASE, id)

    suspend fun create(input: PurchaseInput): Long {
        if (input.lines.isEmpty()) throw VentoryException("Add at least one product")
        if (input.lines.any { it.qtyMilli <= 0 }) throw VentoryException("Quantities must be greater than zero")
        if (input.lines.any { it.unitPrice < 0 } || input.extraCost < 0 || input.paid < 0) throw VentoryException("Amounts cannot be negative")
        val subtotal = input.lines.sumOf { Costing.value(it.qtyMilli, it.unitPrice) }
        val total = subtotal + input.extraCost
        if (input.paid > total) throw VentoryException("Paid amount is more than the purchase total")
        val landed = Costing.landedUnitCosts(input.lines.map { it.qtyMilli to it.unitPrice }, input.extraCost)

        val id = db.withTransaction {
            var supplierId = input.supplierId
            var supplierName = ""
            if (supplierId != null) {
                supplierName = db.partyDao().supplier(supplierId)?.name ?: throw VentoryException("Supplier not found")
            } else if (input.newSupplierName.isNotBlank()) {
                val n = input.newSupplierName.trim()
                supplierId = db.partyDao().findSupplierByName(n)?.id ?: db.partyDao().insertSupplier(SupplierEntity(name = n))
                supplierName = n
            }
            val refNo = nextRef(input.refPrefix)
            val pid = dao.insert(
                PurchaseEntity(refNo = refNo, supplierId = supplierId, supplierName = supplierName, date = input.date,
                    subtotal = subtotal, extraCost = input.extraCost, total = total, paid = input.paid,
                    paymentMethod = input.paymentMethod, note = input.note.trim())
            )
            val items = input.lines.mapIndexed { i, line ->
                val p = db.productDao().get(line.productId) ?: throw VentoryException("Product not found")
                if (p.archived) throw VentoryException("${p.name} is archived")
                val cost = landed[i]
                ledger.move(p, line.qtyMilli, cost, MovementType.PURCHASE, true, REF_PURCHASE, pid, refNo, input.date,
                    newAvg = Costing.receive(p.qtyMilli, p.avgCost, line.qtyMilli, cost)) { it.copy(purchasePrice = line.unitPrice) }
                PurchaseItemEntity(purchaseId = pid, productId = p.id, productName = p.name, unit = p.unit,
                    qtyMilli = line.qtyMilli, unitCost = line.unitPrice, landedUnitCost = cost,
                    lineTotal = Costing.value(line.qtyMilli, line.unitPrice))
            }
            dao.insertItems(items)
            if (input.paid > 0) {
                db.paymentDao().insert(PaymentEntity(partyType = PartyType.SUPPLIER, partyId = supplierId, refType = REF_PURCHASE,
                    refId = pid, amount = input.paid, method = input.paymentMethod, date = input.date, note = "Payment at purchase"))
            }
            pid
        }
        alerts.onStockChanged(input.lines.map { it.productId })
        return id
    }

    suspend fun cancel(id: Long) {
        val allowNeg = rules.allowNegativeStock()
        val touched = db.withTransaction {
            val doc = dao.get(id) ?: throw VentoryException("Purchase not found")
            if (doc.status == DocStatus.CANCELLED) throw VentoryException("Purchase is already cancelled")
            val items = dao.items(id)
            items.forEach { item ->
                val remaining = item.qtyMilli - item.returnedQtyMilli
                if (remaining > 0) {
                    val p = db.productDao().get(item.productId) ?: return@forEach
                    ledger.move(p, -remaining, item.landedUnitCost, MovementType.PURCHASE_CANCEL, allowNeg, REF_PURCHASE, id,
                        "Cancelled ${doc.refNo}", newAvg = Costing.unreceive(p.qtyMilli, p.avgCost, remaining, item.landedUnitCost))
                }
            }
            if (doc.paid != 0L) {
                db.paymentDao().insert(PaymentEntity(partyType = PartyType.SUPPLIER, partyId = doc.supplierId, refType = REF_PURCHASE,
                    refId = id, amount = -doc.paid, method = doc.paymentMethod, date = System.currentTimeMillis(), note = "Refund on cancellation"))
            }
            dao.update(doc.copy(status = DocStatus.CANCELLED, paid = 0))
            items.map { it.productId }
        }
        alerts.onStockChanged(touched)
    }

    suspend fun returnItem(purchaseId: Long, itemId: Long, qtyMilli: Long, note: String, date: Long = System.currentTimeMillis()) {
        if (qtyMilli <= 0) throw VentoryException("Return quantity must be greater than zero")
        val allowNeg = rules.allowNegativeStock()
        val productId = db.withTransaction {
            val doc = dao.get(purchaseId) ?: throw VentoryException("Purchase not found")
            if (doc.status != DocStatus.ACTIVE) throw VentoryException("Cancelled purchases cannot be returned")
            val item = dao.item(itemId)?.takeIf { it.purchaseId == purchaseId } ?: throw VentoryException("Item not found")
            val returnable = item.qtyMilli - item.returnedQtyMilli
            if (qtyMilli > returnable) throw VentoryException("Only ${Qty.format(returnable)} can be returned")
            val p = db.productDao().get(item.productId) ?: throw VentoryException("Product not found")
            // Goods leave at current average cost; supplier credits the invoiced unit price.
            val cost = Costing.value(qtyMilli, p.avgCost)
            val credit = Costing.value(qtyMilli, item.unitCost)
            ledger.move(p, -qtyMilli, p.avgCost, MovementType.PURCHASE_RETURN, allowNeg, REF_PURCHASE, purchaseId,
                note.ifBlank { "Return to supplier ${doc.refNo}" }, date)
            dao.updateItem(item.copy(returnedQtyMilli = item.returnedQtyMilli + qtyMilli))
            db.returnDao().insert(ReturnEntity(kind = ReturnKind.PURCHASE, refId = purchaseId, itemId = itemId,
                productId = item.productId, qtyMilli = qtyMilli, amount = credit, revenueAmount = credit, cost = cost,
                date = date, note = note))
            val returned = doc.returnedAmount + credit
            val excess = doc.paid - (doc.total - returned).coerceAtLeast(0)
            var paid = doc.paid
            if (excess > 0) {
                db.paymentDao().insert(PaymentEntity(partyType = PartyType.SUPPLIER, partyId = doc.supplierId, refType = REF_PURCHASE,
                    refId = purchaseId, amount = -excess, method = doc.paymentMethod, date = date, note = "Supplier refund for returned goods"))
                paid -= excess
            }
            dao.update(doc.copy(returnedAmount = returned, paid = paid))
            item.productId
        }
        alerts.onStockChanged(listOf(productId))
    }

    suspend fun recordPayment(purchaseId: Long, amount: Long, method: String, date: Long, note: String) {
        if (amount <= 0) throw VentoryException("Payment must be greater than zero")
        db.withTransaction {
            val doc = dao.get(purchaseId) ?: throw VentoryException("Purchase not found")
            if (doc.status != DocStatus.ACTIVE) throw VentoryException("Purchase is cancelled")
            val due = (doc.total - doc.returnedAmount - doc.paid).coerceAtLeast(0)
            if (amount > due) throw VentoryException("Payment exceeds the amount due")
            db.paymentDao().insert(PaymentEntity(partyType = PartyType.SUPPLIER, partyId = doc.supplierId, refType = REF_PURCHASE,
                refId = purchaseId, amount = amount, method = method, date = date, note = note))
            dao.update(doc.copy(paid = doc.paid + amount))
        }
    }

    private suspend fun nextRef(prefix: String): String {
        var n = dao.maxId() + 1
        while (true) {
            val ref = prefix + n.toString().padStart(6, '0')
            if (dao.countRef(ref) == 0) return ref
            n++
        }
    }
}
