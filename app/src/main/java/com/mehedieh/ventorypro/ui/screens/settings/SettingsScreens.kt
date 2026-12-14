package com.mehedieh.ventorypro.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.BuildConfig
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.CategoryEntity
import com.mehedieh.ventorypro.data.db.MovementRow
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.prefs.AppSettings
import com.mehedieh.ventorypro.data.prefs.CURRENCIES
import com.mehedieh.ventorypro.data.prefs.DATE_FORMATS
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.prefs.ThemeMode
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.licensing.Entitlement
import com.mehedieh.ventorypro.licensing.LicenseManager
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.EmptyState
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.MainHeader
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SelectField
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.screens.product.MovementItem
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val repo: SettingsRepository,
    val license: LicenseManager,
    private val products: ProductRepository,
    db: VentoryDatabase,
) : BaseViewModel() {
    val categories = products.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val movements = db.movementDao().observe(null, 0, Long.MAX_VALUE, 300).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<MovementRow>())
    fun update(t: (AppSettings) -> AppSettings) = viewModelScope.launch { repo.update(t) }
    fun addCategory(n: String) = launchSafe { products.addCategory(n) }
    fun renameCategory(c: CategoryEntity, n: String) = launchSafe { products.renameCategory(c, n) }
    fun deleteCategory(c: CategoryEntity) = launchSafe { products.deleteCategory(c); message("Category deleted. Its products are now uncategorised.") }
}

@Composable
fun SettingsScreen(navigate: (String) -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val ent by vm.license.state.collectAsStateWithLifecycle()
    val s = LocalAppSettings.current
    val c = V.colors
    Column(Modifier.fillMaxSize()) {
    MainHeader("Settings")
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            val premium = ent as? Entitlement.Premium
            ListRow(
                if (premium != null) "Ventory Pro Premium" else "Free plan",
                when {
                    premium == null && ent is Entitlement.Expired -> "Subscription expired — renew to restore Premium"
                    premium == null -> "Up to ${vm.license.config.freeMaxProducts} products · Upgrade or activate a code"
                    premium.expiresAt == 0L -> "Lifetime license · activated"
                    premium.inGracePeriod -> "Expired ${date(premium.expiresAt)} · grace period"
                    else -> "${premium.plan.name.lowercase().replaceFirstChar { it.uppercase() }} · renews by ${date(premium.expiresAt)}"
                },
                leading = { IconBubble(Icons.Rounded.WorkspacePremium, c.onBrand, c.brand) },
                onClick = { navigate(Routes.PREMIUM) },
            )
        }
        item { SectionTitle("Business") }
        item { Row_(Icons.Rounded.Business, "Business profile", s.businessName.ifBlank { "Add your business details" }) { navigate(Routes.BUSINESS) } }
        item { Row_(Icons.Rounded.Tune, "Preferences", "Currency ${s.currency.code} · ${s.dateFormat} · theme, stock rules") { navigate(Routes.PREFERENCES) } }
        item { Row_(Icons.Rounded.Widgets, "Categories", "Organise your products") { navigate(Routes.CATEGORIES) } }
        item { SectionTitle("Data") }
        item {
            Row_(Icons.Rounded.Backup, "Backup & restore",
                if (s.lastLocalBackupAt == 0L && s.lastDriveBackupAt == 0L) "No backup yet — your data is only on this phone"
                else "Last backup ${date(maxOf(s.lastLocalBackupAt, s.lastDriveBackupAt))}") { navigate(Routes.BACKUP) }
        }
        item {
            Text("All inventory data is stored locally on this device. Google Drive backup is optional and only runs when you choose.",
                style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp))
        }
        item { SectionTitle("About") }
        item { Row_(Icons.Rounded.Info, "About Ventory Pro", "Version ${BuildConfig.VERSION_NAME} · Developer info") { navigate(Routes.ABOUT) } }
        item { Row_(Icons.Rounded.Policy, "Privacy policy", null) { navigate(Routes.legal("privacy")) } }
        item { Row_(Icons.Rounded.Gavel, "Terms & conditions", null) { navigate(Routes.legal("terms")) } }
    }
    }
}

