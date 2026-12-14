package com.mehedieh.ventorypro.ui.screens.inventory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.activity.compose.rememberLauncherForActivityResult
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.ProductListItem
import com.mehedieh.ventorypro.data.db.StockStatus
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.ChipRow
import com.mehedieh.ventorypro.ui.components.EmptyState
import com.mehedieh.ventorypro.ui.components.MainHeader
import com.mehedieh.ventorypro.ui.components.PillButton
import com.mehedieh.ventorypro.ui.components.ProductThumb
import com.mehedieh.ventorypro.ui.components.RoundIcon
import com.mehedieh.ventorypro.ui.components.SearchCircle
import com.mehedieh.ventorypro.ui.components.StatusPill
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

enum class StockFilter(val label: String, val code: Int) { ALL("Total Stock", 0), OUT("Out of Stock", 1), LOW("Low Stock", 2), IN("In Stock", 3) }
enum class SortBy(val label: String, val code: Int) {
    NAME("Name A–Z", 0), QTY_ASC("Lowest stock", 1), QTY_DESC("Highest stock", 2), NEWEST("Newest", 3), VALUE("Stock value", 4), PRICE("Selling price", 5)
}

@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
@HiltViewModel
class InventoryViewModel @Inject constructor(private val repo: ProductRepository, handle: SavedStateHandle) : BaseViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(StockFilter.entries.firstOrNull { it.code == (handle.get<Int>("filter") ?: 0) } ?: StockFilter.ALL)
    val sort = MutableStateFlow(SortBy.NAME)
    val categoryId = MutableStateFlow<Long?>(null)
    val categories = repo.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val items: StateFlow<List<ProductListItem>?> = combine(query.debounce { if (it.isEmpty()) 0L else 200L }, filter, sort, categoryId) { q, f, s, c -> listOf(q, f, s, c) }
        .flatMapLatest { (q, f, s, c) -> repo.observeList(q as String, (f as StockFilter).code, (s as SortBy).code, c as Long?) }
        .map<List<ProductListItem>, List<ProductListItem>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun findBarcode(code: String, open: (Long) -> Unit) = launchSafe {
        val p = repo.findByBarcode(code)
        if (p != null) open(p.id) else { query.value = code; message("No product with barcode $code") }
    }
}

@Composable
fun InventoryScreen(navigate: (String) -> Unit, vm: InventoryViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val items by vm.items.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val catId by vm.categoryId.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let { vm.findBarcode(it) { id -> navigate(Routes.product(id)) } } }

    Column(Modifier.fillMaxSize()) {
        MainHeader("Inventory") { PillButton("Add Product", { navigate(Routes.productEdit(0)) }) }
        AnimatedVisibility(searching) {
            VTextField(query, { vm.query.value = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                placeholder = "Search name, SKU, barcode or category",
                leading = { Icon(Icons.Rounded.Search, null) },
                trailing = { IconButton({ vm.query.value = ""; searching = false }) { Icon(Icons.Rounded.Close, "Close search") } })
        }
        ChipRow(StockFilter.entries, filter, { it.label }, { vm.filter.value = it }, leading = { SearchCircle { searching = !searching } })
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((items?.size ?: 0).let { n -> "$n product${if (n == 1) "" else "s"}" }, style = MaterialTheme.typography.labelMedium, color = V.colors.muted, modifier = Modifier.weight(1f))
            if (categories.isNotEmpty()) {
                var catOpen by remember { mutableStateOf(false) }
                Box {
                    Text(categories.firstOrNull { it.id == catId }?.name ?: "All categories", style = MaterialTheme.typography.labelMedium,
                        color = V.colors.brandDeep, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { catOpen = true }.padding(8.dp))
                    DropdownMenu(catOpen, { catOpen = false }) {
                        DropdownMenuItem({ Text("All categories") }, { vm.categoryId.value = null; catOpen = false })
                        categories.forEach { c -> DropdownMenuItem({ Text(c.name) }, { vm.categoryId.value = c.id; catOpen = false }) }
                    }
                }
            }
            IconButton({ scan.launch(ScanOptions().setPrompt("Scan a product barcode").setBeepEnabled(false).setOrientationLocked(false)) }) {
                Icon(Icons.Rounded.QrCodeScanner, "Scan barcode", tint = V.colors.text)
            }
            Box {
                IconButton({ sortOpen = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort", tint = V.colors.text) }
                DropdownMenu(sortOpen, { sortOpen = false }) {
                    SortBy.entries.forEach { s ->
                        DropdownMenuItem({ Text(s.label, color = if (s == sort) V.colors.brandDeep else V.colors.text) }, { vm.sort.value = s; sortOpen = false })
                    }
                }
            }
        }
        val list = items
        when {
            list == null -> Unit
            list.isEmpty() && query.isBlank() && filter == StockFilter.ALL && catId == null -> EmptyState(
                Icons.Rounded.Inventory2, "No products yet", "Add your first product to start tracking stock, sales and profit.",
            ) { PillButton("Add Product", { navigate(Routes.productEdit(0)) }) }
            list.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No products match this filter.")
            else -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(list, key = { it.id }) { p -> ProductCard(p) { navigate(Routes.product(p.id)) } }
            }
        }
    }
}

@Composable
fun ProductCard(p: ProductListItem, onClick: () -> Unit) {
    val c = V.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = if (pressed) c.brand else c.card
    val fg = if (pressed) Color.White else c.text
    val sub = if (pressed) Color.White.copy(alpha = 0.75f) else c.muted
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductThumb(p.imagePath, size = 60.dp, bg = if (pressed) Color.White else c.bg)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("SKU: ${p.sku}", style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Qty.format(p.qtyMilli)} in Stock", style = MaterialTheme.typography.labelSmall, color = fg)
                val base = p.qtyMilli - p.recentDeltaMilli
                if (p.recentDeltaMilli != 0L) {
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(10.dp).background(sub))
                    val pct = if (base > 0) abs(p.recentDeltaMilli) * 100 / base else 100
                    val up = p.recentDeltaMilli > 0
                    val tint = if (pressed) Color.White else if (up) c.success else c.danger
                    Icon(if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, if (up) "Up" else "Down", Modifier.size(11.dp), tint = tint)
                    Text("$pct%", style = MaterialTheme.typography.labelSmall, color = tint)
                }
                Spacer(Modifier.weight(1f))
                StatusPill(p.status, onBrand = pressed)
            }
        }
    }
}

@Composable
fun AttentionScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: InventoryViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.filter.value = StockFilter.ALL; vm.sort.value = SortBy.QTY_ASC }
    val items by vm.items.collectAsStateWithLifecycle()
    val list = items.orEmpty().filter { it.status != StockStatus.IN }
    Column(Modifier.fillMaxSize()) {
        com.mehedieh.ventorypro.ui.components.SubHeader("Stock alerts", onBack)
        if (items != null && list.isEmpty()) EmptyState(Icons.Rounded.Inventory2, "All stocked up", "No products are low or out of stock.")
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { p -> ProductCard(p) { navigate(Routes.product(p.id)) } }
        }
    }
}
