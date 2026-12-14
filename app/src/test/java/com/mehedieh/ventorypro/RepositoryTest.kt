package com.mehedieh.ventorypro

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Period
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.repo.AdjustKind
import com.mehedieh.ventorypro.data.repo.DeleteResult
import com.mehedieh.ventorypro.data.repo.ExpenseRepository
import com.mehedieh.ventorypro.data.repo.FeaturePolicy
import com.mehedieh.ventorypro.data.repo.LineInput
import com.mehedieh.ventorypro.data.repo.ProductInput
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.data.repo.PurchaseInput
import com.mehedieh.ventorypro.data.repo.PurchaseRepository
import com.mehedieh.ventorypro.data.repo.ReportRepository
import com.mehedieh.ventorypro.data.repo.SaleInput
import com.mehedieh.ventorypro.data.repo.SalesRepository
import com.mehedieh.ventorypro.data.repo.StockAlertSink
import com.mehedieh.ventorypro.data.repo.StockLedger
import com.mehedieh.ventorypro.data.repo.StockRules
import com.mehedieh.ventorypro.data.repo.VentoryException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryTest {
    private lateinit var db: VentoryDatabase
    private lateinit var products: ProductRepository
    private lateinit var sales: SalesRepository
    private lateinit var purchases: PurchaseRepository
    private lateinit var expenses: ExpenseRepository
    private lateinit var reports: ReportRepository
    private var limit: Int? = null
    private var allowNegative = false
    private val alerts = mutableListOf<Long>()
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, VentoryDatabase::class.java).allowMainThreadQueries().build()
        val ledger = StockLedger(db)
        val policy = object : FeaturePolicy { override suspend fun maxProducts() = limit }
        val rules = StockRules { allowNegative }
        val sink = StockAlertSink { alerts.addAll(it) }
        products = ProductRepository(db, ledger, policy, rules, sink)
        sales = SalesRepository(db, ledger, rules, sink)
        purchases = PurchaseRepository(db, ledger, rules, sink)
        expenses = ExpenseRepository(db)
        reports = ReportRepository(db)
    }

    @After fun tearDown() = db.close()

    private fun product(name: String = "Headphone", sku: String = "", qty: Long = 10_000, cost: Long = 5000, price: Long = 8000) = runBlocking {
        products.create(ProductInput(name = name, sku = sku, purchasePrice = cost, sellingPrice = price, minStockMilli = 2_000), qty)
    }

    private fun expectError(block: suspend () -> Unit): String = runBlocking {
        try { block(); fail("expected VentoryException"); "" } catch (e: VentoryException) { e.message ?: "" }
    }

    @Test fun createWithOpeningStockRecordsMovement() = runBlocking<Unit> {
        val id = product()
        val p = db.productDao().get(id)!!
        assertEquals(10_000L, p.qtyMilli)
        assertEquals(5000L, p.avgCost)
        assertTrue(p.sku.startsWith("HEA-"))
        val moves = db.movementDao().inRange(0, Long.MAX_VALUE)
        assertEquals(1, moves.size)
        assertEquals(MovementType.OPENING, moves[0].type)
    }

    @Test fun duplicateSkuAndBarcodeAreRejected() {
        product(sku = "ABC-1")
        assertTrue(expectError { products.create(ProductInput(name = "Other", sku = "abc-1")) }.contains("already used"))
        runBlocking { products.create(ProductInput(name = "B", sku = "B-1", barcode = "123")) }
        assertTrue(expectError { products.create(ProductInput(name = "C", sku = "C-1", barcode = "123")) }.contains("Barcode"))
    }

    @Test fun freePlanProductLimitIsEnforced() {
        limit = 2
        product("A"); product("B")
        assertTrue(expectError { products.create(ProductInput(name = "C")) }.contains("free plan"))
    }

    @Test fun purchaseIncreasesStockAndUpdatesWeightedAverageWithLandedCost() = runBlocking<Unit> {
        val id = product(qty = 10_000, cost = 5000)
        purchases.create(PurchaseInput(null, "Acme", now, listOf(LineInput(id, 10_000, 6000)), extraCost = 2000, paid = 0, paymentMethod = "Cash"))
        val p = db.productDao().get(id)!!
        assertEquals(20_000L, p.qtyMilli)
        // landed = 60 + 20/10 = 62 ; avg = (10*50 + 10*62)/20 = 56
        assertEquals(5600L, p.avgCost)
        assertEquals(6000L, p.purchasePrice)
        val doc = db.purchaseDao().inRange(0, Long.MAX_VALUE).single()
        assertEquals(62000L, doc.total)
        assertEquals("Acme", doc.supplierName)
    }

    @Test fun saleReducesStockAndRecordsCogs() = runBlocking<Unit> {
        val id = product(qty = 10_000, cost = 5000, price = 8000)
        val saleId = sales.create(SaleInput(null, "", now, listOf(LineInput(id, 3_000, 8000)), discount = 0, taxRateBp = 0, paid = 24000, paymentMethod = "Cash"))
        assertEquals(7_000L, db.productDao().get(id)!!.qtyMilli)
        val s = db.saleDao().get(saleId)!!
        assertEquals(24000L, s.total)
        assertEquals(15000L, s.cogs)
        assertTrue(s.invoiceNo.startsWith("INV-"))
    }

    @Test fun insufficientStockRollsBackTheWholeSale() = runBlocking<Unit> {
        val a = product("A", qty = 5_000)
        val b = product("B", qty = 1_000)
        val msg = expectError {
            sales.create(SaleInput(null, "", now, listOf(LineInput(a, 2_000, 100), LineInput(b, 3_000, 100)), 0, 0, 0, "Cash"))
        }
        assertTrue(msg.contains("Not enough stock"))
        assertEquals(5_000L, db.productDao().get(a)!!.qtyMilli) // first line was rolled back
        assertEquals(0, db.saleDao().inRange(0, Long.MAX_VALUE).size)
    }

    @Test fun negativeStockAllowedWhenEnabled() = runBlocking<Unit> {
        allowNegative = true
        val a = product(qty = 1_000)
        sales.create(SaleInput(null, "", now, listOf(LineInput(a, 3_000, 100)), 0, 0, 0, "Cash"))
        assertEquals(-2_000L, db.productDao().get(a)!!.qtyMilli)
    }

    @Test fun saleReturnRestoresStockAndRefundsOverpayment() = runBlocking<Unit> {
        val id = product(qty = 10_000, cost = 5000, price = 8000)
        val saleId = sales.create(SaleInput(null, "Rahim", now, listOf(LineInput(id, 2_000, 8000)), 0, 0, paid = 16000, paymentMethod = "Cash"))
        val item = db.saleDao().items(saleId).single()
        sales.returnItem(saleId, item.id, 1_000, "faulty")
        assertEquals(9_000L, db.productDao().get(id)!!.qtyMilli)
        val s = db.saleDao().get(saleId)!!
        assertEquals(8000L, s.returnedAmount)
        assertEquals(8000L, s.paid) // 80.00 refunded
        assertTrue(expectError { sales.returnItem(saleId, item.id, 2_000, "") }.contains("can be returned"))
        assertEquals(1, db.partyDao().observeCustomers().first().size) // customer auto-created
    }

    @Test fun cancelSaleRestoresStock() = runBlocking<Unit> {
        val id = product(qty = 10_000)
        val saleId = sales.create(SaleInput(null, "", now, listOf(LineInput(id, 4_000, 8000)), 0, 0, 0, "Cash"))
        sales.cancel(saleId)
        assertEquals(10_000L, db.productDao().get(id)!!.qtyMilli)
        assertEquals(DocStatus.CANCELLED, db.saleDao().get(saleId)!!.status)
        assertTrue(expectError { sales.cancel(saleId) }.contains("already"))
    }

    @Test fun cancelPurchaseRestoresAverageCost() = runBlocking<Unit> {
        val id = product(qty = 10_000, cost = 5000)
        val pid = purchases.create(PurchaseInput(null, "", now, listOf(LineInput(id, 10_000, 7000)), 0, 0, "Cash"))
        assertEquals(6000L, db.productDao().get(id)!!.avgCost)
        purchases.cancel(pid)
        val p = db.productDao().get(id)!!
        assertEquals(10_000L, p.qtyMilli)
        assertEquals(5000L, p.avgCost)
    }

    @Test fun paymentsTrackOutstandingBalance() = runBlocking<Unit> {
        val id = product()
        val saleId = sales.create(SaleInput(null, "Karim", now, listOf(LineInput(id, 1_000, 10000)), 0, 0, paid = 4000, paymentMethod = "Cash"))
        sales.recordPayment(saleId, 3000, "bKash", now, "")
        assertEquals(7000L, db.saleDao().get(saleId)!!.paid)
        assertTrue(expectError { sales.recordPayment(saleId, 5000, "Cash", now, "") }.contains("exceeds"))
        assertEquals(3000L, reports.observeReceivable().first())
    }

    @Test fun profitAndLossUsesCogsReturnsLossesAndExpenses() = runBlocking<Unit> {
        val id = product(qty = 10_000, cost = 5000, price = 10000)
        // sell 4 @ 100 with 20 discount -> net sales 380, COGS 200
        val saleId = sales.create(SaleInput(null, "", now, listOf(LineInput(id, 4_000, 10000)), discount = 2000, taxRateBp = 0, paid = 38000, paymentMethod = "Cash"))
        // return 1 -> revenue reversed 95, cost 50
        sales.returnItem(saleId, db.saleDao().items(saleId).single().id, 1_000, "")
        // damage 1 unit -> loss 50
        products.adjust(id, AdjustKind.DAMAGED, 1_000, null, "broken")
        expenses.save(0, "Rent", 10000, "Shop rent", now, "Cash")
        val p = reports.profitAndLoss(Dates.periodRange(Period.TODAY))
        assertEquals(40000L, p.grossSales)
        assertEquals(2000L, p.discounts)
        assertEquals(9500L, p.salesReturns)
        assertEquals(28500L, p.netRevenue)
        assertEquals(15000L, p.cogs)
        assertEquals(13500L, p.grossProfit)
        assertEquals(5000L, p.stockLosses)
        assertEquals(10000L, p.expenses)
        assertEquals(-1500L, p.netProfit)
        assertEquals(6_000L, db.productDao().get(id)!!.qtyMilli) // 10 - 4 sold + 1 returned - 1 damaged
    }

    @Test fun stockCountSetsExactQuantity() = runBlocking<Unit> {
        val id = product(qty = 10_000)
        products.adjust(id, AdjustKind.COUNT, 7_500, null, "")
        assertEquals(7_500L, db.productDao().get(id)!!.qtyMilli)
        assertTrue(expectError { products.adjust(id, AdjustKind.REMOVE, 9_000, null, "") }.contains("Not enough"))
    }

    @Test fun deleteArchivesProductsWithHistory() = runBlocking<Unit> {
        val fresh = product("Fresh")
        assertEquals(DeleteResult.DELETED, products.delete(fresh))
        val sold = product("Sold")
        sales.create(SaleInput(null, "", now, listOf(LineInput(sold, 1_000, 100)), 0, 0, 0, "Cash"))
        assertEquals(DeleteResult.ARCHIVED, products.delete(sold))
        assertTrue(db.productDao().get(sold)!!.archived)
        assertEquals(0, db.productDao().activeCount())
        // archived product's SKU is freed for reuse
        products.create(ProductInput(name = "Sold v2", sku = db.productDao().get(sold)!!.sku.substringBefore("~")))
    }

    @Test fun lowStockAlertsFireAfterCommit() = runBlocking<Unit> {
        val id = product(qty = 3_000) // min 2
        alerts.clear()
        sales.create(SaleInput(null, "", now, listOf(LineInput(id, 2_000, 100)), 0, 0, 0, "Cash"))
        assertEquals(listOf(id), alerts)
        assertEquals(1, db.productDao().attention().size)
    }

    @Test fun largeInventoryQueriesStayFast() = runBlocking<Unit> {
        db.withTransaction {
            repeat(5000) { i -> db.productDao().insert(com.mehedieh.ventorypro.data.db.ProductEntity(name = "Item $i", sku = "SKU-$i", qtyMilli = (i % 50) * 1000L, minStockMilli = 5000, avgCost = 100)) }
        }
        val t0 = System.nanoTime()
        val list = products.observeList("Item 49", 0, 0, null).first()
        val totals = products.observeTotals().first()
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(5000, totals.productCount)
        assertTrue(list.isNotEmpty())
        assertTrue("query took ${ms}ms", ms < 3000)
    }
}
