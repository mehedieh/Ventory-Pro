package com.mehedieh.ventorypro.data.repo

import com.mehedieh.ventorypro.core.DateRange
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.data.db.CategoryTotal
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.ExpenseRow
import com.mehedieh.ventorypro.data.db.MovementCostAgg
import com.mehedieh.ventorypro.data.db.MovementRow
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.db.ProductEntity
import com.mehedieh.ventorypro.data.db.ProductPerformance
import com.mehedieh.ventorypro.data.db.PurchaseEntity
import com.mehedieh.ventorypro.data.db.ReturnKind
import com.mehedieh.ventorypro.data.db.ReturnsAgg
import com.mehedieh.ventorypro.data.db.SaleEntity
import com.mehedieh.ventorypro.data.db.SalesAgg
import com.mehedieh.ventorypro.data.db.StockMovementEntity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.domain.ProfitAndLoss
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class TxnKind { SALE, PURCHASE, EXPENSE }

data class TxnSummary(val kind: TxnKind, val id: Long, val title: String, val subtitle: String, val amount: Long, val date: Long, val cancelled: Boolean)

data class FlowDay(val date: LocalDate, val purchasedMilli: Long, val soldMilli: Long, val returnedMilli: Long, val adjustedMilli: Long) {
    val total get() = purchasedMilli + soldMilli + returnedMilli + adjustedMilli
}

data class StockFlow(val days: List<FlowDay>, val netChangeMilli: Long)

data class PeriodSummary(
    val sales: SalesAgg,
    val purchases: Long,
    val expenses: Long,
    val pnl: ProfitAndLoss,
)

/** Stock losses that hit P&L: damaged/removed stock plus purchase-return shortfall. */
internal fun stockLosses(costByType: List<MovementCostAgg>, purchaseReturns: ReturnsAgg): Long {
    val lossCostTimesMilli = costByType.filter { it.type == MovementType.DAMAGED || it.type == MovementType.ADJUST_OUT }
        .sumOf { -it.costTimesMilli }
    return lossCostTimesMilli / 1000 + (purchaseReturns.cost - purchaseReturns.amount)
}

internal fun buildPnl(sales: SalesAgg, saleReturns: ReturnsAgg, purchaseReturns: ReturnsAgg, costs: List<MovementCostAgg>, expenses: Long) =
    ProfitAndLoss.compute(
        netSalesAfterDiscount = sales.netSales,
        discounts = sales.discount,
        saleCogs = sales.cogs,
        returnRevenue = saleReturns.revenue,
        returnCost = saleReturns.cost,
        stockLosses = stockLosses(costs, purchaseReturns),
        expenses = expenses,
        taxCollected = sales.tax - (saleReturns.amount - saleReturns.revenue),
    )

