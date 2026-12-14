package com.mehedieh.ventorypro.ui.screens.docs

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.mehedieh.ventorypro.data.db.SaleEntity
import com.mehedieh.ventorypro.data.prefs.PAYMENT_METHODS
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.repo.LineInput
import com.mehedieh.ventorypro.data.repo.PartyRepository
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.data.repo.SaleInput
import com.mehedieh.ventorypro.data.repo.SalesRepository
import com.mehedieh.ventorypro.domain.PaymentStatus
import com.mehedieh.ventorypro.domain.SaleMath
import com.mehedieh.ventorypro.export.ExportService
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.DateField
import com.mehedieh.ventorypro.ui.components.BtnStyle
import com.mehedieh.ventorypro.ui.components.ChipRow
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.EmptyState
import com.mehedieh.ventorypro.ui.components.KeyValue
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.Loading
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.MainHeader
import com.mehedieh.ventorypro.ui.components.PillButton
import com.mehedieh.ventorypro.ui.components.RoundIcon
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SelectField
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.SuggestField
import com.mehedieh.ventorypro.ui.components.Tag
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import javax.inject.Inject

/* ------------------------------------------------------------------ list */

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SalesListViewModel @Inject constructor(repo: SalesRepository) : BaseViewModel() {
    val period = MutableStateFlow(Period.MONTH)
    val query = MutableStateFlow("")
    val sales = combine(period, query) { p, q -> p to q }
        .flatMapLatest { (p, q) -> Dates.periodRange(p).let { r -> repo.observeList(r.start, r.end, null, q) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun SalesListScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: SalesListViewModel = hiltViewModel()) {
    val sales by vm.sales.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        SubHeader("Sales", onBack) { RoundIcon(Icons.Rounded.Add, "New sale", { navigate(Routes.SALE_NEW) }, bg = V.colors.brand, tint = V.colors.onBrand) }
        VTextField(q, { vm.query.value = it }, Modifier.padding(horizontal = 16.dp), placeholder = "Search invoice or customer")
        ChipRow(Period.entries, period, { it.label }, { vm.period.value = it }, Modifier.padding(vertical = 10.dp))
        val list = sales
        when {
            list == null -> Loading()
            list.isEmpty() -> EmptyState(Icons.AutoMirrored.Rounded.ReceiptLong, "No sales", "Sales you record in this period appear here.") {
                PillButton("New sale", { navigate(Routes.SALE_NEW) })
            }
            else -> {
                val active = list.filter { it.status == DocStatus.ACTIVE }
                Text("${active.size} invoice${if (active.size == 1) "" else "s"} · ${money(active.sumOf { it.total - it.returnedAmount })}", style = MaterialTheme.typography.labelMedium,
                    color = V.colors.muted, modifier = Modifier.padding(horizontal = 20.dp))
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { s -> SaleRow(s) { navigate(Routes.sale(s.id)) } }
                }
            }
        }
    }
}

@Composable
fun SaleRow(s: SaleEntity, onClick: () -> Unit) {
    ListRow(s.invoiceNo, "${s.customerName.ifBlank { "Walk-in customer" }} · ${date(s.date)}", onClick = onClick, trailing = {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
            Text(money(s.total), style = MaterialTheme.typography.titleSmall, color = V.colors.text)
            PaymentTag(s.status, s.total, s.returnedAmount, s.paid)
        }
    })
}

@Composable
fun PaymentTag(status: String, total: Long, returned: Long, paid: Long) {
    val c = V.colors
    if (status == DocStatus.CANCELLED) { Tag("Cancelled", c.muted, c.bg); return }
    when (SaleMath.paymentStatus(total, returned, paid)) {
        PaymentStatus.PAID -> Tag("Paid", c.success, c.successSoft)
        PaymentStatus.PARTIAL -> Tag("Partial", c.warning, c.warningSoft)
        PaymentStatus.UNPAID -> Tag("Unpaid", c.danger, c.dangerSoft)
    }
}

/* ------------------------------------------------------------------ editor */

