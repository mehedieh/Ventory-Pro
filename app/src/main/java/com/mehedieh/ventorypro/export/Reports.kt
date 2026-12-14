package com.mehedieh.ventorypro.export

import com.mehedieh.ventorypro.core.DateRange
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.prefs.AppSettings
import com.mehedieh.ventorypro.data.repo.ReportRepository
import com.mehedieh.ventorypro.domain.Costing
import com.mehedieh.ventorypro.domain.SaleMath
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ReportType(val title: String, val premium: Boolean, val usesRange: Boolean = true) {
    SALES("Sales report", false),
    PURCHASES("Purchase report", true),
    EXPENSES("Expense report", true),
    PROFIT_LOSS("Profit & loss", true),
    INVENTORY_VALUATION("Inventory valuation", false, usesRange = false),
    STOCK_MOVEMENT("Stock movement", true),
    LOW_STOCK("Low stock", false, usesRange = false),
    PRODUCT_PERFORMANCE("Product performance", true),
}

sealed interface Cell {
    data class Text(val v: String) : Cell
    data class Amount(val minor: Long) : Cell
    data class Quantity(val milli: Long, val unit: String = "") : Cell
    data class Percent(val v: Double) : Cell
}

enum class Align { START, END }
data class Column(val name: String, val weight: Float = 1f, val align: Align = Align.START)

data class ReportTable(
    val type: ReportType,
    val title: String,
    val subtitle: String,
    val columns: List<Column>,
    val rows: List<List<Cell>>,
    val summary: List<Pair<String, Cell>>,
)

fun Cell.display(symbol: String): String = when (this) {
    is Cell.Text -> v
    is Cell.Amount -> Money.format(minor, symbol)
    is Cell.Quantity -> Qty.format(milli) + if (unit.isNotEmpty()) " $unit" else ""
    is Cell.Percent -> String.format(Locale.US, "%.1f%%", v)
}

fun Cell.csv(): String = when (this) {
    is Cell.Text -> v
    is Cell.Amount -> BigDecimal.valueOf(minor, 2).toPlainString()
    is Cell.Quantity -> BigDecimal.valueOf(milli, 3).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()
    is Cell.Percent -> BigDecimal(v).setScale(2, RoundingMode.HALF_UP).toPlainString()
}

@Singleton
class ReportBuilder @Inject constructor(private val repo: ReportRepository) {

