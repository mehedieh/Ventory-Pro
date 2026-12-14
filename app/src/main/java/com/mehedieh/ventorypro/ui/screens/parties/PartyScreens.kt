package com.mehedieh.ventorypro.ui.screens.parties

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.People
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.data.db.CustomerEntity
import com.mehedieh.ventorypro.data.db.SupplierEntity
import com.mehedieh.ventorypro.data.repo.PartyRepository
import com.mehedieh.ventorypro.data.repo.PurchaseRepository
import com.mehedieh.ventorypro.data.repo.SalesRepository
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.EmptyState
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.Loading
import com.mehedieh.ventorypro.ui.components.PillButton
import com.mehedieh.ventorypro.ui.components.RoundIcon
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.screens.docs.PaymentTag
import com.mehedieh.ventorypro.ui.screens.docs.SaleRow
import com.mehedieh.ventorypro.ui.screens.docs.TotalRow
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private fun isCustomer(kind: String?) = kind != "supplier"

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PartyListViewModel @Inject constructor(repo: PartyRepository, handle: SavedStateHandle) : BaseViewModel() {
    val kind = handle.get<String>("kind") ?: "customer"
    val query = MutableStateFlow("")
    val list = query.flatMapLatest { q -> if (isCustomer(kind)) repo.observeCustomerBalances(q) else repo.observeSupplierBalances(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun PartyListScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: PartyListViewModel = hiltViewModel()) {
    val list by vm.list.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val customer = isCustomer(vm.kind)
    Column(Modifier.fillMaxSize()) {
        SubHeader(if (customer) "Customers" else "Suppliers", onBack) {
            RoundIcon(Icons.Rounded.Add, "Add", { navigate(Routes.partyEdit(vm.kind, 0)) }, bg = V.colors.brand, tint = V.colors.onBrand)
        }
        VTextField(q, { vm.query.value = it }, Modifier.padding(horizontal = 16.dp), placeholder = "Search name or phone")
        val l = list
        when {
            l == null -> Loading()
            l.isEmpty() -> EmptyState(Icons.Rounded.People, if (customer) "No customers" else "No suppliers",
                if (customer) "Customers are added here or automatically when you name them on a sale." else "Suppliers are added here or when you name them on a purchase.") {
                PillButton("Add", { navigate(Routes.partyEdit(vm.kind, 0)) })
            }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(l, key = { it.id }) { p ->
                    ListRow(p.name, listOf(p.phone, "${p.docCount} ${if (customer) "sales" else "purchases"}").filter { it.isNotBlank() }.joinToString(" · "),
                        leading = { IconBubble(Icons.Rounded.People, V.colors.brandDeep, V.colors.brandSoft, 40.dp) },
                        trailing = {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(p.due), style = MaterialTheme.typography.titleSmall, color = if (p.due > 0) V.colors.danger else V.colors.muted)
                                Text("due", style = MaterialTheme.typography.labelSmall, color = V.colors.muted)
                            }
                        },
                        onClick = { navigate(Routes.party(vm.kind, p.id)) })
                }
            }
        }
    }
}

data class PartyInfo(val id: Long, val name: String, val phone: String, val email: String, val address: String, val note: String)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PartyDetailViewModel @Inject constructor(
    private val repo: PartyRepository,
    sales: SalesRepository,
    purchases: PurchaseRepository,
    handle: SavedStateHandle,
) : BaseViewModel() {
    val kind = handle.get<String>("kind") ?: "customer"
    val id = handle.get<String>("id")?.toLongOrNull() ?: 0L
    val info = (if (isCustomer(kind)) repo.observeCustomer(id).map { it?.let { c -> PartyInfo(c.id, c.name, c.phone, c.email, c.address, c.note) } }
    else repo.observeSupplier(id).map { it?.let { s -> PartyInfo(s.id, s.name, s.phone, s.email, s.address, s.note) } })
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val sales = sales.observeList(0, Long.MAX_VALUE, id, "").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val purchases = purchases.observeList(0, Long.MAX_VALUE, id, "").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var deleted by mutableStateOf(false)

    fun delete() = launchSafe {
        if (isCustomer(kind)) repo.customer(id)?.let { repo.deleteCustomer(it) }
        else repo.supplier(id)?.let { repo.deleteSupplier(it) }
        deleted = true
    }
}

