package com.mehedieh.ventorypro.ui.screens.reports

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.core.DateRange
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Period
import com.mehedieh.ventorypro.data.db.ProductPerformance
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.repo.PeriodSummary
import com.mehedieh.ventorypro.data.repo.ReportRepository
import com.mehedieh.ventorypro.export.Align
import com.mehedieh.ventorypro.export.ExportService
import com.mehedieh.ventorypro.export.ReportBuilder
import com.mehedieh.ventorypro.export.ReportTable
import com.mehedieh.ventorypro.export.ReportType
import com.mehedieh.ventorypro.export.display
import com.mehedieh.ventorypro.licensing.Feature
import com.mehedieh.ventorypro.licensing.LicenseManager
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.BtnStyle
import com.mehedieh.ventorypro.ui.components.ChipRow
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.Loading
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.MainHeader
import com.mehedieh.ventorypro.ui.components.PremiumLock
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.localToPicker
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.screens.docs.TotalRow
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject

fun ReportType.icon(): ImageVector = when (this) {
    ReportType.SALES -> Icons.AutoMirrored.Rounded.ReceiptLong
    ReportType.PURCHASES -> Icons.Rounded.LocalShipping
    ReportType.EXPENSES -> Icons.Rounded.AccountBalanceWallet
    ReportType.PROFIT_LOSS -> Icons.Rounded.TrendingUp
    ReportType.INVENTORY_VALUATION -> Icons.Rounded.Inventory2
    ReportType.STOCK_MOVEMENT -> Icons.Rounded.SwapVert
    ReportType.LOW_STOCK -> Icons.Rounded.Warning
    ReportType.PRODUCT_PERFORMANCE -> Icons.Rounded.Assessment
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(private val reports: ReportRepository, val license: LicenseManager) : BaseViewModel() {
    val period = MutableStateFlow(Period.MONTH)
    val summary = period.flatMapLatest { reports.observePeriod(Dates.periodRange(it)) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val top = MutableStateFlow<List<ProductPerformance>>(emptyList())
    fun loadTop(p: Period) = viewModelScope.launch { top.value = reports.productPerformance(Dates.periodRange(p)).take(5) }
}

@Composable
fun AnalyticsScreen(navigate: (String) -> Unit, vm: AnalyticsViewModel = hiltViewModel()) {
    val period by vm.period.collectAsStateWithLifecycle()
    val s by vm.summary.collectAsStateWithLifecycle()
    val top by vm.top.collectAsStateWithLifecycle()
    val ent by vm.license.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(period, s) { vm.loadTop(period) }
    val c = V.colors
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { MainHeader("Analytics") }
        item { ChipRow(Period.entries, period, { it.label }, { vm.period.value = it }) }
        item { s?.let { ProfitCard(it, Modifier.padding(16.dp)) { navigate(Routes.report(ReportType.PROFIT_LOSS.name)) } } ?: Loading() }
        if (top.isNotEmpty()) {
            item { SectionTitle("Top products", Modifier.padding(horizontal = 16.dp)) }
            item {
                VCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    val max = top.maxOf { it.revenue }.coerceAtLeast(1)
                    top.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                            Text(p.productName, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(money(p.revenue, true), style = MaterialTheme.typography.titleSmall, color = c.text)
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.bg)) {
                            Box(Modifier.fillMaxWidth(p.revenue.toFloat() / max).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.brand))
                        }
                    }
                }
            }
        }
        item { SectionTitle("Reports", Modifier.padding(horizontal = 16.dp)) }
        items(ReportType.entries) { t ->
            val locked = t.premium && !ent.isPremium
            ListRow(t.title, if (t.usesRange) "Daily, weekly, monthly or custom range" else "Current snapshot",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                leading = { IconBubble(t.icon(), c.brandDeep, c.brandSoft, 40.dp) },
                trailing = { Icon(if (locked) Icons.Rounded.Lock else Icons.Rounded.ArrowOutward, if (locked) "Premium" else null, tint = c.muted, modifier = Modifier.size(18.dp)) },
                onClick = { navigate(Routes.report(t.name)) })
        }
    }
}

