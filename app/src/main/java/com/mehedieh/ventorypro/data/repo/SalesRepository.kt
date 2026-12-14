package com.mehedieh.ventorypro.data.repo

import androidx.room.withTransaction
import com.mehedieh.ventorypro.data.db.CustomerEntity
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.db.PartyType
import com.mehedieh.ventorypro.data.db.PaymentEntity
import com.mehedieh.ventorypro.data.db.ReturnEntity
import com.mehedieh.ventorypro.data.db.ReturnKind
import com.mehedieh.ventorypro.data.db.SaleEntity
import com.mehedieh.ventorypro.data.db.SaleItemEntity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.domain.Costing
import com.mehedieh.ventorypro.domain.SaleMath
import javax.inject.Inject
import javax.inject.Singleton

data class LineInput(val productId: Long, val qtyMilli: Long, val unitPrice: Long)

data class SaleInput(
    val customerId: Long?,
    val newCustomerName: String = "",
    val date: Long,
    val lines: List<LineInput>,
    val discount: Long,
    val taxRateBp: Int,
    val paid: Long,
    val paymentMethod: String,
    val note: String = "",
    val invoicePrefix: String = "INV-",
)

const val REF_SALE = "SALE"
const val REF_PURCHASE = "PURCHASE"

@Singleton
class SalesRepository @Inject constructor(
    private val db: VentoryDatabase,
    private val ledger: StockLedger,
    private val rules: StockRules,
    private val alerts: StockAlertSink,
) {
    private val dao get() = db.saleDao()

    fun observeList(start: Long, end: Long, customerId: Long?, query: String) = dao.observeList(start, end, customerId, query.trim())
    fun observe(id: Long) = dao.observe(id)
    fun observeItems(id: Long) = dao.observeItems(id)
    fun observePayments(id: Long) = db.paymentDao().observeFor(REF_SALE, id)
    fun observeReturns(id: Long) = db.returnDao().observeFor(ReturnKind.SALE, id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun items(id: Long) = dao.items(id)

    suspend fun create(input: SaleInput): Long {
        if (input.lines.isEmpty()) throw VentoryException("Add at least one product")
        if (input.lines.any { it.qtyMilli <= 0 }) throw VentoryException("Quantities must be greater than zero")
        if (input.lines.any { it.unitPrice < 0 }) throw VentoryException("Prices cannot be negative")
        if (input.discount < 0 || input.paid < 0) throw VentoryException("Amounts cannot be negative")
        if (input.taxRateBp !in 0..10_000) throw VentoryException("Tax rate must be between 0% and 100%")
        val allowNeg = rules.allowNegativeStock()
        val totals = SaleMath.totals(input.lines.map { it.qtyMilli to it.unitPrice }, input.discount, input.taxRateBp)
        if (input.paid > totals.total) throw VentoryException("Paid amount is more than the invoice total")

        val saleId = db.withTransaction {
            var customerId = input.customerId
            var customerName = ""
            if (customerId != null) {
                customerName = db.partyDao().customer(customerId)?.name ?: throw VentoryException("Customer not found")
            } else if (input.newCustomerName.isNotBlank()) {
                val n = input.newCustomerName.trim()
                val existing = db.partyDao().findCustomerByName(n)
                customerId = existing?.id ?: db.partyDao().insertCustomer(CustomerEntity(name = n))
                customerName = n
            }
            val invoiceNo = nextInvoiceNo(input.invoicePrefix)
            val id = dao.insert(
                SaleEntity(
                    invoiceNo = invoiceNo, customerId = customerId, customerName = customerName, date = input.date,
                    subtotal = totals.subtotal, discount = totals.discount, taxRateBp = input.taxRateBp,
                    tax = totals.tax, total = totals.total, paid = input.paid, paymentMethod = input.paymentMethod,
                    cogs = 0, note = input.note.trim(),
                )
            )
            var cogs = 0L
            val items = input.lines.map { line ->
                val p = db.productDao().get(line.productId) ?: throw VentoryException("Product not found")
                if (p.archived) throw VentoryException("${p.name} is archived")
                val cost = p.avgCost
                ledger.move(p, -line.qtyMilli, cost, MovementType.SALE, allowNeg, REF_SALE, id, invoiceNo, input.date)
                cogs += Costing.value(line.qtyMilli, cost)
                SaleItemEntity(
                    saleId = id, productId = p.id, productName = p.name, unit = p.unit, qtyMilli = line.qtyMilli,
                    unitPrice = line.unitPrice, unitCost = cost, lineTotal = Costing.value(line.qtyMilli, line.unitPrice),
                )
            }
            dao.insertItems(items)
            dao.update(dao.get(id)!!.copy(cogs = cogs))
            if (input.paid > 0) {
                db.paymentDao().insert(
                    PaymentEntity(partyType = PartyType.CUSTOMER, partyId = customerId, refType = REF_SALE, refId = id,
                        amount = input.paid, method = input.paymentMethod, date = input.date, note = "Payment at sale")
                )
            }
            id
        }
        alerts.onStockChanged(input.lines.map { it.productId })
        return saleId
    }

    suspend fun cancel(id: Long) {
        val touched = db.withTransaction {
            val s = dao.get(id) ?: throw VentoryException("Sale not found")
            if (s.status == DocStatus.CANCELLED) throw VentoryException("Sale is already cancelled")
            val items = dao.items(id)
            items.forEach { item ->
                val remaining = item.qtyMilli - item.returnedQtyMilli
                if (remaining > 0) {
                    val p = db.productDao().get(item.productId) ?: return@forEach
                    ledger.move(p, remaining, item.unitCost, MovementType.SALE_CANCEL, true, REF_SALE, id,
                        "Cancelled ${s.invoiceNo}", newAvg = Costing.receive(p.qtyMilli, p.avgCost, remaining, item.unitCost))
                }
            }
            if (s.paid != 0L) {
                db.paymentDao().insert(
                    PaymentEntity(partyType = PartyType.CUSTOMER, partyId = s.customerId, refType = REF_SALE, refId = id,
                        amount = -s.paid, method = s.paymentMethod, date = System.currentTimeMillis(), note = "Refund on cancellation")
                )
            }
            dao.update(s.copy(status = DocStatus.CANCELLED, paid = 0))
            items.map { it.productId }
        }
        alerts.onStockChanged(touched)
    }

    suspend fun returnItem(saleId: Long, itemId: Long, qtyMilli: Long, note: String, date: Long = System.currentTimeMillis()) {
        if (qtyMilli <= 0) throw VentoryException("Return quantity must be greater than zero")
        val productId = db.withTransaction {
            val s = dao.get(saleId) ?: throw VentoryException("Sale not found")
            if (s.status != DocStatus.ACTIVE) throw VentoryException("Cancelled sales cannot be returned")
            val item = dao.item(itemId)?.takeIf { it.saleId == saleId } ?: throw VentoryException("Item not found")
            val returnable = item.qtyMilli - item.returnedQtyMilli
            if (qtyMilli > returnable) throw VentoryException("Only ${com.mehedieh.ventorypro.core.Qty.format(returnable)} can be returned")
            val (credit, revenue) = SaleMath.returnCredit(qtyMilli, item.unitPrice, s.subtotal, s.discount, s.total)
            val cost = Costing.value(qtyMilli, item.unitCost)
            val p = db.productDao().get(item.productId) ?: throw VentoryException("Product not found")
            ledger.move(p, qtyMilli, item.unitCost, MovementType.SALE_RETURN, true, REF_SALE, saleId,
                note.ifBlank { "Return on ${s.invoiceNo}" }, date, newAvg = Costing.receive(p.qtyMilli, p.avgCost, qtyMilli, item.unitCost))
            dao.updateItem(item.copy(returnedQtyMilli = item.returnedQtyMilli + qtyMilli))
            db.returnDao().insert(
                ReturnEntity(kind = ReturnKind.SALE, refId = saleId, itemId = itemId, productId = item.productId,
                    qtyMilli = qtyMilli, amount = credit, revenueAmount = revenue, cost = cost, date = date, note = note)
            )
            val returned = s.returnedAmount + credit
            val excess = s.paid - (s.total - returned).coerceAtLeast(0)
            var paid = s.paid
            if (excess > 0) {
                db.paymentDao().insert(
                    PaymentEntity(partyType = PartyType.CUSTOMER, partyId = s.customerId, refType = REF_SALE, refId = saleId,
                        amount = -excess, method = s.paymentMethod, date = date, note = "Refund for returned goods")
                )
                paid -= excess
            }
            dao.update(s.copy(returnedAmount = returned, paid = paid))
            item.productId
        }
        alerts.onStockChanged(listOf(productId))
    }

    suspend fun recordPayment(saleId: Long, amount: Long, method: String, date: Long, note: String) {
        if (amount <= 0) throw VentoryException("Payment must be greater than zero")
        db.withTransaction {
            val s = dao.get(saleId) ?: throw VentoryException("Sale not found")
            if (s.status != DocStatus.ACTIVE) throw VentoryException("Sale is cancelled")
            val due = (s.total - s.returnedAmount - s.paid).coerceAtLeast(0)
            if (amount > due) throw VentoryException("Payment exceeds the amount due")
            db.paymentDao().insert(
                PaymentEntity(partyType = PartyType.CUSTOMER, partyId = s.customerId, refType = REF_SALE, refId = saleId,
                    amount = amount, method = method, date = date, note = note)
            )
            dao.update(s.copy(paid = s.paid + amount))
        }
    }

    private suspend fun nextInvoiceNo(prefix: String): String {
        var n = dao.maxId() + 1
        while (true) {
            val no = prefix + n.toString().padStart(6, '0')
            if (dao.countInvoice(no) == 0) return no
            n++
        }
    }
}
