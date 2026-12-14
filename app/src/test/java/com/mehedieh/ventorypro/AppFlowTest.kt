package com.mehedieh.ventorypro

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * End-to-end smoke test of the real app (Hilt, Room, DataStore, navigation) on Robolectric:
 * onboarding -> dashboard -> inventory -> add product -> product details -> delete dialog -> inventory list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String) = try {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: Throwable) {
        System.err.println("---- UI tree while waiting for '$text' ----\n" + rule.onRoot(useUnmergedTree = true).printToString())
        throw e
    }

    @Test fun onboardingThenCreateAndViewProduct() {
        waitForText("Explore Inventory")
        rule.onNodeWithText("Explore Inventory").performClick()
        waitForText("Start using Ventory Pro")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Rahman Electronics")
        rule.onNodeWithText("Start using Ventory Pro").performClick()

        waitForText("Total Stock Value")
        rule.onNodeWithText("Stock Flow").assertExists()

        rule.onNodeWithContentDescription("Inventory").performClick()
        waitForText("No products yet")
        rule.onAllNodesWithText("Add Product").onFirst().performClick()

        waitForText("Upload Product Image")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("Wireless Bluetooth Headphone")
        rule.onAllNodes(hasSetTextAction())[5].performTextInput("1500") // fields: name, category, sku, qty, supplier, selling price
        rule.onNodeWithText("Add Stock").performClick()
        rule.onNodeWithText("Add Stock").performClick()
        rule.onNodeWithText("Save Product").performClick()

        waitForText("Product Details")
        waitForText("Wireless Bluetooth Headphone")
        rule.onNode(hasText("2 pcs")).assertExists()

        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("Delete product").performClick()
        waitForText("archived")
        rule.onNodeWithText("Cancel").performClick()
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Opening stock"))
        rule.onNodeWithText("Opening stock").assertExists()

        // Back to inventory: the new product is listed with its status
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("1 products")
        rule.onNodeWithText("Wireless Bluetooth Headphone").assertExists()
        rule.onNodeWithText("In Stock", useUnmergedTree = true).assertExists()
    }
}
