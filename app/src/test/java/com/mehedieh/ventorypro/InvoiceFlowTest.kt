package com.mehedieh.ventorypro

import android.content.Context
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.repo.FeaturePolicy
import com.mehedieh.ventorypro.data.repo.LineInput
import com.mehedieh.ventorypro.data.repo.ProductInput
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.data.repo.PurchaseInput
import com.mehedieh.ventorypro.data.repo.PurchaseRepository
import com.mehedieh.ventorypro.data.repo.SaleInput
import com.mehedieh.ventorypro.data.repo.SalesRepository
import com.mehedieh.ventorypro.data.repo.StockAlertSink
import com.mehedieh.ventorypro.data.repo.StockLedger
import com.mehedieh.ventorypro.data.repo.StockRules
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression test: opening a paid invoice crashed because the item rows and payment rows in the
 * same list used raw database ids as keys (item #1 and payment #1 collided).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InvoiceFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String) = try {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: Throwable) {
        System.err.println("---- UI tree while waiting for '$text' ----\n" + rule.onRoot(useUnmergedTree = true).printToString())
        throw e
    }

    private fun seedPaidSaleAndPurchase() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.databaseBuilder(ctx, VentoryDatabase::class.java, VentoryDatabase.NAME).allowMainThreadQueries().build()
        val ledger = StockLedger(db)
        val rules = StockRules { false }
        val sink = StockAlertSink { }
        val products = ProductRepository(db, ledger, object : FeaturePolicy { override suspend fun maxProducts() = 1000 }, rules, sink)
        val pid = products.create(ProductInput(name = "Rice 5kg", purchasePrice = 40_000, sellingPrice = 50_000), 10_000)
        val now = System.currentTimeMillis()
        SalesRepository(db, ledger, rules, sink).create(
            SaleInput(customerId = null, newCustomerName = "Pandey", date = now, lines = listOf(LineInput(pid, 1_000, 50_000)),
                discount = 0, taxRateBp = 0, paid = 50_000, paymentMethod = "Cash"))
        PurchaseRepository(db, ledger, rules, sink).create(
            PurchaseInput(supplierId = null, newSupplierName = "Wholesaler", date = now, lines = listOf(LineInput(pid, 2_000, 40_000)),
                extraCost = 0, paid = 80_000, paymentMethod = "Cash"))
        db.close()
    }

    @Test fun openPaidInvoiceAndPurchase() {
        waitForText("Explore Inventory")
        rule.onNodeWithText("Explore Inventory").performClick()
        waitForText("Start using Ventory Pro")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Test Shop")
        rule.onNodeWithText("Start using Ventory Pro").performClick()
        waitForText("Total Stock Value")

        seedPaidSaleAndPurchase()

        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Sales & invoices"))
        rule.onNodeWithText("Sales & invoices").performClick()
        rule.onAllNodesWithText("All time").onFirst().performClick()
        waitForText("INV-")
        rule.onAllNodesWithText("INV-", substring = true).onFirst().performClick()
        waitForText("Balance due")
        waitForText("Payments")
        rule.onNodeWithText("Rice 5kg").assertExists()

        // Purchase details had the same item/payment key collision.
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForText("Sales & invoices")
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Purchases"))
        rule.onAllNodesWithText("Purchases").onFirst().performClick()
        waitForText("PO-")
        rule.onAllNodesWithText("PO-", substring = true).onFirst().performClick()
        waitForText("Wholesaler")
        waitForText("Payments")
    }
}
