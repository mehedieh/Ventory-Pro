package com.mehedieh.ventorypro.ui.screens.docs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Period
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.DocStatus
import com.mehedieh.ventorypro.data.db.ProductEntity
import com.mehedieh.ventorypro.data.prefs.PAYMENT_METHODS
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.repo.LineInput
import com.mehedieh.ventorypro.data.repo.PartyRepository
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.data.repo.PurchaseInput
import com.mehedieh.ventorypro.data.repo.PurchaseRepository
import com.mehedieh.ventorypro.data.repo.VentoryException
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.DateField
import com.mehedieh.ventorypro.ui.components.BtnStyle
import com.mehedieh.ventorypro.ui.components.ChipRow
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.EmptyState
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.Loading
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.PillButton
import com.mehedieh.ventorypro.ui.components.RoundIcon
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SelectField
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.SuggestField
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PurchaseListViewModel @Inject constructor(repo: PurchaseRepository) : BaseViewModel() {
    val period = MutableStateFlow(Period.MONTH)
    val query = MutableStateFlow("")
    val list = combine(period, query) { p, q -> p to q }
        .flatMapLatest { (p, q) -> Dates.periodRange(p).let { r -> repo.observeList(r.start, r.end, null, q) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun PurchaseListScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: PurchaseListViewModel = hiltViewModel()) {
    val list by vm.list.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        SubHeader("Purchases", onBack) { RoundIcon(Icons.Rounded.Add, "New purchase", { navigate(Routes.PURCHASE_NEW) }, bg = V.colors.brand, tint = V.colors.onBrand) }
        VTextField(q, { vm.query.value = it }, Modifier.padding(horizontal = 16.dp), placeholder = "Search reference or supplier")
        ChipRow(Period.entries, period, { it.label }, { vm.period.value = it }, Modifier.padding(vertical = 10.dp))
        val l = list
        when {
            l == null -> Loading()
            l.isEmpty() -> EmptyState(Icons.Rounded.LocalShipping, "No purchases", "Record stock you buy from suppliers to keep costs accurate.") {
                PillButton("New purchase", { navigate(Routes.PURCHASE_NEW) })
            }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(l, key = { it.id }) { p ->
                    ListRow(p.refNo, "${p.supplierName.ifBlank { "No supplier" }} · ${date(p.date)}", onClick = { navigate(Routes.purchase(p.id)) }, trailing = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money(p.total), style = MaterialTheme.typography.titleSmall, color = V.colors.text)
                            PaymentTag(p.status, p.total, p.returnedAmount, p.paid)
                        }
                    })
                }
            }
        }
    }
}

@HiltViewModel
class PurchaseEditorViewModel @Inject constructor(
    private val repo: PurchaseRepository,
    products: ProductRepository,
    parties: PartyRepository,
    private val settings: SettingsRepository,
) : BaseViewModel() {
    val products = products.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val suppliers = parties.observeSuppliers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val lines = mutableStateListOf<EditLine>()
    var supplier by mutableStateOf("")
    var date by mutableStateOf(System.currentTimeMillis())
    var extra by mutableStateOf("")
    var paid by mutableStateOf<String?>(null)
    var method by mutableStateOf(PAYMENT_METHODS.first())
    var note by mutableStateOf("")
    var saving by mutableStateOf(false)
    var savedId by mutableStateOf<Long?>(null)

    fun add(p: ProductEntity) {
        lines.firstOrNull { it.product.id == p.id }?.let { l -> l.qty = Qty.toInput((l.qtyMilli ?: 0) + Qty.ONE); return }
        lines.add(EditLine(p, "1", Money.toInput(p.purchasePrice)))
    }

    fun subtotal() = lines.sumOf { it.total }
    fun total() = subtotal() + (Money.parse(extra.ifBlank { "0" }) ?: 0)

    fun save() {
        if (lines.any { it.qtyMilli == null || it.qtyMilli!! <= 0 || it.priceMinor == null }) { message("Fix the highlighted item values"); return }
        val ex = Money.parse(extra.ifBlank { "0" }) ?: run { message("Enter a valid additional cost"); return }
        val paidMinor = paid?.let { Money.parse(it.ifBlank { "0" }) ?: run { message("Enter a valid paid amount"); return } } ?: total()
        val match = suppliers.value.firstOrNull { it.name.equals(supplier.trim(), true) }
        saving = true
        launchSafe(onError = { saving = false }) {
            savedId = repo.create(PurchaseInput(match?.id, if (match == null) supplier else "", date,
                lines.map { LineInput(it.product.id, it.qtyMilli!!, it.priceMinor!!) }, ex, paidMinor, method, note, settings.current().purchasePrefix))
        }
    }
}

