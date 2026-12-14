package com.mehedieh.ventorypro.ui.screens.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.MovementRow
import com.mehedieh.ventorypro.data.db.MovementType
import com.mehedieh.ventorypro.data.db.ProductEntity
import com.mehedieh.ventorypro.data.db.StockStatus
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.repo.AdjustKind
import com.mehedieh.ventorypro.data.repo.DeleteResult
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.data.repo.REF_PURCHASE
import com.mehedieh.ventorypro.data.repo.REF_SALE
import com.mehedieh.ventorypro.domain.Costing
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.BtnStyle
import com.mehedieh.ventorypro.ui.components.SimpleChipRow
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.KeyValue
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.Loading
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.ProductThumb
import com.mehedieh.ventorypro.ui.components.RoundIcon
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.StatusPill
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.dateTime
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ProductHeader(val product: ProductEntity, val category: String?, val supplier: String?)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProductDetailViewModel @Inject constructor(
    private val repo: ProductRepository,
    db: VentoryDatabase,
    handle: SavedStateHandle,
) : BaseViewModel() {
    val id: Long = handle.get<String>("id")?.toLongOrNull() ?: 0L
    val header = repo.observe(id).flatMapLatest { p ->
        if (p == null) flowOf<ProductHeader?>(null) else kotlinx.coroutines.flow.flow<ProductHeader?> {
            emit(ProductHeader(p, p.categoryId?.let { db.categoryDao().get(it)?.name }, p.supplierId?.let { db.partyDao().supplier(it)?.name }))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val movements = db.movementDao().observe(id, 0, Long.MAX_VALUE, 100).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var deleted by mutableStateOf<DeleteResult?>(null)

    fun adjust(kind: AdjustKind, qty: String, cost: String, note: String, done: () -> Unit) {
        val q = Qty.parse(qty) ?: run { message("Enter a valid quantity"); return }
        val c = if (cost.isBlank()) null else Money.parse(cost) ?: run { message("Enter a valid cost"); return }
        launchSafe { repo.adjust(id, kind, q, c, note.trim()); message("${kind.label}: stock updated"); done() }
    }

    fun delete() = launchSafe { deleted = repo.delete(id) }
}

@Composable
fun ProductDetailScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: ProductDetailViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val h by vm.header.collectAsStateWithLifecycle()
    val moves by vm.movements.collectAsStateWithLifecycle()
    var adjust by remember { mutableStateOf<AdjustKind?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val c = V.colors
    LaunchedEffect(vm.deleted) { if (vm.deleted != null) onBack() }

    Column(Modifier.fillMaxSize()) {
        SubHeader("Product Details", onBack) {
            Row {
                RoundIcon(Icons.Rounded.Edit, "Edit product", { navigate(Routes.productEdit(vm.id)) })
                Box {
                    RoundIcon(Icons.Rounded.MoreVert, "More options", { menu = true }, Modifier.padding(start = 6.dp))
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Delete product", color = c.danger) }, { menu = false; confirmDelete = true },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = c.danger) })
                    }
                }
            }
        }
        val header = h
        if (header == null) { Loading(); return@Column }
        val p = header.product
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item {
                VCard(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ProductThumb(p.imagePath, size = 180.dp, bg = c.bg) }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleLarge, color = c.text)
                            Text("SKU: ${p.sku}" + (p.barcode?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        StatusPill(when { p.qtyMilli <= 0 -> StockStatus.OUT; p.qtyMilli <= p.minStockMilli -> StockStatus.LOW; else -> StockStatus.IN })
                    }
                    if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyValue("Quantity", "${Qty.format(p.qtyMilli)} ${p.unit}", bold = true)
                        KeyValue("Category", header.category ?: "—")
                        KeyValue("Selling Price", money(p.sellingPrice))
                        KeyValue("Purchase Price", money(p.purchasePrice))
                        KeyValue("Average cost", money(p.avgCost))
                        KeyValue("Stock value", money(Costing.value(p.qtyMilli.coerceAtLeast(0), p.avgCost)))
                        KeyValue("Supplier", header.supplier ?: "—")
                        KeyValue("Low-stock alert at", "${Qty.format(p.minStockMilli)} ${p.unit}")
                        if (p.sellingPrice > 0 && p.avgCost > 0) {
                            val margin = (p.sellingPrice - p.avgCost) * 100.0 / p.sellingPrice
                            KeyValue("Margin", "%.1f%%".format(margin), valueColor = if (margin < 0) c.danger else c.success)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        VButton("Add Stock", { adjust = AdjustKind.ADD }, Modifier.weight(1f), style = BtnStyle.OUTLINE)
                        VButton("Remove Stock", { adjust = AdjustKind.REMOVE }, Modifier.weight(1f), style = BtnStyle.DANGER)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VButton("Damaged", { adjust = AdjustKind.DAMAGED }, Modifier.weight(1f), style = BtnStyle.SOFT, height = 42.dp)
                        VButton("Returned", { adjust = AdjustKind.RETURNED }, Modifier.weight(1f), style = BtnStyle.SOFT, height = 42.dp)
                        VButton("Count", { adjust = AdjustKind.COUNT }, Modifier.weight(1f), style = BtnStyle.SOFT, height = 42.dp)
                    }
                }
            }
            item { SectionTitle("Stock history") }
            if (moves.isEmpty()) item { Text("No stock movements yet.", style = MaterialTheme.typography.bodySmall, color = c.muted) }
            items(moves, key = { it.id }) { m -> MovementItem(m, navigate) }
        }
    }

    adjust?.let { kind -> AdjustDialog(kind, LocalAppSettings.current.currency.symbol, { adjust = null }) { q, cost, note -> vm.adjust(kind, q, cost, note) { adjust = null } } }
    if (confirmDelete) ConfirmDialog(
        "Delete product?",
        "If this product has sales, purchases or stock history it will be archived (hidden) so your reports stay correct. Otherwise it is removed permanently.",
        "Delete", vm::delete, { confirmDelete = false }, destructive = true,
    )
}