@HiltViewModel
class SaleEditorViewModel @Inject constructor(
    private val sales: SalesRepository,
    products: ProductRepository,
    parties: PartyRepository,
    private val settings: SettingsRepository,
) : BaseViewModel() {
    val products = products.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customers = parties.observeCustomers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val lines = mutableStateListOf<EditLine>()
    var customer by mutableStateOf("")
    var date by mutableStateOf(System.currentTimeMillis())
    var discount by mutableStateOf("")
    var taxPct by mutableStateOf("0")
    var paid by mutableStateOf<String?>(null) // null = follow total (paid in full)
    var method by mutableStateOf(PAYMENT_METHODS.first())
    var note by mutableStateOf("")
    var saving by mutableStateOf(false)
    var savedId by mutableStateOf<Long?>(null)

    init { viewModelScope.launch { taxPct = BigDecimal(settings.current().defaultTaxBp).movePointLeft(2).stripTrailingZeros().toPlainString() } }

    fun add(p: ProductEntity) {
        lines.firstOrNull { it.product.id == p.id }?.let { l -> l.qty = Qty.toInput((l.qtyMilli ?: 0) + Qty.ONE); return }
        lines.add(EditLine(p, "1", Money.toInput(p.sellingPrice)))
    }

    val taxBp: Int? get() = runCatching { BigDecimal(taxPct.ifBlank { "0" }).movePointRight(2).intValueExact() }.getOrNull()
    fun totals() = SaleMath.totals(lines.map { (it.qtyMilli ?: 0) to (it.priceMinor ?: 0) }, Money.parse(discount.ifBlank { "0" }) ?: 0, taxBp ?: 0)

    fun save() {
        if (lines.any { it.qtyMilli == null || it.qtyMilli!! <= 0 || it.priceMinor == null }) { message("Fix the highlighted item values"); return }
        val tax = taxBp ?: run { message("Enter a valid tax rate"); return }
        val disc = Money.parse(discount.ifBlank { "0" }) ?: run { message("Enter a valid discount"); return }
        val t = totals()
        val paidMinor = paid?.let { Money.parse(it.ifBlank { "0" }) ?: run { message("Enter a valid paid amount"); return } } ?: t.total
        val match = customers.value.firstOrNull { it.name.equals(customer.trim(), true) }
        saving = true
        launchSafe(onError = { saving = false }) {
            val s = settings.current()
            savedId = sales.create(SaleInput(match?.id, if (match == null) customer else "", date,
                lines.map { LineInput(it.product.id, it.qtyMilli!!, it.priceMinor!!) }, disc, tax, paidMinor, method, note, s.invoicePrefix))
        }
    }
}

@Composable
fun SaleEditorScreen(onBack: () -> Unit, onSaved: (Long) -> Unit, vm: SaleEditorViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val products by vm.products.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val symbol = LocalAppSettings.current.currency.symbol
    LaunchedEffect(vm.savedId) { vm.savedId?.let(onSaved) }
    val t = vm.totals()

    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader("New Sale", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SuggestField(vm.customer, { vm.customer = it }, customers.map { it.name }, label = "Customer", placeholder = "Walk-in customer")
            DateField("Date", vm.date, { vm.date = it })
            SectionTitle("Items") { PillButton("Add product", { picking = true }, icon = Icons.Rounded.Add) }
            if (vm.lines.isEmpty()) Text("No items yet. Tap “Add product” or scan a barcode.", style = MaterialTheme.typography.bodySmall, color = V.colors.muted)
            vm.lines.forEach { line -> LineCard(line, "Price", showStock = true) { vm.lines.remove(line) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VTextField(vm.discount, { vm.discount = it }, Modifier.weight(1f), label = "Discount", placeholder = "${symbol}0", keyboard = KeyboardType.Decimal)
                VTextField(vm.taxPct, { vm.taxPct = it }, Modifier.weight(1f), label = "Tax %", keyboard = KeyboardType.Decimal)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectField("Payment method", PAYMENT_METHODS, vm.method, { it }, { vm.method = it }, Modifier.weight(1f))
                VTextField(vm.paid ?: Money.toInput(t.total), { vm.paid = it }, Modifier.weight(1f), label = "Amount paid", keyboard = KeyboardType.Decimal)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                PillButton("Paid in full", { vm.paid = null }); PillButton("Unpaid", { vm.paid = "0" })
            }
            VTextField(vm.note, { vm.note = it }, label = "Note", singleLine = false)
            VCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                TotalRow("Subtotal", money(t.subtotal))
                if (t.discount > 0) TotalRow("Discount", "−" + money(t.discount))
                if (t.tax > 0) TotalRow("Tax", money(t.tax))
                TotalRow("Total", money(t.total), bold = true)
                val paid = vm.paid?.let { Money.parse(it) } ?: t.total
                TotalRow("Due", money((t.total - (paid ?: 0)).coerceAtLeast(0)), color = if (t.total - (paid ?: 0) > 0) V.colors.danger else V.colors.text)
            }
            Spacer(Modifier.height(16.dp))
        }
        VButton("Complete Sale · ${money(t.total)}", vm::save, Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
            enabled = vm.lines.isNotEmpty(), loading = vm.saving)
    }
    if (picking) ProductPickerSheet(products, true, { vm.add(it); picking = false }, { picking = false })
}

/* ------------------------------------------------------------------ detail */

