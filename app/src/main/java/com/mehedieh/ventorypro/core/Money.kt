package com.mehedieh.ventorypro.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * All money is stored as Long minor units (1/100 of the currency unit, e.g. paisa).
 * All quantities are stored as Long milli-units (1/1000 of a unit) so that
 * kilograms/litres can be fractional without floating point.
 */
object Money {
    const val SCALE = 100L

    fun parse(text: String): Long? {
        val clean = text.trim().replace(",", "")
        if (clean.isEmpty()) return null
        return try {
            BigDecimal(clean).setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    /** Plain editable representation, e.g. 125050 -> "1250.50", 120000 -> "1200". */
    fun toInput(minor: Long): String {
        val bd = BigDecimal.valueOf(minor, 2).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }

    fun format(minor: Long, symbol: String, compact: Boolean = false): String {
        val neg = minor < 0
        val abs = BigDecimal.valueOf(kotlin.math.abs(minor), 2)
        val body = if (compact && abs >= BigDecimal(100_000)) {
            compactNumber(abs)
        } else {
            DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(abs)
        }
        return (if (neg) "-" else "") + symbol + body
    }

    private fun compactNumber(v: BigDecimal): String {
        val units = listOf(1_000_000_000L to "B", 1_000_000L to "M", 1_000L to "K")
        for ((size, suffix) in units) {
            if (v >= BigDecimal(size)) {
                return DecimalFormat("#,##0.#", DecimalFormatSymbols(Locale.US))
                    .format(v.divide(BigDecimal(size), 1, RoundingMode.HALF_UP)) + suffix
            }
        }
        return v.toPlainString()
    }

    /** qtyMilli × unit price (minor) -> minor, rounded half-up. */
    fun lineTotal(qtyMilli: Long, unitMinor: Long): Long =
        BigDecimal.valueOf(qtyMilli).multiply(BigDecimal.valueOf(unitMinor))
            .divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP).longValueExact()

    /** amount × basisPoints / 10000, rounded half-up (tax, percent discounts). */
    fun percentOf(amount: Long, basisPoints: Int): Long =
        BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(basisPoints.toLong()))
            .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP).longValueExact()

    /** a × num / den with half-up rounding; den must be non-zero. */
    fun prorate(a: Long, num: Long, den: Long): Long =
        if (den == 0L) 0 else BigDecimal.valueOf(a).multiply(BigDecimal.valueOf(num))
            .divide(BigDecimal.valueOf(den), 0, RoundingMode.HALF_UP).longValueExact()
}

object Qty {
    const val ONE = 1000L

    fun parse(text: String): Long? {
        val clean = text.trim().replace(",", "")
        if (clean.isEmpty()) return null
        return try {
            BigDecimal(clean).setScale(3, RoundingMode.HALF_UP).movePointRight(3).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    fun format(milli: Long): String {
        val bd = BigDecimal.valueOf(milli, 3).stripTrailingZeros()
        val plain = if (bd.scale() < 0) bd.setScale(0) else bd
        return DecimalFormat("#,##0.###", DecimalFormatSymbols(Locale.US)).format(plain)
    }

    fun toInput(milli: Long): String {
        val bd = BigDecimal.valueOf(milli, 3).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }
}