@Composable
fun MovementItem(m: MovementRow, navigate: (String) -> Unit, showProduct: Boolean = false) {
    val c = V.colors
    val incoming = m.qtyMilli > 0
    val icon = when (m.type) {
        MovementType.SALE -> Icons.Rounded.PointOfSale
        MovementType.PURCHASE -> Icons.Rounded.ShoppingCart
        else -> if (incoming) Icons.Rounded.SouthWest else Icons.Rounded.NorthEast
    }
    ListRow(
        title = if (showProduct) m.productName else MovementType.label(m.type),
        subtitle = listOfNotNull(if (showProduct) MovementType.label(m.type) else null, dateTime(m.createdAt), m.note.ifBlank { null }).joinToString(" · "),
        modifier = Modifier.padding(vertical = 4.dp),
        leading = { IconBubble(icon, if (incoming) c.success else c.danger, if (incoming) c.iconGreenSoft else c.iconRedSoft, 40.dp) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text((if (incoming) "+" else "") + Qty.format(m.qtyMilli), style = MaterialTheme.typography.titleSmall, color = if (incoming) c.success else c.danger)
                Text("Bal ${Qty.format(m.balanceAfterMilli)}", style = MaterialTheme.typography.labelSmall, color = c.muted)
            }
        },
        onClick = when (m.refType) {
            REF_SALE -> m.refId?.let { id -> { navigate(Routes.sale(id)) } }
            REF_PURCHASE -> m.refId?.let { id -> { navigate(Routes.purchase(id)) } }
            else -> if (showProduct) ({ navigate(Routes.product(m.productId)) }) else null
        },
    )
}

@Composable
fun AdjustDialog(initial: AdjustKind, symbol: String, onDismiss: () -> Unit, onConfirm: (String, String, String) -> Unit) {
    var kind by remember { mutableStateOf(initial) }
    var qty by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = V.colors.card,
        title = { Text(kind.label, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                SimpleChipRow(AdjustKind.entries, kind, { it.label }, { kind = it }, Modifier.padding(bottom = 4.dp))
                VTextField(qty, { qty = it }, label = if (kind == AdjustKind.COUNT) "Counted quantity on hand" else "Quantity", keyboard = KeyboardType.Decimal)
                if (kind == AdjustKind.ADD) VTextField(cost, { cost = it }, label = "Unit cost (optional)", placeholder = "${symbol} current average", keyboard = KeyboardType.Decimal)
                VTextField(note, { note = it }, label = "Note (optional)", placeholder = when (kind) {
                    AdjustKind.DAMAGED -> "e.g. broken in transit"; AdjustKind.RETURNED -> "e.g. customer return"; else -> "Reason"
                })
                Text(
                    when (kind) {
                        AdjustKind.DAMAGED, AdjustKind.REMOVE -> "Removed stock is valued at average cost and counted as a stock loss in profit & loss."
                        AdjustKind.COUNT -> "Sets stock to the counted quantity and records the difference."
                        else -> "Adds stock and updates the weighted-average cost."
                    },
                    style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(top = 10.dp),
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
        },
        confirmButton = { TextButton({ onConfirm(qty, cost, note) }) { Text("Save", color = V.colors.brandDeep) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = V.colors.muted) } },
    )
}
