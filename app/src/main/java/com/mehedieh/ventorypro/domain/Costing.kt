package com.mehedieh.ventorypro.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Weighted-average cost (perpetual). Quantities in milli-units, costs in minor units per unit.
 */
object Costing {

    /** New average after receiving [inQty] at [inCost]. Negative on-hand stock carries no cost basis. */
    fun receive(onHand: Long, avg: Long, inQty: Long, inCost: Long): Long {
        require(inQty > 0) { "inQty must be positive" }
        val basisQty = onHand.coerceAtLeast(0)
        val totalQty = basisQty + inQty
        val value = BigDecimal.valueOf(basisQty).multiply(BigDecimal.valueOf(avg))
            .add(BigDecimal.valueOf(inQty).multiply(BigDecimal.valueOf(inCost)))
        return value.divide(BigDecimal.valueOf(totalQty), 0, RoundingMode.HALF_UP).longValueExact()
    }

    /**
     * Reverse an earlier receipt (purchase cancelled) of [outQty] that came in at [outCost].
     * If nothing would remain, the average is left unchanged.
     */
    fun unreceive(onHand: Long, avg: Long, outQty: Long, outCost: Long): Long {
        val remaining = onHand - outQty
        if (remaining <= 0 || onHand <= 0) return avg
        val value = BigDecimal.valueOf(onHand).multiply(BigDecimal.valueOf(avg))
            .subtract(BigDecimal.valueOf(outQty).multiply(BigDecimal.valueOf(outCost)))
        if (value.signum() < 0) return avg
        return value.divide(BigDecimal.valueOf(remaining), 0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Value in minor units of [qty] milli-units at [unitCost]. */
    fun value(qty: Long, unitCost: Long): Long =
        BigDecimal.valueOf(qty).multiply(BigDecimal.valueOf(unitCost))
            .divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP).longValueExact()

    /**
     * Allocate [extraCost] across lines in proportion to their line value and return the landed
     * unit cost for each line. Remainders are absorbed so the allocation sums exactly.
     */
    fun landedUnitCosts(lines: List<Pair<Long, Long>>, extraCost: Long): List<Long> {
        if (lines.isEmpty()) return emptyList()
        val values = lines.map { (q, c) -> value(q, c) }
        val totalValue = values.sum()
        val totalQty = lines.sumOf { it.first }
        val shares = LongArray(lines.size)
        var allocated = 0L
        lines.indices.forEach { i ->
            shares[i] = when {
                i == lines.lastIndex -> extraCost - allocated
                totalValue > 0 -> BigDecimal.valueOf(extraCost).multiply(BigDecimal.valueOf(values[i]))
                    .divide(BigDecimal.valueOf(totalValue), 0, RoundingMode.HALF_UP).longValueExact()
                else -> BigDecimal.valueOf(extraCost).multiply(BigDecimal.valueOf(lines[i].first))
                    .divide(BigDecimal.valueOf(totalQty.coerceAtLeast(1)), 0, RoundingMode.HALF_UP).longValueExact()
            }
            allocated += shares[i]
        }
        return lines.mapIndexed { i, (q, c) ->
            if (q <= 0) c else c + BigDecimal.valueOf(shares[i]).multiply(BigDecimal.valueOf(1000))
                .divide(BigDecimal.valueOf(q), 0, RoundingMode.HALF_UP).longValueExact()
        }
    }
}

/** Sale document arithmetic. */
object SaleMath {
    data class Totals(val subtotal: Long, val discount: Long, val tax: Long, val total: Long)

    /**
     * Discount applies to the subtotal; tax (basis points) applies to the discounted amount.
     * [discount] is clamped to the subtotal.
     */
    fun totals(lines: List<Pair<Long, Long>>, discount: Long, taxRateBp: Int): Totals {
        val subtotal = lines.sumOf { (q, p) -> Costing.value(q, p) }
        val d = discount.coerceIn(0, subtotal)
        val taxable = subtotal - d
        val tax = BigDecimal.valueOf(taxable).multiply(BigDecimal.valueOf(taxRateBp.toLong()))
            .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP).longValueExact()
        return Totals(subtotal, d, tax, taxable + tax)
    }

    /**
     * Amount credited when [qty] of a line (unit price [unitPrice]) is returned, prorated for the
     * document-level discount and tax. Returns (creditInclTax, revenueExclTax).
     */
    fun returnCredit(qty: Long, unitPrice: Long, subtotal: Long, discount: Long, total: Long): Pair<Long, Long> {
        val gross = Costing.value(qty, unitPrice)
        if (subtotal <= 0) return 0L to 0L
        val credit = BigDecimal.valueOf(gross).multiply(BigDecimal.valueOf(total))
            .divide(BigDecimal.valueOf(subtotal), 0, RoundingMode.HALF_UP).longValueExact()
        val revenue = BigDecimal.valueOf(gross).multiply(BigDecimal.valueOf(subtotal - discount))
            .divide(BigDecimal.valueOf(subtotal), 0, RoundingMode.HALF_UP).longValueExact()
        return credit to revenue
    }

    fun paymentStatus(total: Long, returned: Long, paid: Long): PaymentStatus {
        val owed = (total - returned).coerceAtLeast(0)
        return when {
            owed == 0L || paid >= owed -> PaymentStatus.PAID
            paid <= 0 -> PaymentStatus.UNPAID
            else -> PaymentStatus.PARTIAL
        }
    }
}

enum class PaymentStatus(val label: String) { PAID("Paid"), PARTIAL("Partial"), UNPAID("Unpaid") }

/** Profit & loss for a period. All inputs are minor units. */
data class ProfitAndLoss(
    val grossSales: Long,        // Σ subtotal of active sales
    val discounts: Long,
    val salesReturns: Long,      // revenue reversed by returns (excl. tax)
    val netRevenue: Long,
    val cogs: Long,              // Σ sale COGS − cost of returned goods
    val grossProfit: Long,
    val stockLosses: Long,       // damaged/removed stock and purchase-return shortfall, net of stock found
    val expenses: Long,
    val netProfit: Long,
    val taxCollected: Long,
) {
    val grossMarginPct: Double get() = if (netRevenue == 0L) 0.0 else grossProfit * 100.0 / netRevenue
    val netMarginPct: Double get() = if (netRevenue == 0L) 0.0 else netProfit * 100.0 / netRevenue

    companion object {
        fun compute(
            netSalesAfterDiscount: Long,
            discounts: Long,
            saleCogs: Long,
            returnRevenue: Long,
            returnCost: Long,
            stockLosses: Long,
            expenses: Long,
            taxCollected: Long,
        ): ProfitAndLoss {
            val netRevenue = netSalesAfterDiscount - returnRevenue
            val cogs = saleCogs - returnCost
            val gross = netRevenue - cogs
            return ProfitAndLoss(
                grossSales = netSalesAfterDiscount + discounts,
                discounts = discounts,
                salesReturns = returnRevenue,
                netRevenue = netRevenue,
                cogs = cogs,
                grossProfit = gross,
                stockLosses = stockLosses,
                expenses = expenses,
                netProfit = gross - stockLosses - expenses,
                taxCollected = taxCollected,
            )
        }
    }
}
