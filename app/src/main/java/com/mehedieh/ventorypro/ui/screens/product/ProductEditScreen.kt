package com.mehedieh.ventorypro.ui.screens.product

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.mehedieh.ventorypro.core.ImageStore
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.prefs.UNITS
import com.mehedieh.ventorypro.data.repo.PartyRepository
import com.mehedieh.ventorypro.data.repo.ProductInput
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.FieldLabel
import com.mehedieh.ventorypro.ui.components.FieldShape
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.ProductThumb
import com.mehedieh.ventorypro.ui.components.SelectField
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.SuggestField
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProductEditViewModel @Inject constructor(
    private val repo: ProductRepository,
    private val images: ImageStore,
    private val settings: SettingsRepository,
    private val parties: PartyRepository,
    handle: SavedStateHandle,
) : BaseViewModel() {
    val id: Long = handle.get<String>("id")?.toLongOrNull() ?: 0L
    val isNew get() = id == 0L

    var name by mutableStateOf(""); var description by mutableStateOf(""); var sku by mutableStateOf("")
    var barcode by mutableStateOf(""); var category by mutableStateOf(""); var supplier by mutableStateOf("")
    var unit by mutableStateOf("pcs"); var purchasePrice by mutableStateOf(""); var sellingPrice by mutableStateOf("")
    var minStock by mutableStateOf(""); var openingQty by mutableStateOf("0"); var imagePath by mutableStateOf<String?>(null)
    var nameError by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
    var saved by mutableStateOf<Long?>(null)
    var loaded by mutableStateOf(false)

    val categories = repo.observeCategories().map { l -> l.map { it.name } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val suppliers = parties.observeSuppliers().map { l -> l.map { it.name } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            if (!isNew) {
                repo.get(id)?.let { p ->
                    name = p.name; description = p.description; sku = p.sku; barcode = p.barcode.orEmpty(); unit = p.unit
                    purchasePrice = Money.toInput(p.purchasePrice); sellingPrice = Money.toInput(p.sellingPrice)
                    minStock = Qty.toInput(p.minStockMilli); imagePath = p.imagePath
                    category = categoryName(p.categoryId); supplier = supplierName(p.supplierId)
                }
            } else {
                minStock = Qty.toInput(settings.current().defaultMinStockMilli)
            }
            loaded = true
        }
    }

    private suspend fun categoryName(id: Long?): String = id?.let { repo.categoryName(it) }.orEmpty()
    private suspend fun supplierName(id: Long?): String = id?.let { parties.supplier(it)?.name }.orEmpty()

    fun pickImage(uri: Uri) = launchSafe {
        val old = imagePath
        imagePath = images.import(uri)
        if (isNew && old != null) images.delete(old)
    }

    fun removeImage() { imagePath = null }

    /** Uri the camera app should save the photo to. */
    fun cameraUri(): Uri = images.newCameraUri()

    fun cameraResult(uri: Uri, ok: Boolean) = launchSafe {
        try { if (ok) { val old = imagePath; imagePath = images.import(uri); if (isNew && old != null) images.delete(old) } }
        finally { images.clearCameraTemp() }
    }

    fun stepOpening(delta: Int) {
        val cur = Qty.parse(openingQty) ?: 0
        openingQty = Qty.toInput((cur + delta * Qty.ONE).coerceAtLeast(0))
    }

    fun save() {
        nameError = if (name.isBlank()) "Product name is required" else null
        if (nameError != null) return
        val pp = Money.parse(purchasePrice.ifBlank { "0" }); val sp = Money.parse(sellingPrice.ifBlank { "0" })
        val ms = Qty.parse(minStock.ifBlank { "0" }); val oq = Qty.parse(openingQty.ifBlank { "0" })
        if (pp == null || sp == null) { message("Enter valid prices"); return }
        if (ms == null || oq == null) { message("Enter valid quantities"); return }
        saving = true
        launchSafe(onError = { saving = false }) {
            val input = ProductInput(name, description, sku, barcode, category, supplier, unit, pp, sp, ms, imagePath)
            saved = if (isNew) repo.create(input, oq) else { repo.update(id, input); id }
            saving = false
        }
    }
}