@Composable
fun PurchaseEditorScreen(onBack: () -> Unit, onSaved: (Long) -> Unit, vm: PurchaseEditorViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val products by vm.products.collectAsStateWithLifecycle()
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val symbol = LocalAppSettings.current.currency.symbol
    LaunchedEffect(vm.savedId) { vm.savedId?.let(onSaved) }
    val total = vm.total()
    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader("New Purchase", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SuggestField(vm.supplier, { vm.supplier = it }, suppliers.map { it.name }, label = "Supplier", placeholder = "Supplier name (optional)")
            DateField("Date", vm.date, { vm.date = it })
            SectionTitle("Items") { PillButton("Add product", { picking = true }, icon = Icons.Rounded.Add) }
            if (vm.lines.isEmpty()) Text("Add the products you received.", style = MaterialTheme.typography.bodySmall, color = V.colors.muted)
            vm.lines.forEach { line -> LineCard(line, "Unit cost", showStock = false) { vm.lines.remove(line) } }
            VTextField(vm.extra, { vm.extra = it }, label = "Additional costs (freight, customs…)", placeholder = "${symbol}0", keyboard = KeyboardType.Decimal)
            Text("Additional costs are spread across items by value and included in product cost.", style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectField("Payment method", PAYMENT_METHODS, vm.method, { it }, { vm.method = it }, Modifier.weight(1f))
                VTextField(vm.paid ?: Money.toInput(total), { vm.paid = it }, Modifier.weight(1f), label = "Amount paid", keyboard = KeyboardType.Decimal)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                PillButton("Paid in full", { vm.paid = null }); PillButton("Unpaid", { vm.paid = "0" })
            }
            VTextField(vm.note, { vm.note = it }, label = "Note", singleLine = false)
            VCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                TotalRow("Goods", money(vm.subtotal()))
                TotalRow("Additional costs", money(total - vm.subtotal()))
                TotalRow("Total", money(total), bold = true)
            }
            Spacer(Modifier.height(16.dp))
        }
        VButton("Save Purchase · ${money(total)}", vm::save, Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
            enabled = vm.lines.isNotEmpty(), loading = vm.saving)
    }
    if (picking) ProductPickerSheet(products, false, { vm.add(it); picking = false }, { picking = false })
}

@HiltViewModel
class PurchaseDetailViewModel @Inject constructor(private val repo: PurchaseRepository, handle: SavedStateHandle) : BaseViewModel() {
    val id = handle.get<String>("id")?.toLongOrNull() ?: 0L
    val doc = repo.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val items = repo.observeItems(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val payments = repo.observePayments(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun cancel() = launchSafe { repo.cancel(id); message("Purchase cancelled and stock removed") }
    fun pay(a: String, m: String) = launchSafe { repo.recordPayment(id, Money.parse(a) ?: throw VentoryException("Enter a valid amount"), m, System.currentTimeMillis(), ""); message("Payment recorded") }
    fun returnItem(itemId: Long, q: String, n: String) = launchSafe { repo.returnItem(id, itemId, Qty.parse(q) ?: throw VentoryException("Enter a valid quantity"), n); message("Return recorded") }
}

@Composable
fun PurchaseDetailScreen(onBack: () -> Unit, vm: PurchaseDetailViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val d by vm.doc.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    var cancel by remember { mutableStateOf(false) }
    var pay by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    val c = V.colors
    Column(Modifier.fillMaxSize()) {
        SubHeader(d?.refNo ?: "Purchase", onBack)
        val p = d ?: run { Loading(); return@Column }
        val due = (p.total - p.returnedAmount - p.paid).coerceAtLeast(0)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                VCard(Modifier.fillMaxWidth()) {
                    Row { Text(p.supplierName.ifBlank { "No supplier" }, style = MaterialTheme.typography.titleLarge, color = c.text, modifier = Modifier.weight(1f)); PaymentTag(p.status, p.total, p.returnedAmount, p.paid) }
                    Text("${date(p.date)} · ${p.paymentMethod}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Spacer(Modifier.height(10.dp))
                    TotalRow("Goods", money(p.subtotal)); TotalRow("Additional costs", money(p.extraCost)); TotalRow("Total", money(p.total), bold = true)
                    if (p.returnedAmount > 0) TotalRow("Returned", "−" + money(p.returnedAmount))
                    TotalRow("Paid", money(p.paid)); TotalRow("Payable", money(due), bold = true, color = if (due > 0) c.danger else c.success)
                    if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            if (p.status == DocStatus.ACTIVE) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (due > 0) VButton("Record payment", { pay = true }, Modifier.weight(1f), height = 46.dp)
                    VButton("Return items", { returning = true }, Modifier.weight(1f), style = BtnStyle.SOFT, height = 46.dp)
                    VButton("Cancel", { cancel = true }, Modifier.weight(0.8f), style = BtnStyle.DANGER_SOFT, height = 46.dp)
                }
            }
            item { SectionTitle("Items") }
            items(items, key = { "item-${it.id}" }) { i ->
                ListRow(i.productName, "${Qty.format(i.qtyMilli)} ${i.unit} × ${money(i.unitCost)} (landed ${money(i.landedUnitCost)})" +
                    if (i.returnedQtyMilli > 0) " · ${Qty.format(i.returnedQtyMilli)} returned" else "",
                    trailing = { Text(money(i.lineTotal), style = MaterialTheme.typography.titleSmall, color = c.text) })
            }
            if (payments.isNotEmpty()) {
                item { SectionTitle("Payments") }
                items(payments, key = { "pay-${it.id}" }) { pm ->
                    ListRow(if (pm.amount < 0) "Refund from supplier" else "Payment", "${date(pm.date)} · ${pm.method}",
                        trailing = { Text(money(pm.amount), style = MaterialTheme.typography.titleSmall, color = if (pm.amount < 0) c.success else c.text) })
                }
            }
        }
        if (cancel) ConfirmDialog("Cancel this purchase?", "Received stock that has not been returned is removed from inventory and payments are recorded as refunded. This cannot be undone.",
            "Cancel purchase", vm::cancel, { cancel = false }, destructive = true)
        if (pay) PaymentDialog(due, { pay = false }) { a, m -> vm.pay(a, m); pay = false }
        if (returning) ReturnDialog(items.map { Triple(it.id, it.productName, it.qtyMilli - it.returnedQtyMilli) }, { returning = false }) { id, q, n -> vm.returnItem(id, q, n); returning = false }
    }
}
