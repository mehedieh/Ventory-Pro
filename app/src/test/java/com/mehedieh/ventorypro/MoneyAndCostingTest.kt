package com.mehedieh.ventorypro

import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.domain.Costing
import com.mehedieh.ventorypro.domain.PaymentStatus
import com.mehedieh.ventorypro.domain.ProfitAndLoss
import com.mehedieh.ventorypro.domain.SaleMath
import com.mehedieh.ventorypro.export.Csv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyAndCostingTest {

    @Test fun moneyParsesWithoutFloatingPointError() {
        assertEquals(30L, Money.parse("0.1")!! + Money.parse("0.2")!!) // 0.1 + 0.2 == 0.30 exactly
        assertEquals(30L, Money.parse("0.30"))
        assertEquals(125050L, Money.parse("1,250.50"))
        assertEquals(1L, Money.parse("0.005")) // half-up
        assertNull(Money.parse("abc"))
        assertNull(Money.parse(""))
        assertEquals("৳1,250.50", Money.format(125050, "৳"))
        assertEquals("-৳0.05", Money.format(-5, "৳"))
        assertEquals("1250.5", Money.toInput(125050))
    }

    @Test fun quantityUsesMilliUnits() {
        assertEquals(2500L, Qty.parse("2.5"))
        assertEquals("2.5", Qty.format(2500))
        assertEquals("1,000", Qty.format(1_000_000))
        assertEquals(1L, Qty.parse("0.001"))
    }

    @Test fun weightedAverageCost() {
        // 10 units @ 50.00, receive 10 @ 70.00 => 60.00
        assertEquals(6000L, Costing.receive(10_000, 5000, 10_000, 7000))
        // from zero stock the incoming cost wins
        assertEquals(7000L, Costing.receive(0, 0, 5_000, 7000))
        // negative on-hand carries no cost basis
        assertEquals(7000L, Costing.receive(-3_000, 5000, 5_000, 7000))
        // reversing the second receipt returns to 50.00
        assertEquals(5000L, Costing.unreceive(20_000, 6000, 10_000, 7000))
        // nothing left: average unchanged
        assertEquals(6000L, Costing.unreceive(10_000, 6000, 10_000, 7000))
    }

    @Test fun landedCostAllocationSumsExactly() {
        val lines = listOf(3_000L to 1000L, 7_000L to 3000L) // values 30.00 and 210.00
        val landed = Costing.landedUnitCosts(lines, 2400) // 24.00 extra
        // allocated: 3.00 and 21.00 => +1.00/unit and +3.00/unit
        assertEquals(listOf(1100L, 3300L), landed)
        val allocated = lines.zip(landed).sumOf { (l, c) -> Costing.value(l.first, c - l.second) }
        assertEquals(2400L, allocated)
    }

    @Test fun saleTotalsDiscountThenTax() {
        val t = SaleMath.totals(listOf(2_000L to 10000L, 1_000L to 5000L), discount = 2500, taxRateBp = 750)
        assertEquals(25000L, t.subtotal)
        assertEquals(2500L, t.discount)
        assertEquals(1688L, t.tax) // 7.5% of 225.00 = 16.875 -> 16.88
        assertEquals(24188L, t.total)
        // discount larger than subtotal is clamped
        assertEquals(0L, SaleMath.totals(listOf(1_000L to 100L), 999, 0).total)
    }

    @Test fun returnCreditIsProratedForDiscountAndTax() {
        // subtotal 250, discount 25, total 241.88; return 1 unit priced 100
        val (credit, revenue) = SaleMath.returnCredit(1_000, 10000, 25000, 2500, 24188)
        assertEquals(9675L, credit)   // 100 * 241.88/250
        assertEquals(9000L, revenue)  // 100 * 225/250
    }

    @Test fun paymentStatus() {
        assertEquals(PaymentStatus.PAID, SaleMath.paymentStatus(1000, 0, 1000))
        assertEquals(PaymentStatus.PARTIAL, SaleMath.paymentStatus(1000, 0, 400))
        assertEquals(PaymentStatus.UNPAID, SaleMath.paymentStatus(1000, 0, 0))
        assertEquals(PaymentStatus.PAID, SaleMath.paymentStatus(1000, 1000, 0))
    }

    @Test fun profitIsNotSalesMinusPurchases() {
        val p = ProfitAndLoss.compute(
            netSalesAfterDiscount = 100_000, discounts = 5_000, saleCogs = 60_000,
            returnRevenue = 10_000, returnCost = 6_000, stockLosses = 2_000, expenses = 15_000, taxCollected = 0,
        )
        assertEquals(105_000L, p.grossSales)
        assertEquals(90_000L, p.netRevenue)
        assertEquals(54_000L, p.cogs)
        assertEquals(36_000L, p.grossProfit)
        assertEquals(19_000L, p.netProfit)
    }

    @Test fun csvEscapesAndBlocksFormulaInjection() {
        assertEquals("plain", Csv.escape("plain"))
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("'=HYPERLINK(1)", Csv.escape("=HYPERLINK(1)"))
        assertEquals("-12.5", Csv.escape("-12.5"))
    }
}