@Composable
fun PartyDetailScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: PartyDetailViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val info by vm.info.collectAsStateWithLifecycle()
    val sales by vm.sales.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val customer = isCustomer(vm.kind)
    LaunchedEffect(vm.deleted) { if (vm.deleted) onBack() }
    Column(Modifier.fillMaxSize()) {
        SubHeader(if (customer) "Customer" else "Supplier", onBack) {
            Row {
                RoundIcon(Icons.Rounded.Edit, "Edit", { navigate(Routes.partyEdit(vm.kind, vm.id)) })
                RoundIcon(Icons.Rounded.Delete, "Delete", { confirm = true }, Modifier.padding(start = 6.dp), tint = V.colors.danger)
            }
        }
        val p = info ?: run { Loading(); return@Column }
        val docs = if (customer) sales.filter { it.status == "ACTIVE" }.map { Triple(it.total, it.returnedAmount, it.paid) }
        else purchases.filter { it.status == "ACTIVE" }.map { Triple(it.total, it.returnedAmount, it.paid) }
        val total = docs.sumOf { it.first - it.second }
        val paid = docs.sumOf { it.third }
        val due = docs.sumOf { (it.first - it.second - it.third).coerceAtLeast(0) }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                VCard(Modifier.fillMaxWidth()) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge, color = V.colors.text)
                    listOf(p.phone, p.email, p.address).filter { it.isNotBlank() }.forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = V.colors.muted)
                    }
                    if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall, color = V.colors.muted, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(10.dp))
                    TotalRow(if (customer) "Total sales" else "Total purchases", money(total))
                    TotalRow("Paid", money(paid))
                    TotalRow("Outstanding", money(due), bold = true, color = if (due > 0) V.colors.danger else V.colors.success)
                    if (p.phone.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        VButton("Call ${p.phone}", { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${p.phone}"))) } },
                            Modifier.fillMaxWidth(), icon = Icons.Rounded.Call, height = 44.dp)
                    }
                }
            }
            item { SectionTitle(if (customer) "Sales history" else "Purchase history") }
            if (customer) items(sales, key = { "sale-${it.id}" }) { s -> SaleRow(s) { navigate(Routes.sale(s.id)) } }
            else items(purchases, key = { "pur-${it.id}" }) { d ->
                ListRow(d.refNo, date(d.date), onClick = { navigate(Routes.purchase(d.id)) }, trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(d.total), style = MaterialTheme.typography.titleSmall, color = V.colors.text)
                        PaymentTag(d.status, d.total, d.returnedAmount, d.paid)
                    }
                })
            }
        }
    }
    if (confirm) ConfirmDialog("Delete ${if (customer) "customer" else "supplier"}?",
        "Their past documents stay in your records with the name kept on each document.", "Delete", vm::delete, { confirm = false }, destructive = true)
}

@HiltViewModel
class PartyEditViewModel @Inject constructor(private val repo: PartyRepository, handle: SavedStateHandle) : BaseViewModel() {
    val kind = handle.get<String>("kind") ?: "customer"
    val id = handle.get<String>("id")?.toLongOrNull() ?: 0L
    var name by mutableStateOf(""); var phone by mutableStateOf(""); var email by mutableStateOf("")
    var address by mutableStateOf(""); var note by mutableStateOf(""); var saved by mutableStateOf(false)
    private var createdAt = System.currentTimeMillis()

    init {
        if (id != 0L) viewModelScope.launch {
            if (isCustomer(kind)) repo.customer(id)?.let { name = it.name; phone = it.phone; email = it.email; address = it.address; note = it.note; createdAt = it.createdAt }
            else repo.supplier(id)?.let { name = it.name; phone = it.phone; email = it.email; address = it.address; note = it.note; createdAt = it.createdAt }
        }
    }

    fun save() = launchSafe {
        if (isCustomer(kind)) repo.saveCustomer(CustomerEntity(id, name, phone.trim(), email.trim(), address.trim(), note.trim(), createdAt))
        else repo.saveSupplier(SupplierEntity(id, name, phone.trim(), email.trim(), address.trim(), note.trim(), createdAt))
        saved = true
    }
}

@Composable
fun PartyEditScreen(onBack: () -> Unit, vm: PartyEditViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    LaunchedEffect(vm.saved) { if (vm.saved) onBack() }
    val customer = isCustomer(vm.kind)
    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader((if (vm.id == 0L) "New " else "Edit ") + if (customer) "customer" else "supplier", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            VTextField(vm.name, { vm.name = it }, label = "Name")
            VTextField(vm.phone, { vm.phone = it }, label = "Phone", keyboard = KeyboardType.Phone)
            VTextField(vm.email, { vm.email = it }, label = "Email", keyboard = KeyboardType.Email)
            VTextField(vm.address, { vm.address = it }, label = "Address", singleLine = false)
            VTextField(vm.note, { vm.note = it }, label = "Note", singleLine = false)
        }
        VButton("Save", vm::save, Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), enabled = vm.name.isNotBlank())
    }
}
