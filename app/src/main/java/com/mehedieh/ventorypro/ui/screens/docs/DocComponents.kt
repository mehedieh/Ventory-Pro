package com.mehedieh.ventorypro.ui.screens.docs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.ProductEntity
import com.mehedieh.ventorypro.domain.Costing
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.ProductThumb
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.theme.V

@Stable
class EditLine(val product: ProductEntity, qty: String, price: String) {
    var qty by mutableStateOf(qty)
    var price by mutableStateOf(price)
    val qtyMilli get() = Qty.parse(qty)
    val priceMinor get() = Money.parse(price)
    val total get() = Costing.value(qtyMilli ?: 0, priceMinor ?: 0)
}

@Composable
fun LineCard(line: EditLine, priceLabel: String, showStock: Boolean, onRemove: () -> Unit) {
    val c = V.colors
    VCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProductThumb(line.product.imagePath, size = 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(line.product.name, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
                if (showStock) {
                    val over = (line.qtyMilli ?: 0) > line.product.qtyMilli
                    Text("${Qty.format(line.product.qtyMilli)} ${line.product.unit} available", style = MaterialTheme.typography.bodySmall,
                        color = if (over) c.danger else c.muted)
                } else Text("SKU ${line.product.sku}", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            IconButton(onRemove) { Icon(Icons.Rounded.Close, "Remove ${line.product.name}", tint = c.muted) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            VTextField(line.qty, { line.qty = it }, Modifier.weight(1f), label = "Qty (${line.product.unit})", keyboard = KeyboardType.Decimal,
                error = if (line.qtyMilli == null || line.qtyMilli!! <= 0) "Invalid" else null)
            VTextField(line.price, { line.price = it }, Modifier.weight(1.2f), label = priceLabel, keyboard = KeyboardType.Decimal,
                error = if (line.priceMinor == null) "Invalid" else null)
            Column(Modifier.weight(1f).padding(bottom = 16.dp), horizontalAlignment = Alignment.End) {
                Text("Total", style = MaterialTheme.typography.labelSmall, color = c.muted)
                Text(money(line.total), style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductPickerSheet(products: List<ProductEntity>, showStock: Boolean, onPick: (ProductEntity) -> Unit, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var q by remember { mutableStateOf("") }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r ->
        r.contents?.let { code -> products.firstOrNull { it.barcode == code }?.let(onPick) ?: run { q = code } }
    }
    val filtered = remember(q, products) {
        if (q.isBlank()) products else products.filter { it.name.contains(q, true) || it.sku.contains(q, true) || it.barcode?.contains(q) == true }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = V.colors.bg) {
        Column(Modifier.fillMaxHeight(0.85f).padding(horizontal = 16.dp)) {
            Text("Select product", style = MaterialTheme.typography.titleLarge, color = V.colors.text)
            VTextField(q, { q = it }, placeholder = "Search name, SKU or barcode", leading = { Icon(Icons.Rounded.Search, null) },
                trailing = { IconButton({ scan.launch(ScanOptions().setPrompt("Scan barcode").setBeepEnabled(false)) }) { Icon(Icons.Rounded.QrCodeScanner, "Scan barcode") } },
                modifier = Modifier.padding(vertical = 10.dp))
            if (products.isEmpty()) Text("No products yet. Add products from the Inventory tab first.", color = V.colors.muted, style = MaterialTheme.typography.bodyMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(filtered, key = { it.id }) { p ->
                    ListRow(p.name, if (showStock) "${Qty.format(p.qtyMilli)} ${p.unit} in stock · ${money(p.sellingPrice)}" else "Last cost ${money(p.purchasePrice)}",
                        leading = { ProductThumb(p.imagePath, size = 44.dp) }, onClick = { onPick(p) })
                }
            }
        }
    }
}

@Composable
fun TotalRow(label: String, value: String, bold: Boolean = false, color: androidx.compose.ui.graphics.Color = V.colors.text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (bold) V.colors.text else V.colors.muted, modifier = Modifier.weight(1f))
        Text(value, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, color = color)
    }
}