@Composable
fun ProductEditScreen(onBack: () -> Unit, onSaved: (Long, Boolean) -> Unit, vm: ProductEditViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val categories by vm.categories.collectAsStateWithLifecycle()
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    val symbol = LocalAppSettings.current.currency.symbol
    var more by remember { mutableStateOf(!vm.isNew) }
    LaunchedEffect(vm.saved) { vm.saved?.let { onSaved(it, vm.isNew) } }
    // Files: the system file manager (any folder, Drive, SD card…). Camera: take a new photo.
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pickImage) }
    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> pendingPhoto?.let { vm.cameraResult(it, ok) }; pendingPhoto = null }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun launchCamera() {
        val uri = vm.cameraUri(); pendingPhoto = uri
        runCatching { camera.launch(uri) }.onFailure { pendingPhoto = null; vm.message("No camera app found") }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else vm.message("Camera permission is needed to take a product photo")
    }
    val takePhoto = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera()
        else cameraPermission.launch(android.Manifest.permission.CAMERA)
    }
    val chooseFile = { runCatching { files.launch(arrayOf("image/*")) }.onFailure { vm.message("No file manager found") }; Unit }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let { vm.barcode = it } }

    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader(if (vm.isNew) "Add Product" else "Edit Product", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // A: product image (camera / file manager)   B: barcode (scan or type)
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VCard(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (vm.imagePath != null) ProductThumb(vm.imagePath, size = 64.dp)
                        else Box(Modifier.size(64.dp).clip(CircleShape).background(V.colors.bg), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, tint = V.colors.text, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Product Image", style = MaterialTheme.typography.titleSmall, color = V.colors.text)
                        if (vm.imagePath != null)
                            Text("Remove", style = MaterialTheme.typography.labelMedium, color = V.colors.danger,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = vm::removeImage).padding(horizontal = 8.dp, vertical = 2.dp))
                        else Text("Optional", style = MaterialTheme.typography.labelSmall, color = V.colors.faint)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniAction(Icons.Rounded.PhotoCamera, "Camera", takePhoto, Modifier.weight(1f), primary = true)
                            MiniAction(Icons.Rounded.FolderOpen, "Files", chooseFile, Modifier.weight(1f))
                        }
                    }
                }
                VCard(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(64.dp).clip(CircleShape).background(V.colors.bg), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.QrCodeScanner, null, tint = V.colors.text, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Barcode", style = MaterialTheme.typography.titleSmall, color = V.colors.text)
                        Text(vm.barcode.ifBlank { "Not added" }, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            color = if (vm.barcode.isBlank()) V.colors.faint else V.colors.text)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniAction(Icons.Rounded.QrCodeScanner, "Scan", { scan.launch(ScanOptions().setPrompt("Scan product barcode").setBeepEnabled(false)) }, Modifier.weight(1f), primary = true)
                            if (vm.barcode.isNotBlank()) MiniAction(Icons.Rounded.Delete, "Clear", { vm.barcode = "" }, Modifier.weight(1f))
                        }
                    }
                }
            }
            VTextField(vm.name, { vm.name = it; vm.nameError = null }, label = "Product Name", error = vm.nameError)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SuggestField(vm.category, { vm.category = it }, categories, Modifier.weight(1f), label = "Category")
                VTextField(vm.sku, { vm.sku = it.uppercase() }, Modifier.weight(1f), label = "SKU", placeholder = "Auto")
            }
            if (vm.isNew) {
                FieldLabel("Quantity")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    VTextField(vm.openingQty, { vm.openingQty = it }, Modifier.weight(0.8f), keyboard = KeyboardType.Decimal)
                    Box(Modifier.weight(1f).height(56.dp).clip(FieldShape).background(V.colors.field).clickable(role = Role.Button) { vm.stepOpening(1) },
                        contentAlignment = Alignment.Center) { Text("Add Stock", color = V.colors.success, style = MaterialTheme.typography.labelLarge) }
                    Box(Modifier.weight(1f).height(56.dp).clip(FieldShape).background(V.colors.field).clickable(role = Role.Button) { vm.stepOpening(-1) },
                        contentAlignment = Alignment.Center) { Text("Remove Stock", color = V.colors.danger, style = MaterialTheme.typography.labelLarge) }
                }
            }
            SuggestField(vm.supplier, { vm.supplier = it }, suppliers, label = "Supplier Name")
            VTextField(vm.sellingPrice, { vm.sellingPrice = it }, label = "Selling Price", placeholder = "${symbol}0.00", keyboard = KeyboardType.Decimal)
            VTextField(vm.purchasePrice, { vm.purchasePrice = it }, label = "Purchase Price (cost)", placeholder = "${symbol}0.00", keyboard = KeyboardType.Decimal)

            Row(Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(10.dp)).clickable { more = !more }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("More details", style = MaterialTheme.typography.titleSmall, color = V.colors.brandDeep, modifier = Modifier.weight(1f))
                Icon(if (more) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = V.colors.brandDeep)
            }
            if (more) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectField("Unit", UNITS.let { if (vm.unit in it) it else it + vm.unit }, vm.unit, { it }, { vm.unit = it }, Modifier.weight(1f))
                    VTextField(vm.minStock, { vm.minStock = it }, Modifier.weight(1f), label = "Low-stock alert at", keyboard = KeyboardType.Decimal)
                }
                VTextField(vm.barcode, { vm.barcode = it.trim() }, label = "Barcode", placeholder = "Scan or type",
                    trailing = { IconButton({ scan.launch(ScanOptions().setPrompt("Scan product barcode").setBeepEnabled(false)) }) { Icon(Icons.Rounded.QrCodeScanner, "Scan barcode") } })
                VTextField(vm.description, { vm.description = it }, label = "Description", singleLine = false, minLines = 3)
            }
            if (!vm.isNew) Text("To change quantity, use Add Stock / Remove Stock on the product page so every change is recorded.",
                style = MaterialTheme.typography.bodySmall, color = V.colors.muted, textAlign = TextAlign.Start, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(16.dp))
        }
        VButton("Save Product", vm::save, Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), loading = vm.saving, enabled = vm.loaded)
    }
}


/** Compact icon + label button that fits half-width cards. */
@Composable
private fun MiniAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    val bg = if (primary) V.colors.brand else V.colors.bg
    val fg = if (primary) V.colors.onBrand else V.colors.text
    Column(modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}
