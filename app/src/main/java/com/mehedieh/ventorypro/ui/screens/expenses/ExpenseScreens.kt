package com.mehedieh.ventorypro.ui.screens.expenses

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mehedieh.ventorypro.data.prefs.PAYMENT_METHODS
import com.mehedieh.ventorypro.data.repo.ExpenseRepository
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.DateField
import com.mehedieh.ventorypro.ui.components.ChipRow
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.EmptyState
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.Loading
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.PillButton
import com.mehedieh.ventorypro.ui.components.RoundIcon
import com.mehedieh.ventorypro.ui.components.SelectField
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.SuggestField
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.screens.docs.TotalRow
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ExpenseListViewModel @Inject constructor(repo: ExpenseRepository) : BaseViewModel() {
    val period = MutableStateFlow(Period.MONTH)
    val list = period.flatMapLatest { p -> Dates.periodRange(p).let { repo.observeList(it.start, it.end) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun ExpenseListScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: ExpenseListViewModel = hiltViewModel()) {
    val list by vm.list.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        SubHeader("Expenses", onBack) { RoundIcon(Icons.Rounded.Add, "Add expense", { navigate(Routes.expenseEdit(0)) }, bg = V.colors.brand, tint = V.colors.onBrand) }
        ChipRow(Period.entries, period, { it.label }, { vm.period.value = it }, Modifier.padding(bottom = 10.dp))
        val l = list
        when {
            l == null -> Loading()
            l.isEmpty() -> EmptyState(Icons.Rounded.AccountBalanceWallet, "No expenses", "Record rent, salaries, transport and other costs to see true profit.") {
                PillButton("Add expense", { navigate(Routes.expenseEdit(0)) })
            }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    VCard(Modifier.fillMaxWidth()) {
                        TotalRow("Total for ${period.label.lowercase()}", money(l.sumOf { it.amount }), bold = true)
                        l.groupBy { it.categoryName ?: "Uncategorised" }.map { it.key to it.value.sumOf { e -> e.amount } }
                            .sortedByDescending { it.second }.forEach { (k, v) -> TotalRow(k, money(v)) }
                    }
                }
                items(l, key = { it.id }) { e ->
                    ListRow(e.description.ifBlank { e.categoryName ?: "Expense" }, "${e.categoryName ?: "Uncategorised"} · ${date(e.date)} · ${e.paymentMethod}",
                        leading = { IconBubble(Icons.Rounded.AccountBalanceWallet, V.colors.danger, V.colors.iconRedSoft, 40.dp) },
                        trailing = { Text(money(e.amount), style = MaterialTheme.typography.titleSmall, color = V.colors.text) },
                        onClick = { navigate(Routes.expenseEdit(e.id)) })
                }
            }
        }
    }
}

@HiltViewModel
class ExpenseEditViewModel @Inject constructor(private val repo: ExpenseRepository, handle: SavedStateHandle) : BaseViewModel() {
    val id = handle.get<String>("id")?.toLongOrNull() ?: 0L
    val categories = repo.observeCategories().map { l -> l.map { it.name } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var category by mutableStateOf(""); var amount by mutableStateOf(""); var description by mutableStateOf("")
    var date by mutableStateOf(System.currentTimeMillis()); var method by mutableStateOf(PAYMENT_METHODS.first())
    var done by mutableStateOf(false)

    init {
        viewModelScope.launch {
            repo.ensureDefaultCategories()
            if (id != 0L) repo.get(id)?.let { e ->
                amount = Money.toInput(e.amount); description = e.description; date = e.date; method = e.paymentMethod
                category = e.categoryId?.let { cid -> categoriesOnce().firstOrNull { it.first == cid }?.second }.orEmpty()
            }
        }
    }
    private suspend fun categoriesOnce() = repo.observeCategories().first().map { it.id to it.name }

    fun save() = launchSafe {
        val a = Money.parse(amount) ?: throw com.mehedieh.ventorypro.data.repo.VentoryException("Enter a valid amount")
        repo.save(id, category, a, description, date, method); done = true
    }
    fun delete() = launchSafe { repo.delete(id); done = true }
}

@Composable
fun ExpenseEditScreen(onBack: () -> Unit, vm: ExpenseEditViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val cats by vm.categories.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(vm.done) { if (vm.done) onBack() }
    val symbol = LocalAppSettings.current.currency.symbol
    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader(if (vm.id == 0L) "Add Expense" else "Edit Expense", onBack) {
            if (vm.id != 0L) RoundIcon(Icons.Rounded.Delete, "Delete expense", { confirm = true }, tint = V.colors.danger)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            VTextField(vm.amount, { vm.amount = it }, label = "Amount", placeholder = "${symbol}0.00", keyboard = KeyboardType.Decimal)
            SuggestField(vm.category, { vm.category = it }, cats, label = "Category")
            VTextField(vm.description, { vm.description = it }, label = "Description")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Date", vm.date, { vm.date = it }, Modifier.weight(1f))
                SelectField("Paid with", PAYMENT_METHODS, vm.method, { it }, { vm.method = it }, Modifier.weight(1f))
            }
        }
        VButton("Save Expense", vm::save, Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), enabled = vm.amount.isNotBlank())
    }
    if (confirm) ConfirmDialog("Delete expense?", "This permanently removes the expense from your records.", "Delete", vm::delete, { confirm = false }, destructive = true)
}