@Composable
private fun Row_(icon: ImageVector, title: String, sub: String?, onClick: () -> Unit) {
    ListRow(title, sub, leading = { IconBubble(icon, V.colors.text, V.colors.bg, 40.dp) }, onClick = onClick,
        trailing = { Icon(Icons.Rounded.ArrowOutward, null, tint = V.colors.muted, modifier = Modifier.size(18.dp)) })
}

@Composable
fun BusinessScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s = LocalAppSettings.current
    var name by remember { mutableStateOf(s.businessName) }
    var owner by remember { mutableStateOf(s.ownerName) }
    var address by remember { mutableStateOf(s.businessAddress) }
    var phone by remember { mutableStateOf(s.businessPhone) }
    var email by remember { mutableStateOf(s.businessEmail) }
    var taxId by remember { mutableStateOf(s.taxId) }
    var invoicePrefix by remember { mutableStateOf(s.invoicePrefix) }
    var purchasePrefix by remember { mutableStateOf(s.purchasePrefix) }
    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader("Business profile", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            VTextField(name, { name = it }, label = "Business name")
            VTextField(owner, { owner = it }, label = "Your name (shown on the dashboard)")
            VTextField(address, { address = it }, label = "Address", singleLine = false)
            VTextField(phone, { phone = it }, label = "Phone", keyboard = KeyboardType.Phone)
            VTextField(email, { email = it }, label = "Email", keyboard = KeyboardType.Email)
            VTextField(taxId, { taxId = it }, label = "Tax / BIN number")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VTextField(invoicePrefix, { invoicePrefix = it.take(8) }, Modifier.weight(1f), label = "Invoice prefix")
                VTextField(purchasePrefix, { purchasePrefix = it.take(8) }, Modifier.weight(1f), label = "Purchase prefix")
            }
            Text("Business details appear on invoices and report exports.", style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(top = 10.dp))
        }
        VButton("Save", {
            vm.update { it.copy(businessName = name.trim(), ownerName = owner.trim(), businessAddress = address.trim(), businessPhone = phone.trim(),
                businessEmail = email.trim(), taxId = taxId.trim(), invoicePrefix = invoicePrefix.ifBlank { "INV-" }, purchasePrefix = purchasePrefix.ifBlank { "PO-" }) }
            onBack()
        }, Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding())
    }
}

