package com.mehedieh.ventorypro.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.RemoveShoppingCart
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mehedieh.ventorypro.core.Period
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.repo.TxnKind
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.PillButton
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.Tag
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.components.money
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.theme.V
import java.time.LocalTime

@Composable
fun DashboardScreen(navigate: (String) -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val attention by vm.attentionCount.collectAsStateWithLifecycle()
    val settings = LocalAppSettings.current
    val c = V.colors

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(c.brandSoft).clickable { navigate(Routes.BUSINESS) }, contentAlignment = Alignment.Center) {
                    Text(settings.businessName.ifBlank { "V" }.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = c.brandDeep)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val hour = LocalTime.now().hour
                    val (greet, icon) = when (hour) {
                        in 5..11 -> "GOOD MORNING! ^-^" to Icons.Rounded.WbSunny
                        in 12..16 -> "GOOD AFTERNOON!" to Icons.Rounded.WbSunny
                        else -> "GOOD EVENING!" to Icons.Rounded.NightsStay
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, Modifier.size(14.dp), tint = c.text); Spacer(Modifier.width(4.dp))
                        Text(greet, style = MaterialTheme.typography.labelMedium, color = c.text)
                    }
                    Text("${settings.ownerName.ifBlank { settings.businessName.ifBlank { "Welcome" } }} 👋",
                        style = MaterialTheme.typography.headlineMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                PillButton("Sell", { navigate(Routes.SALE_NEW) })
                Spacer(Modifier.width(8.dp))
                Box {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(c.card).clickable(role = Role.Button, onClickLabel = "Stock alerts") { navigate(Routes.ATTENTION) },
                        contentAlignment = Alignment.Center) { Icon(Icons.Rounded.NotificationsNone, "Stock alerts", tint = c.text) }
                    if (attention > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(16.dp).clip(CircleShape).background(c.danger),
                        contentAlignment = Alignment.Center) {
                        Text(if (attention > 9) "9+" else "$attention", color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.8f))
                    }
                }
            }
        }
        item {
            val t = s.totals
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(Modifier.weight(1f), money(t?.stockValue ?: 0, compact = true), "Total Stock Value", Icons.Rounded.MonetizationOn,
                        highlighted = true, onClick = { navigate(Routes.report("INVENTORY_VALUATION")) })
                    StatCard(Modifier.weight(1f), Qty.format(t?.totalQtyMilli ?: 0), "Total Stock", Icons.Rounded.Inventory2,
                        iconTint = c.success, iconBg = c.iconGreenSoft, onClick = { navigate(Routes.inventory(0)) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(Modifier.weight(1f), "%02d".format(t?.outCount ?: 0), "Out of Stock", Icons.Rounded.RemoveShoppingCart,
                        iconTint = c.danger, iconBg = c.iconRedSoft, onClick = { navigate(Routes.inventory(1)) })
                    StatCard(Modifier.weight(1f), "%02d".format(t?.lowCount ?: 0), "Low Stock", Icons.Rounded.MonetizationOn,
                        iconTint = c.warning, iconBg = c.iconYellowSoft, onClick = { navigate(Routes.inventory(2)) })
                }
            }
        }
        item {
            VCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("Stock Flow", style = MaterialTheme.typography.titleLarge, color = c.text)
                        val f = s.flow
                        val now = s.totals?.totalQtyMilli ?: 0
                        val start = now - (f?.netChangeMilli ?: 0)
                        val pct = if (start > 0) (f?.netChangeMilli ?: 0) * 100.0 / start else 0.0
                        val rising = pct >= 0
                        Row {
                            Text((if (rising) "+" else "") + "%.0f%%".format(pct), style = MaterialTheme.typography.labelMedium, color = if (rising) c.success else c.danger)
                            Text(if (rising) " Rise in Total Inventory Units" else " Drop in Total Inventory Units", style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                    }
                    PeriodChip(if (s.flowDays == 5) "Last 5 days" else "Last 7 days", listOf("Last 5 days", "Last 7 days")) {
                        vm.flowDays.value = if (it.startsWith("Last 5")) 5 else 7
                    }
                }
                Spacer(Modifier.height(8.dp))
                s.flow?.let { StockFlowChart(it) }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Legend(c.chartLavender, "Purchased"); Legend(c.chartMint, "Sold"); Legend(c.chartYellow, "Returned"); Legend(c.chartPink, "Adjusted")
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Performance") {
                    PeriodChip(s.period.label, Period.entries.map { it.label }) { l -> vm.period.value = Period.entries.first { it.label == l } }
                }
                val sum = s.summary
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniStat(Modifier.weight(1f), "Sales", money(sum?.pnl?.netRevenue ?: 0, true), (sum?.sales?.count ?: 0).let { n -> "$n invoice${if (n == 1) "" else "s"}" }) { navigate(Routes.SALES) }
                    MiniStat(Modifier.weight(1f), "Purchases", money(sum?.purchases ?: 0, true), "Stock bought") { navigate(Routes.PURCHASES) }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniStat(Modifier.weight(1f), "Expenses", money(sum?.expenses ?: 0, true), "Operating costs") { navigate(Routes.EXPENSES) }
                    val profit = sum?.pnl?.netProfit ?: 0
                    MiniStat(Modifier.weight(1f), "Est. Profit", money(profit, true), "After COGS & expenses",
                        valueColor = if (profit < 0) c.danger else c.success) { navigate(Routes.report("PROFIT_LOSS")) }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniStat(Modifier.weight(1f), "To receive", money(s.receivable, true), "Customer dues") { navigate(Routes.parties("customer")) }
                    MiniStat(Modifier.weight(1f), "To pay", money(s.payable, true), "Supplier dues") { navigate(Routes.parties("supplier")) }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Quick actions")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(Modifier.weight(1f), Icons.Rounded.PointOfSale, "New sale") { navigate(Routes.SALE_NEW) }
                    QuickAction(Modifier.weight(1f), Icons.Rounded.ShoppingCart, "Purchase") { navigate(Routes.PURCHASE_NEW) }
                    QuickAction(Modifier.weight(1f), Icons.Rounded.AccountBalanceWallet, "Expense") { navigate(Routes.expenseEdit(0)) }
                    QuickAction(Modifier.weight(1f), Icons.Rounded.Add, "Product") { navigate(Routes.productEdit(0)) }
                }
                SectionTitle("Manage")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ManageRow(Icons.AutoMirrored.Rounded.ReceiptLong, "Sales & invoices") { navigate(Routes.SALES) }
                    ManageRow(Icons.Rounded.LocalShipping, "Purchases") { navigate(Routes.PURCHASES) }
                    ManageRow(Icons.Rounded.People, "Customers") { navigate(Routes.parties("customer")) }
                    ManageRow(Icons.Rounded.Storefront, "Suppliers") { navigate(Routes.parties("supplier")) }
                    ManageRow(Icons.Rounded.AccountBalanceWallet, "Expenses") { navigate(Routes.EXPENSES) }
                    ManageRow(Icons.Rounded.SwapVert, "Stock history") { navigate(Routes.MOVEMENTS) }
                    ManageRow(Icons.Rounded.Widgets, "Categories") { navigate(Routes.CATEGORIES) }
                }
                SectionTitle("Recent transactions")
            }
        }
        if (s.recent.isEmpty()) item {
            Text("No transactions yet. Record a sale or purchase to see it here.", style = MaterialTheme.typography.bodySmall,
                color = c.muted, modifier = Modifier.padding(horizontal = 20.dp))
        }
        items(s.recent, key = { "${it.kind}-${it.id}" }) { t ->
            val (icon, tint, bg) = when (t.kind) {
                TxnKind.SALE -> Triple(Icons.Rounded.PointOfSale, c.success, c.iconGreenSoft)
                TxnKind.PURCHASE -> Triple(Icons.Rounded.ShoppingCart, c.brandDeep, c.brandSoft)
                TxnKind.EXPENSE -> Triple(Icons.Rounded.AccountBalanceWallet, c.danger, c.iconRedSoft)
            }
            ListRow(
                title = t.title, subtitle = "${t.subtitle} · ${date(t.date)}",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                leading = { IconBubble(icon, tint, bg) },
                trailing = {
                    if (t.cancelled) Tag("Cancelled", c.muted, c.bg)
                    else Text((if (t.kind == TxnKind.SALE) "+" else "−") + money(t.amount), style = MaterialTheme.typography.titleSmall,
                        color = if (t.kind == TxnKind.SALE) c.success else c.text)
                },
                onClick = {
                    navigate(when (t.kind) { TxnKind.SALE -> Routes.sale(t.id); TxnKind.PURCHASE -> Routes.purchase(t.id); TxnKind.EXPENSE -> Routes.expenseEdit(t.id) })
                },
            )
        }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier, value: String, label: String, icon: ImageVector,
    highlighted: Boolean = false, iconTint: Color = V.colors.text, iconBg: Color = V.colors.bg, onClick: () -> Unit,
) {
    val c = V.colors
    val fg = if (highlighted) Color.White else c.text
    VCard(modifier, color = if (highlighted) c.brand else c.card, onClick = onClick, padding = PaddingValues(16.dp)) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (highlighted) Color.White else iconBg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (highlighted) c.text else iconTint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = if (highlighted) Color.White.copy(alpha = 0.85f) else c.muted, modifier = Modifier.weight(1f), maxLines = 1)
            Icon(Icons.Rounded.ArrowOutward, null, tint = fg, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun MiniStat(modifier: Modifier, label: String, value: String, hint: String, valueColor: Color = V.colors.text, onClick: () -> Unit) {
    VCard(modifier, onClick = onClick, padding = PaddingValues(14.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = V.colors.muted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = V.colors.faint, maxLines = 1)
    }
}

@Composable
fun PeriodChip(current: String, options: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(50)).border(1.dp, V.colors.line, RoundedCornerShape(50))
                .clickable(role = Role.DropdownList) { open = true }.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(current, style = MaterialTheme.typography.labelSmall, color = V.colors.muted)
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(16.dp), tint = V.colors.muted)
        }
        DropdownMenu(open, { open = false }) { options.forEach { o -> DropdownMenuItem({ Text(o) }, { onSelect(o); open = false }) } }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color)); Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = V.colors.muted)
    }
}

@Composable
private fun QuickAction(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit) {
    VCard(modifier, onClick = onClick, padding = PaddingValues(vertical = 14.dp, horizontal = 6.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBubble(icon, V.colors.brandDeep, V.colors.brandSoft, 40.dp)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = V.colors.text, maxLines = 1)
        }
    }
}

@Composable
private fun ManageRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListRow(label, leading = { IconBubble(icon, V.colors.text, V.colors.bg, 38.dp) }, onClick = onClick,
        trailing = { Icon(Icons.Rounded.ArrowOutward, null, tint = V.colors.muted, modifier = Modifier.size(18.dp)) })
}
