package com.mehedieh.ventorypro

import android.graphics.Bitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Dev-only: saves a picture of the Add Product screen when -Dshots.dir is set. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun addProductScreen() {
        val dir = System.getProperty("shots.dir") ?: System.getenv("SHOTS_DIR")
        assumeTrue(dir != null)
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Explore Inventory").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Explore Inventory").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Start using Ventory Pro").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Shop")
        rule.onNodeWithText("Start using Ventory Pro").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Total Stock Value").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Inventory").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Add Product").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Add Product").onFirst().performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Product Image").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File(dir!!).mkdirs()
        File(dir, "add-product.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun posReceipt() {
        val dir = System.getProperty("shots.dir") ?: System.getenv("SHOTS_DIR")
        assumeTrue(dir != null)
        val st = com.mehedieh.ventorypro.data.prefs.AppSettings(businessName = "Rahman Electronics", businessAddress = "12 Station Road, Gopalganj",
            businessPhone = "01799-453540")
        val sale = com.mehedieh.ventorypro.data.db.SaleEntity(invoiceNo = "INV-000001", customerName = "Pandey", date = System.currentTimeMillis(),
            subtotal = 182_000, discount = 2_000, taxRateBp = 500, tax = 9_000, total = 189_000, paid = 189_000, paymentMethod = "bKash", cogs = 0)
        val items = listOf(
            com.mehedieh.ventorypro.data.db.SaleItemEntity(saleId = 1, productId = 1, productName = "Wireless Bluetooth Headphone Pro Max", unit = "pcs", qtyMilli = 1_000, unitPrice = 150_000, unitCost = 0, lineTotal = 150_000),
            com.mehedieh.ventorypro.data.db.SaleItemEntity(saleId = 1, productId = 2, productName = "USB-C Cable", unit = "pcs", qtyMilli = 2_000, unitPrice = 16_000, unitCost = 0, lineTotal = 32_000))
        for (w in listOf(58, 80)) {
            val r = com.mehedieh.ventorypro.export.ReceiptWriter(st.copy(receiptWidthMm = w))
            val scale = 4f
            val pw = (w * 72f / 25.4f).toInt()
            val h = r.draw(null, pw, sale, items)
            val bmp = Bitmap.createBitmap((pw * scale).toInt(), (h * scale).toInt() + 8, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp); c.drawColor(android.graphics.Color.WHITE); c.scale(scale, scale)
            r.draw(c, pw, sale, items)
            File(dir!!).mkdirs()
            File(dir, "receipt-$w.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