@Composable
fun PreferencesScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s = LocalAppSettings.current
    var minStock by remember { mutableStateOf(Qty.toInput(s.defaultMinStockMilli)) }
    var tax by remember { mutableStateOf(BigDecimal(s.defaultTaxBp).movePointLeft(2).stripTrailingZeros().toPlainString()) }
    var footer by remember { mutableStateOf(s.receiptFooter) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.update { it.copy(lowStockNotifications = granted) }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader("Preferences", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SelectField("Currency", CURRENCIES, s.currency, { "${it.code} — ${it.name} (${it.symbol.trim()})" }, { cur -> vm.update { it.copy(currencyCode = cur.code) } })
            Text("Changing currency only changes the symbol shown; amounts are not converted.", style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(top = 4.dp))
            SelectField("Date format", DATE_FORMATS, s.dateFormat, { "$it  (${com.mehedieh.ventorypro.core.Dates.format(System.currentTimeMillis(), it)})" }, { f -> vm.update { it.copy(dateFormat = f) } })
            SelectField("Theme", ThemeMode.entries, s.themeMode, { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } }, { t -> vm.update { it.copy(theme = t.name) } })
            SelectField("Language", listOf("en"), s.language, { "English" }, { })
            SectionTitle("Inventory")
            Toggle("Allow negative stock", "Let sales go through even when stock would drop below zero", s.allowNegativeStock) { v -> vm.update { it.copy(allowNegativeStock = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VTextField(minStock, { minStock = it; Qty.parse(it)?.let { q -> vm.update { s2 -> s2.copy(defaultMinStockMilli = q) } } }, Modifier.weight(1f),
                    label = "Default low-stock level", keyboard = KeyboardType.Decimal)
                VTextField(tax, { tax = it; runCatching { BigDecimal(it).movePointRight(2).intValueExact() }.getOrNull()?.takeIf { bp -> bp in 0..10000 }
                    ?.let { bp -> vm.update { s2 -> s2.copy(defaultTaxBp = bp) } } }, Modifier.weight(1f), label = "Default tax %", keyboard = KeyboardType.Decimal)
            }
            SectionTitle("Receipt printing (POS)")
            SelectField("Receipt paper width", listOf(58, 80), if (s.receiptWidthMm >= 80) 80 else 58,
                { if (it == 58) "58 mm (2 inch, small printers)" else "80 mm (3 inch)" }, { w -> vm.update { it.copy(receiptWidthMm = w) } })
            VTextField(footer, { footer = it.take(120); vm.update { s2 -> s2.copy(receiptFooter = footer) } }, Modifier.padding(top = 8.dp), label = "Receipt footer message")
            Toggle("Print receipt after each sale", "Open the print dialog with a POS receipt as soon as a sale is saved", s.autoPrintReceipt) { v -> vm.update { it.copy(autoPrintReceipt = v) } }
            Text("Works with any Android print service. For Bluetooth thermal printers, install a print service app such as RawBT, then pick your printer in the print dialog. Business name, address and phone on the receipt come from Business profile.",
                style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(top = 4.dp))
            SectionTitle("Notifications")
            Toggle("Low-stock alerts", "Notify when products run low or out of stock", s.lowStockNotifications) { v ->
                if (v && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else vm.update { it.copy(lowStockNotifications = v) }
            }
        }
    }
}

@Composable
fun Toggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListRow(title, sub, Modifier.padding(vertical = 4.dp), trailing = {
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = V.colors.brand, checkedThumbColor = V.colors.onBrand))
    }, onClick = { onChange(!checked) })
}

@Composable
fun CategoriesScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val cats by vm.categories.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    Column(Modifier.fillMaxSize()) {
        SubHeader("Categories", onBack) { com.mehedieh.ventorypro.ui.components.RoundIcon(androidx.compose.material.icons.Icons.Rounded.Widgets, "Add category", { adding = true }, bg = V.colors.brand, tint = V.colors.onBrand) }
        if (cats.isEmpty()) EmptyState(Icons.Rounded.Widgets, "No categories", "Create categories here or type one when adding a product.")
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats, key = { it.id }) { c ->
                ListRow(c.name, trailing = {
                    Row {
                        IconButton({ editing = c }) { Icon(Icons.Rounded.Edit, "Rename ${c.name}", tint = V.colors.muted) }
                        IconButton({ deleting = c }) { Icon(Icons.Rounded.Delete, "Delete ${c.name}", tint = V.colors.danger) }
                    }
                })
            }
        }
    }
    if (adding || editing != null) {
        var name by remember(editing) { mutableStateOf(editing?.name ?: "") }
        AlertDialog(onDismissRequest = { adding = false; editing = null }, containerColor = V.colors.card,
            title = { Text(if (editing == null) "New category" else "Rename category") },
            text = { VTextField(name, { name = it }, label = "Name") },
            confirmButton = { TextButton({ editing?.let { vm.renameCategory(it, name) } ?: vm.addCategory(name); adding = false; editing = null }) { Text("Save") } },
            dismissButton = { TextButton({ adding = false; editing = null }) { Text("Cancel") } })
    }
    deleting?.let { c -> ConfirmDialog("Delete \"${c.name}\"?", "Products in this category are kept and become uncategorised.", "Delete", { vm.deleteCategory(c) }, { deleting = null }, destructive = true) }
}

@Composable
fun MovementsScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val moves by vm.movements.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        SubHeader("Stock history", onBack)
        if (moves.isEmpty()) EmptyState(Icons.Rounded.Widgets, "No stock movements", "Every stock change — sales, purchases, adjustments — is recorded here.")
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            items(moves, key = { it.id }) { m -> MovementItem(m, navigate, showProduct = true) }
            if (moves.size >= 300) item { Text("Showing latest 300. Use the Stock movement report for full history.", style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(12.dp)) }
        }
    }
}