@Composable
fun ProfitCard(s: PeriodSummary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = V.colors
    val p = s.pnl
    VCard(modifier.fillMaxWidth(), color = c.brand, onClick = onClick) {
        Text("Net profit", style = MaterialTheme.typography.labelMedium, color = c.onBrand.copy(alpha = 0.85f))
        Text(money(p.netProfit), style = MaterialTheme.typography.headlineLarge, color = c.onBrand)
        Text("Net margin ${"%.1f".format(p.netMarginPct)}% · ${s.sales.count} sales", style = MaterialTheme.typography.bodySmall, color = c.onBrand.copy(alpha = 0.85f))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Revenue" to p.netRevenue, "COGS" to p.cogs, "Expenses" to p.expenses + p.stockLosses).forEach { (k, v) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.onBrand.copy(alpha = 0.14f)).padding(10.dp)) {
                    Text(k, style = MaterialTheme.typography.labelSmall, color = c.onBrand.copy(alpha = 0.85f))
                    Text(money(v, true), style = MaterialTheme.typography.titleSmall, color = c.onBrand, maxLines = 1)
                }
            }
        }
    }
}

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val builder: ReportBuilder,
    private val export: ExportService,
    private val settings: SettingsRepository,
    val license: LicenseManager,
    @ApplicationContext private val context: Context,
    handle: SavedStateHandle,
) : BaseViewModel() {
    val type = runCatching { ReportType.valueOf(handle.get<String>("type") ?: "") }.getOrDefault(ReportType.SALES)
    var period by mutableStateOf<Period?>(Period.MONTH)
    var range by mutableStateOf(Dates.periodRange(Period.MONTH))
    var table by mutableStateOf<ReportTable?>(null)
    var busy by mutableStateOf(false)

    init { load() }

    fun choosePeriod(p: Period) { period = p; range = Dates.periodRange(p); load() }
    fun setCustom(r: DateRange) { period = null; range = r; load() }

    fun load() = launchSafe { table = builder.build(type, range, settings.current()) }

    fun exportCsv() = launchSafe {
        if (!license.has(Feature.CSV_EXPORT)) { message("CSV export is a Premium feature"); return@launchSafe }
        val t = table ?: return@launchSafe
        busy = true
        try { context.startActivity(export.shareIntent(export.csv(t), "text/csv")) } finally { busy = false }
    }

    fun exportPdf() = launchSafe {
        if (!license.has(Feature.PDF_EXPORT)) { message("PDF export is a Premium feature"); return@launchSafe }
        val t = table ?: return@launchSafe
        busy = true
        try { context.startActivity(export.shareIntent(export.pdf(t, settings.current()), "application/pdf")) } finally { busy = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: ReportViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val ent by vm.license.state.collectAsStateWithLifecycle()
    val symbol = LocalAppSettings.current.currency.symbol
    var picking by remember { mutableStateOf(false) }
    val c = V.colors
    Column(Modifier.fillMaxSize()) {
        SubHeader(vm.type.title, onBack)
        if (vm.type.premium && !ent.isPremium) {
            PremiumLock("${vm.type.title} is available with Premium.", { navigate(Routes.PREMIUM) }, Modifier.padding(16.dp))
            return@Column
        }
        if (vm.type.usesRange) {
            val options: List<Period?> = Period.entries + listOf(null)
            ChipRow(options, vm.period, { it?.label ?: "Custom" }, { p ->
                if (p != null) vm.choosePeriod(p)
                else if (vm.license.has(Feature.ADVANCED_ANALYTICS)) picking = true
                else navigate(Routes.PREMIUM)
            }, Modifier.padding(bottom = 8.dp))
        }
        val t = vm.table ?: run { Loading(); return@Column }
        Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (t.summary.isNotEmpty()) item {
                VCard(Modifier.fillMaxWidth()) {
                    t.summary.forEach { (k, v) -> TotalRow(k, v.display(symbol)) }
                }
            }
            item {
                VCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                    if (t.rows.isEmpty()) Text("No records for this period.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(16.dp))
                    else Column(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                        val widths = t.columns.map { (it.weight * 92).dp }
                        Row(Modifier.background(c.brandSoft).padding(vertical = 8.dp, horizontal = 8.dp)) {
                            t.columns.forEachIndexed { i, col ->
                                Text(col.name, style = MaterialTheme.typography.labelMedium, color = c.text, modifier = Modifier.width(widths[i]).padding(horizontal = 4.dp),
                                    textAlign = if (col.align == Align.END) TextAlign.End else TextAlign.Start, maxLines = 1)
                            }
                        }
                        t.rows.take(500).forEach { r ->
                            Row(Modifier.padding(vertical = 7.dp, horizontal = 8.dp)) {
                                r.forEachIndexed { i, cell ->
                                    Text(cell.display(symbol), style = MaterialTheme.typography.bodySmall, color = c.text,
                                        modifier = Modifier.width(widths[i]).padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        textAlign = if (t.columns[i].align == Align.END) TextAlign.End else TextAlign.Start)
                                }
                            }
                        }
                        if (t.rows.size > 500) Text("Showing first 500 of ${t.rows.size} rows. Export for the full report.", style = MaterialTheme.typography.bodySmall,
                            color = c.muted, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton("Export CSV", vm::exportCsv, Modifier.weight(1f), style = BtnStyle.OUTLINE, loading = vm.busy,
                icon = if (vm.license.has(Feature.CSV_EXPORT)) null else Icons.Rounded.Lock)
            VButton("Export PDF", vm::exportPdf, Modifier.weight(1f), loading = vm.busy,
                icon = if (vm.license.has(Feature.PDF_EXPORT)) null else Icons.Rounded.Lock)
        }
    }
    if (picking) {
        val state = rememberDateRangePickerState(initialSelectedStartDateMillis = localToPicker(vm.range.start),
            initialSelectedEndDateMillis = localToPicker(vm.range.end - 1))
        DatePickerDialog(onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({
                    val s = state.selectedStartDateMillis; val e = state.selectedEndDateMillis ?: s
                    if (s != null && e != null) {
                        val from = Instant.ofEpochMilli(s).atZone(ZoneOffset.UTC).toLocalDate()
                        val to = Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate()
                        vm.setCustom(Dates.rangeOf(from, to))
                    }
                    picking = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } }) {
            DateRangePicker(state, Modifier.height(480.dp))
        }
    }
}