@Singleton
class ReportRepository @Inject constructor(private val db: VentoryDatabase) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePeriod(range: DateRange): Flow<PeriodSummary> {
        val (s, e) = range.start to range.end
        val base = combine(
            db.saleDao().observeAggregate(s, e),
            db.returnDao().observeAggregate(ReturnKind.SALE, s, e),
            db.returnDao().observeAggregate(ReturnKind.PURCHASE, s, e),
            db.movementDao().observeCostByType(s, e),
            db.expenseDao().observeTotal(s, e),
        ) { sales, sr, pr, costs, exp -> listOf(sales, sr, pr, costs, exp) }
        return combine(base, db.purchaseDao().observeTotal(s, e)) { b, purchases ->
            @Suppress("UNCHECKED_CAST")
            val sales = b[0] as SalesAgg
            PeriodSummary(
                sales = sales,
                purchases = purchases,
                expenses = b[4] as Long,
                pnl = buildPnl(sales, b[1] as ReturnsAgg, b[2] as ReturnsAgg, b[3] as List<MovementCostAgg>, b[4] as Long),
            )
        }
    }

    suspend fun profitAndLoss(range: DateRange): ProfitAndLoss {
        val (s, e) = range.start to range.end
        val sales = db.saleDao().aggregate(s, e)
        return buildPnl(
            sales, db.returnDao().aggregate(ReturnKind.SALE, s, e), db.returnDao().aggregate(ReturnKind.PURCHASE, s, e),
            db.movementDao().costByType(s, e), db.expenseDao().total(s, e),
        )
    }

    fun observeStockFlow(days: Int = 7): Flow<StockFlow> {
        val today = LocalDate.now(Dates.zone)
        val first = today.minusDays((days - 1).toLong())
        val range = Dates.rangeOf(first, today)
        return combine(db.movementDao().observeRaw(range.start, range.end), db.productDao().observeTotals()) { moves, _ ->
            buildFlow(moves, first, days)
        }
    }

    internal fun buildFlow(moves: List<StockMovementEntity>, first: LocalDate, days: Int): StockFlow {
        val byDay = moves.groupBy { Dates.toLocalDate(it.createdAt) }
        val list = (0 until days).map { i ->
            val d = first.plusDays(i.toLong())
            val m = byDay[d].orEmpty()
            fun sum(vararg types: String) = m.filter { it.type in types }.sumOf { abs(it.qtyMilli) }
            FlowDay(
                date = d,
                purchasedMilli = sum(MovementType.PURCHASE, MovementType.OPENING),
                soldMilli = sum(MovementType.SALE),
                returnedMilli = sum(MovementType.SALE_RETURN, MovementType.PURCHASE_RETURN, MovementType.RETURN_IN),
                adjustedMilli = sum(MovementType.ADJUST_IN, MovementType.ADJUST_OUT, MovementType.DAMAGED,
                    MovementType.SALE_CANCEL, MovementType.PURCHASE_CANCEL),
            )
        }
        return StockFlow(list, moves.sumOf { it.qtyMilli })
    }

    fun observeRecent(limit: Int = 8): Flow<List<TxnSummary>> = combine(
        db.saleDao().observeRecent(limit), db.purchaseDao().observeRecent(limit), db.expenseDao().observeRecent(limit),
    ) { sales, purchases, expenses ->
        (sales.map { TxnSummary(TxnKind.SALE, it.id, it.invoiceNo, it.customerName.ifBlank { "Walk-in customer" }, it.total, it.date, it.status == DocStatus.CANCELLED) } +
            purchases.map { TxnSummary(TxnKind.PURCHASE, it.id, it.refNo, it.supplierName.ifBlank { "Purchase" }, it.total, it.date, it.status == DocStatus.CANCELLED) } +
            expenses.map { TxnSummary(TxnKind.EXPENSE, it.id, it.description.ifBlank { "Expense" }, "Expense", it.amount, it.date, false) })
            .sortedByDescending { it.date }.take(limit)
    }

    fun observeReceivable() = db.saleDao().observeReceivable()
    fun observePayable() = db.purchaseDao().observePayable()

    suspend fun sales(range: DateRange): List<SaleEntity> = db.saleDao().inRange(range.start, range.end)
    suspend fun purchases(range: DateRange): List<PurchaseEntity> = db.purchaseDao().inRange(range.start, range.end)
    suspend fun expenses(range: DateRange): List<ExpenseRow> = db.expenseDao().inRange(range.start, range.end)
    suspend fun expensesByCategory(range: DateRange): List<CategoryTotal> = db.expenseDao().byCategory(range.start, range.end)
    suspend fun movements(range: DateRange): List<MovementRow> = db.movementDao().inRange(range.start, range.end)
    suspend fun productPerformance(range: DateRange): List<ProductPerformance> = db.saleDao().productPerformance(range.start, range.end)
    suspend fun inventory(): List<ProductEntity> = db.productDao().allActive()
    suspend fun lowStock(): List<ProductEntity> = db.productDao().attention()
}