    suspend fun build(type: ReportType, range: DateRange, s: AppSettings): ReportTable {
        val df = s.dateFormat
        val rangeText = if (type.usesRange) "${Dates.format(range.start, df)} – ${Dates.format(range.end - 1, df)}"
        else "As of ${Dates.format(System.currentTimeMillis(), "$df HH:mm")}"
        val subtitle = listOf(s.businessName.ifBlank { "Ventory Pro" }, rangeText).joinToString(" · ")
        fun t(v: String) = Cell.Text(v)
        fun a(v: Long) = Cell.Amount(v)
        return when (type) {
            ReportType.SALES -> {
                val list = repo.sales(range)
                val active = list.filter { it.status == DocStatus.ACTIVE }
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Date", 1.1f), Column("Invoice", 1.2f), Column("Customer", 1.5f),
                        Column("Total", 1.1f, Align.END), Column("Returned", 1f, Align.END), Column("Paid", 1.1f, Align.END), Column("Status", 0.9f)),
                    list.map { x ->
                        listOf(t(Dates.format(x.date, df)), t(x.invoiceNo), t(x.customerName.ifBlank { "Walk-in" }), a(x.total),
                            a(x.returnedAmount), a(x.paid),
                            t(if (x.status == DocStatus.CANCELLED) "Cancelled" else SaleMath.paymentStatus(x.total, x.returnedAmount, x.paid).label))
                    },
                    listOf(
                        "Invoices" to t(active.size.toString()),
                        "Gross sales" to a(active.sumOf { it.subtotal }),
                        "Discounts" to a(active.sumOf { it.discount }),
                        "Tax" to a(active.sumOf { it.tax }),
                        "Total billed" to a(active.sumOf { it.total }),
                        "Returns" to a(active.sumOf { it.returnedAmount }),
                        "Collected" to a(active.sumOf { it.paid }),
                        "Outstanding" to a(active.sumOf { (it.total - it.returnedAmount - it.paid).coerceAtLeast(0) }),
                    ))
            }
            ReportType.PURCHASES -> {
                val list = repo.purchases(range)
                val active = list.filter { it.status == DocStatus.ACTIVE }
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Date", 1.1f), Column("Ref", 1.1f), Column("Supplier", 1.5f), Column("Goods", 1f, Align.END),
                        Column("Extra", 0.9f, Align.END), Column("Total", 1f, Align.END), Column("Paid", 1f, Align.END), Column("Status", 0.9f)),
                    list.map { x ->
                        listOf(t(Dates.format(x.date, df)), t(x.refNo), t(x.supplierName.ifBlank { "—" }), a(x.subtotal), a(x.extraCost), a(x.total),
                            a(x.paid), t(if (x.status == DocStatus.CANCELLED) "Cancelled" else SaleMath.paymentStatus(x.total, x.returnedAmount, x.paid).label))
                    },
                    listOf(
                        "Purchases" to t(active.size.toString()),
                        "Goods value" to a(active.sumOf { it.subtotal }),
                        "Additional costs" to a(active.sumOf { it.extraCost }),
                        "Total" to a(active.sumOf { it.total }),
                        "Returned to suppliers" to a(active.sumOf { it.returnedAmount }),
                        "Paid" to a(active.sumOf { it.paid }),
                        "Payable" to a(active.sumOf { (it.total - it.returnedAmount - it.paid).coerceAtLeast(0) }),
                    ))
            }
            ReportType.EXPENSES -> {
                val list = repo.expenses(range)
                val byCat = repo.expensesByCategory(range)
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Date", 1.1f), Column("Category", 1.2f), Column("Description", 2f), Column("Method", 1f), Column("Amount", 1.1f, Align.END)),
                    list.map { listOf(t(Dates.format(it.date, df)), t(it.categoryName ?: "Uncategorised"), t(it.description), t(it.paymentMethod), a(it.amount)) },
                    byCat.map { (it.name ?: "Uncategorised") to a(it.total) } + ("Total expenses" to a(list.sumOf { it.amount })))
            }
            ReportType.PROFIT_LOSS -> {
                val p = repo.profitAndLoss(range)
                val rows = listOf(
                    "Gross sales" to p.grossSales, "Less: discounts" to -p.discounts, "Less: sales returns" to -p.salesReturns,
                    "Net revenue" to p.netRevenue, "Cost of goods sold" to -p.cogs, "Gross profit" to p.grossProfit,
                    "Stock losses (damaged / written off)" to -p.stockLosses, "Operating expenses" to -p.expenses, "Net profit" to p.netProfit,
                )
                ReportTable(type, type.title, subtitle, listOf(Column("Line", 3f), Column("Amount", 1.2f, Align.END)),
                    rows.map { listOf(t(it.first), a(it.second)) },
                    listOf("Gross margin" to Cell.Percent(p.grossMarginPct), "Net margin" to Cell.Percent(p.netMarginPct),
                        "Tax collected (not income)" to a(p.taxCollected),
                        "Costing method" to t("Weighted average cost")))
            }
            ReportType.INVENTORY_VALUATION -> {
                val list = repo.inventory()
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Product", 2f), Column("SKU", 1.2f), Column("Qty", 0.9f, Align.END), Column("Avg cost", 1f, Align.END),
                        Column("Cost value", 1.1f, Align.END), Column("Price", 1f, Align.END), Column("Retail value", 1.1f, Align.END)),
                    list.map { x ->
                        val q = x.qtyMilli.coerceAtLeast(0)
                        listOf(t(x.name), t(x.sku), Cell.Quantity(x.qtyMilli, x.unit), a(x.avgCost), a(Costing.value(q, x.avgCost)),
                            a(x.sellingPrice), a(Costing.value(q, x.sellingPrice)))
                    },
                    listOf("Products" to t(list.size.toString()),
                        "Inventory value (cost)" to a(list.sumOf { Costing.value(it.qtyMilli.coerceAtLeast(0), it.avgCost) }),
                        "Inventory value (retail)" to a(list.sumOf { Costing.value(it.qtyMilli.coerceAtLeast(0), it.sellingPrice) })))
            }
            ReportType.STOCK_MOVEMENT -> {
                val list = repo.movements(range)
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Date", 1.3f), Column("Product", 2f), Column("Type", 1.3f), Column("Qty", 0.9f, Align.END),
                        Column("Balance", 0.9f, Align.END), Column("Note", 1.4f)),
                    list.map { m ->
                        listOf(t(Dates.format(m.createdAt, "$df HH:mm")), t(m.productName), t(MovementType.label(m.type)),
                            Cell.Quantity(m.qtyMilli, m.unit), Cell.Quantity(m.balanceAfterMilli), t(m.note))
                    },
                    listOf("Movements" to t(list.size.toString()),
                        "Units in" to Cell.Quantity(list.filter { it.qtyMilli > 0 }.sumOf { it.qtyMilli }),
                        "Units out" to Cell.Quantity(-list.filter { it.qtyMilli < 0 }.sumOf { it.qtyMilli })))
            }
            ReportType.LOW_STOCK -> {
                val list = repo.lowStock()
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Product", 2f), Column("SKU", 1.2f), Column("In stock", 1f, Align.END), Column("Minimum", 1f, Align.END),
                        Column("Reorder", 1f, Align.END), Column("Status", 1f)),
                    list.map { x ->
                        listOf(t(x.name), t(x.sku), Cell.Quantity(x.qtyMilli, x.unit), Cell.Quantity(x.minStockMilli, x.unit),
                            Cell.Quantity((x.minStockMilli * 2 - x.qtyMilli).coerceAtLeast(0), x.unit), t(if (x.qtyMilli <= 0) "Out of stock" else "Low stock"))
                    },
                    listOf("Out of stock" to t(list.count { it.qtyMilli <= 0 }.toString()),
                        "Low stock" to t(list.count { it.qtyMilli > 0 }.toString())))
            }
            ReportType.PRODUCT_PERFORMANCE -> {
                val list = repo.productPerformance(range)
                ReportTable(type, type.title, subtitle,
                    listOf(Column("Product", 2.2f), Column("Sold", 1f, Align.END), Column("Revenue", 1.1f, Align.END),
                        Column("Cost", 1.1f, Align.END), Column("Profit", 1.1f, Align.END), Column("Margin", 0.8f, Align.END)),
                    list.map { x ->
                        val profit = x.revenue - x.cost
                        listOf(t(x.productName), Cell.Quantity(x.qtyMilli, x.unit), a(x.revenue), a(x.cost), a(profit),
                            Cell.Percent(if (x.revenue == 0L) 0.0 else profit * 100.0 / x.revenue))
                    },
                    listOf("Products sold" to t(list.size.toString()), "Revenue (before invoice discounts)" to a(list.sumOf { it.revenue }),
                        "Gross profit" to a(list.sumOf { it.revenue - it.cost })))
            }
        }
    }
}
