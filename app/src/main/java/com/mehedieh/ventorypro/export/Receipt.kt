package com.mehedieh.ventorypro.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.SaleEntity
import com.mehedieh.ventorypro.data.db.SaleItemEntity
import com.mehedieh.ventorypro.data.prefs.AppSettings
import com.mehedieh.ventorypro.domain.SaleMath
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Points per millimetre in a PDF (72 pt per inch). */
private const val PT_PER_MM = 72f / 25.4f

/**
 * POS / thermal-printer style receipt: one long, narrow page (58 or 80 mm wide), black text only,
 * monospace, so it prints cleanly on Bluetooth/USB receipt printers through Android's print system.
 */
class ReceiptWriter(private val s: AppSettings) {
    val widthMm: Int = if (s.receiptWidthMm >= 80) 80 else 58

    fun write(sale: SaleEntity, items: List<SaleItemEntity>, out: File) {
        val width = (widthMm * PT_PER_MM).toInt()
        val height = draw(null, width, sale, items).toInt() + 8
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, 1).create())
        draw(page.canvas, width, sale, items)
        doc.finishPage(page)
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    /** Lays out the receipt; draws when [c] is not null. Returns the total height used. */
    internal fun draw(c: Canvas?, width: Int, sale: SaleEntity, items: List<SaleItemEntity>): Float {
        val wide = widthMm >= 80
        val margin = if (wide) 8f else 5f
        val size = if (wide) 8.6f else 7.2f
        val mono = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val body = Paint().apply { textSize = size; typeface = mono; isAntiAlias = true; color = 0xFF000000.toInt() }
        val bold = Paint(body).apply { typeface = monoBold }
        val title = Paint(bold).apply { textSize = size * 1.45f }
        val big = Paint(bold).apply { textSize = size * 1.25f }
        val sym = s.currency.symbol.trim()
        val left = margin
        val right = width - margin
        val maxW = right - left
        var y = margin

        fun line(text: String, p: Paint = body, align: Paint.Align = Paint.Align.LEFT) {
            wrap(text, p, maxW).forEach { part ->
                y += p.textSize * 1.25f
                val x = when (align) { Paint.Align.CENTER -> left + (maxW - p.measureText(part)) / 2; Paint.Align.RIGHT -> right - p.measureText(part); else -> left }
                c?.drawText(part, x, y, p)
            }
        }
        fun pair(k: String, v: String, p: Paint = body) {
            y += p.textSize * 1.25f
            val vw = p.measureText(v)
            c?.drawText(ellipsize(k, p, maxW - vw - 4), left, y, p)
            c?.drawText(v, right - vw, y, p)
        }
        fun rule(ch: Char = '-') {
            y += size * 0.9f
            var dash = ""; while (body.measureText(dash + ch) <= maxW) dash += ch
            c?.drawText(dash, left, y, body)
            y += size * 0.35f
        }
        fun amount(v: Long) = Money.format(v, sym)

        line(s.businessName.ifBlank { "Your Business" }, title, Paint.Align.CENTER)
        listOf(s.businessAddress, s.businessPhone.takeIf { it.isNotBlank() }?.let { "Phone: $it" } ?: "",
            if (s.taxId.isNotBlank()) "Tax ID: ${s.taxId}" else "")
            .filter { it.isNotBlank() }.forEach { line(it, body, Paint.Align.CENTER) }
        rule('=')
        pair("Invoice", sale.invoiceNo, bold)
        pair("Date", Dates.format(sale.date, s.dateFormat) + " " + Dates.format(sale.date, "HH:mm"))
        pair("Customer", sale.customerName.ifBlank { "Walk-in" })
        if (sale.status == DocStatus.CANCELLED) line("*** CANCELLED ***", bold, Paint.Align.CENTER)
        rule()
        items.forEach { i ->
            line(i.productName, bold)
            pair("  ${Qty.format(i.qtyMilli)} ${i.unit} x ${amount(i.unitPrice)}", amount(i.lineTotal))
            if (i.returnedQtyMilli > 0) line("  Returned: ${Qty.format(i.returnedQtyMilli)} ${i.unit}")
        }
        rule()
        val count = items.sumOf { it.qtyMilli }
        pair("Items", "${items.size} (${Qty.format(count)} qty)")
        pair("Subtotal", amount(sale.subtotal))
        if (sale.discount > 0) pair("Discount", "-" + amount(sale.discount))
        if (sale.tax > 0) pair("Tax ${java.math.BigDecimal(sale.taxRateBp).movePointLeft(2).stripTrailingZeros().toPlainString()}%", amount(sale.tax))
        rule('=')
        pair("TOTAL", amount(sale.total), big)
        rule('=')
        if (sale.returnedAmount > 0) pair("Returned", "-" + amount(sale.returnedAmount))
        pair("Paid (${sale.paymentMethod})", amount(sale.paid))
        val due = (sale.total - sale.returnedAmount - sale.paid).coerceAtLeast(0)
        if (due > 0) pair("Balance due", amount(due), bold)
        else if (sale.status != DocStatus.CANCELLED) line(SaleMath.paymentStatus(sale.total, sale.returnedAmount, sale.paid).label.uppercase(), bold, Paint.Align.CENTER)
        if (sale.note.isNotBlank()) { rule(); line("Note: ${sale.note}") }
        rule()
        if (s.receiptFooter.isNotBlank()) line(s.receiptFooter, body, Paint.Align.CENTER)
        line("Powered by Ventory Pro", Paint(body).apply { textSize = size * 0.8f }, Paint.Align.CENTER)
        y += size * 2.5f   // paper feed before the cut
        return y
    }

    private fun wrap(text: String, p: Paint, max: Float): List<String> {
        if (p.measureText(text) <= max) return listOf(text)
        val out = mutableListOf<String>()
        var cur = ""
        for (word in text.split(' ')) {
            val next = if (cur.isEmpty()) word else "$cur $word"
            if (p.measureText(next) <= max) { cur = next; continue }
            if (cur.isNotEmpty()) out += cur
            cur = word
            while (p.measureText(cur) > max) {   // very long word: hard-break
                var n = cur.length; while (n > 1 && p.measureText(cur.take(n)) > max) n--
                out += cur.take(n); cur = cur.drop(n)
            }
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    private fun ellipsize(text: String, paint: Paint, max: Float): String {
        if (paint.measureText(text) <= max) return text
        var t = text
        while (t.isNotEmpty() && paint.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }
}

object Printing {
    /** Page size for a receipt: exact paper width; height of the rendered receipt. */
    fun receiptMedia(widthMm: Int, heightPt: Int): PrintAttributes.MediaSize {
        val wMils = (widthMm / 25.4f * 1000).toInt()
        val hMils = (heightPt / 72f * 1000).toInt().coerceAtLeast(wMils)
        return PrintAttributes.MediaSize("VENTORY_${widthMm}MM", "Receipt ${widthMm} mm", wMils, hMils)
    }

    /**
     * Opens Android's print dialog for a ready PDF. Works with any installed print service, including
     * Bluetooth/USB thermal printer services. [context] must be an Activity.
     */
    fun print(context: Context, file: File, jobName: String, media: PrintAttributes.MediaSize?) {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attrs = PrintAttributes.Builder().apply {
            if (media != null) {
                setMediaSize(media)
                setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            }
        }.build()
        pm.print(jobName, PdfFileAdapter(file, jobName), attrs)
    }

    fun pageHeightPt(file: File): Int = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            android.graphics.pdf.PdfRenderer(fd).use { r -> r.openPage(0).use { it.height } }
        }
    }.getOrDefault(600)
}

private class PdfFileAdapter(private val file: File, private val name: String) : PrintDocumentAdapter() {
    override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal, cb: LayoutResultCallback, extras: Bundle?) {
        if (cancel.isCanceled) { cb.onLayoutCancelled(); return }
        cb.onLayoutFinished(PrintDocumentInfo.Builder("$name.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN).build(), true)
    }

    override fun onWrite(pages: Array<out PageRange>, dest: ParcelFileDescriptor, cancel: CancellationSignal, cb: WriteResultCallback) {
        try {
            FileInputStream(file).use { input -> FileOutputStream(dest.fileDescriptor).use { input.copyTo(it) } }
            if (cancel.isCanceled) cb.onWriteCancelled() else cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            cb.onWriteFailed(e.message)
        }
    }
}