@HiltViewModel
class SaleDetailViewModel @Inject constructor(
    private val repo: SalesRepository,
    private val export: ExportService,
    private val settings: SettingsRepository,
    @ApplicationContext private val context: Context,
    handle: SavedStateHandle,
) : BaseViewModel() {
    val id = handle.get<String>("id")?.toLongOrNull() ?: 0L
    val sale = repo.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val items = repo.observeItems(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val payments = repo.observePayments(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun cancel() = launchSafe { repo.cancel(id); message("Sale cancelled and stock restored") }
    fun pay(amount: String, method: String) = launchSafe {
        val a = Money.parse(amount) ?: throw com.mehedieh.ventorypro.data.repo.VentoryException("Enter a valid amount")
        repo.recordPayment(id, a, method, System.currentTimeMillis(), ""); message("Payment recorded")
    }
    fun returnItem(itemId: Long, qty: String, note: String) = launchSafe {
        val q = Qty.parse(qty) ?: throw com.mehedieh.ventorypro.data.repo.VentoryException("Enter a valid quantity")
        repo.returnItem(id, itemId, q, note); message("Return recorded and stock updated")
    }
    fun share() = launchSafe {
        val s = sale.value ?: return@launchSafe
        val f = export.invoice(s, repo.items(id), settings.current())
        context.startActivity(export.shareIntent(f, "application/pdf"))
    }

    /** Opened right after saving a new sale (auto-print a receipt once, if enabled in Preferences). */
    val openedAfterSave = handle.get<String>("print") == "1"
    var autoPrintDone = false

    /** POS receipt on 58/80 mm paper through Android printing. [activity] must be an Activity context. */
    fun printReceipt(activity: Context) = launchSafe {
        val s = sale.value ?: return@launchSafe
        val st = settings.current()
        val f = export.receipt(s, repo.items(id), st)
        val media = com.mehedieh.ventorypro.export.Printing.receiptMedia(com.mehedieh.ventorypro.export.ReceiptWriter(st).widthMm,
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.mehedieh.ventorypro.export.Printing.pageHeightPt(f) })
        com.mehedieh.ventorypro.export.Printing.print(activity, f, "Receipt ${s.invoiceNo}", media)
    }

    fun printA4(activity: Context) = launchSafe {
        val s = sale.value ?: return@launchSafe
        val f = export.invoice(s, repo.items(id), settings.current())
        com.mehedieh.ventorypro.export.Printing.print(activity, f, "Invoice ${s.invoiceNo}", android.print.PrintAttributes.MediaSize.ISO_A4)
    }

    /** Receipt PDF to a printer app (e.g. RawBT) or chat. */
    fun shareReceipt() = launchSafe {
        val s = sale.value ?: return@launchSafe
        val f = export.receipt(s, repo.items(id), settings.current())
        context.startActivity(export.shareIntent(f, "application/pdf"))
    }
}

@Composable
fun SaleDetailScreen(onBack: () -> Unit, vm: SaleDetailViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val s by vm.sale.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    var cancel by remember { mutableStateOf(false) }
    var pay by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    var printMenu by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val app = com.mehedieh.ventorypro.ui.components.LocalAppSettings.current
    val c = V.colors
    LaunchedEffect(s != null) {
        if (s != null && vm.openedAfterSave && !vm.autoPrintDone && app.autoPrintReceipt) { vm.autoPrintDone = true; vm.printReceipt(ctx) }
    }
    Column(Modifier.fillMaxSize()) {
        SubHeader(s?.invoiceNo ?: "Sale", onBack) {
            Row {
                Box {
                    RoundIcon(Icons.Rounded.Print, "Print", { printMenu = true })
                    androidx.compose.material3.DropdownMenu(printMenu, { printMenu = false }) {
                        androidx.compose.material3.DropdownMenuItem({ Text("POS receipt (${if (app.receiptWidthMm >= 80) 80 else 58} mm)") }, { printMenu = false; vm.printReceipt(ctx) },
                            leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Print, null) })
                        androidx.compose.material3.DropdownMenuItem({ Text("A4 invoice") }, { printMenu = false; vm.printA4(ctx) },
                            leadingIcon = { androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.ReceiptLong, null) })
                        androidx.compose.material3.DropdownMenuItem({ Text("Share POS receipt") }, { printMenu = false; vm.shareReceipt() },
                            leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Share, null) })
                    }
                }
                RoundIcon(Icons.Rounded.Share, "Share invoice PDF", vm::share, Modifier.padding(start = 6.dp))
            }
        }
        val sale = s ?: run { Loading(); return@Column }
        val due = (sale.total - sale.returnedAmount - sale.paid).coerceAtLeast(0)
        val active = sale.status == DocStatus.ACTIVE
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                VCard(Modifier.fillMaxWidth()) {
                    Row { Text(sale.customerName.ifBlank { "Walk-in customer" }, style = MaterialTheme.typography.titleLarge, color = c.text, modifier = Modifier.weight(1f)); PaymentTag(sale.status, sale.total, sale.returnedAmount, sale.paid) }
                    Text("${date(sale.date)} · ${sale.paymentMethod}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Spacer(Modifier.height(10.dp))
                    TotalRow("Subtotal", money(sale.subtotal))
                    if (sale.discount > 0) TotalRow("Discount", "−" + money(sale.discount))
                    if (sale.tax > 0) TotalRow("Tax (${BigDecimal(sale.taxRateBp).movePointLeft(2).stripTrailingZeros().toPlainString()}%)", money(sale.tax))
                    TotalRow("Total", money(sale.total), bold = true)
                    if (sale.returnedAmount > 0) TotalRow("Returned", "−" + money(sale.returnedAmount))
                    TotalRow("Paid", money(sale.paid))
                    TotalRow("Balance due", money(due), bold = true, color = if (due > 0) c.danger else c.success)
                    TotalRow("Cost of goods", money(sale.cogs))
                    if (sale.note.isNotBlank()) Text(sale.note, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (active) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (due > 0) VButton("Record payment", { pay = true }, Modifier.weight(1f), height = 46.dp)
                    VButton("Return items", { returning = true }, Modifier.weight(1f), style = BtnStyle.SOFT, height = 46.dp)
                    VButton("Cancel", { cancel = true }, Modifier.weight(0.8f), style = BtnStyle.DANGER_SOFT, height = 46.dp)
                }
            }
            item { SectionTitle("Items") }
            items(items, key = { "item-${it.id}" }) { i ->
                ListRow(i.productName, "${Qty.format(i.qtyMilli)} ${i.unit} × ${money(i.unitPrice)}" +
                    if (i.returnedQtyMilli > 0) " · ${Qty.format(i.returnedQtyMilli)} returned" else "",
                    trailing = { Text(money(i.lineTotal), style = MaterialTheme.typography.titleSmall, color = c.text) })
            }
            if (payments.isNotEmpty()) {
                item { SectionTitle("Payments") }
                items(payments, key = { "pay-${it.id}" }) { p ->
                    ListRow(if (p.amount < 0) "Refund" else "Payment", "${date(p.date)} · ${p.method}${if (p.note.isNotBlank()) " · ${p.note}" else ""}",
                        trailing = { Text(money(p.amount), style = MaterialTheme.typography.titleSmall, color = if (p.amount < 0) c.danger else c.success) })
                }
            }
        }
        if (cancel) ConfirmDialog("Cancel this sale?", "Stock for unreturned items goes back into inventory and any payment is recorded as refunded. This cannot be undone.",
            "Cancel sale", vm::cancel, { cancel = false }, destructive = true)
        if (pay) PaymentDialog(due, { pay = false }) { a, m -> vm.pay(a, m); pay = false }
        if (returning) ReturnDialog(items.map { Triple(it.id, it.productName, it.qtyMilli - it.returnedQtyMilli) }, { returning = false }) { id, q, n ->
            vm.returnItem(id, q, n); returning = false
        }
    }
}

