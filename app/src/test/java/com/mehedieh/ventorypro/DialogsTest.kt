package com.mehedieh.ventorypro

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mehedieh.ventorypro.data.repo.AdjustKind
import com.mehedieh.ventorypro.ui.screens.docs.PaymentDialog
import com.mehedieh.ventorypro.ui.screens.product.AdjustDialog
import com.mehedieh.ventorypro.ui.theme.VentoryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the text-input dialogs in an edge-to-edge activity and checks their callbacks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun adjustDialogReturnsEnteredValues() {
        var result: Triple<String, String, String>? = null
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent { VentoryTheme { AdjustDialog(AdjustKind.ADD, "৳", {}) { q, c, n -> result = Triple(q, c, n) } } }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("5")
        rule.onAllNodes(hasSetTextAction())[1].performTextInput("12.50")
        rule.onNodeWithText("Save").performClick()
        assertEquals(Triple("5", "12.50", ""), result)
    }

    @Test fun paymentDialogPrefillsDueAmount() {
        var paid: Pair<String, String>? = null
        rule.setContent { VentoryTheme { PaymentDialog(due = 125050, onDismiss = {}) { a, m -> paid = a to m } } }
        rule.onNodeWithText("Save").performClick()
        assertEquals("1250.5" to "Cash", paid)
    }
}