@Composable
fun PaymentDialog(due: Long, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var amount by remember { mutableStateOf(Money.toInput(due)) }
    var method by remember { mutableStateOf(PAYMENT_METHODS.first()) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = V.colors.card,
        title = { Text("Record payment") },
        text = { Column {
            Text("Due: ${money(due)}", color = V.colors.muted)
            VTextField(amount, { amount = it }, label = "Amount", keyboard = KeyboardType.Decimal)
            SelectField("Method", PAYMENT_METHODS, method, { it }, { method = it })
        } },
        confirmButton = { TextButton({ onConfirm(amount, method) }) { Text("Save", color = V.colors.brandDeep) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = V.colors.muted) } })
}

@Composable
fun ReturnDialog(items: List<Triple<Long, String, Long>>, onDismiss: () -> Unit, onConfirm: (Long, String, String) -> Unit) {
    val returnable = items.filter { it.third > 0 }
    var selected by remember { mutableStateOf(returnable.firstOrNull()) }
    var qty by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, containerColor = V.colors.card,
        title = { Text("Return items") },
        text = { Column {
            if (returnable.isEmpty()) Text("Everything on this document has already been returned.")
            else {
                SelectField("Item", returnable, selected!!, { "${it.second} (max ${Qty.format(it.third)})" }, { selected = it })
                VTextField(qty, { qty = it }, label = "Quantity to return", keyboard = KeyboardType.Decimal)
                VTextField(note, { note = it }, label = "Reason (optional)")
            }
        } },
        confirmButton = { if (selected != null) TextButton({ onConfirm(selected!!.first, qty, note) }) { Text("Return", color = V.colors.brandDeep) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = V.colors.muted) } })
}
