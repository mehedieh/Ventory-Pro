package com.mehedieh.ventorypro.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mehedieh.ventorypro.ui.LocalSnackbar
import com.mehedieh.ventorypro.ui.MainViewModel
import com.mehedieh.ventorypro.ui.screens.docs.PurchaseDetailScreen
import com.mehedieh.ventorypro.ui.screens.docs.PurchaseEditorScreen
import com.mehedieh.ventorypro.ui.screens.docs.PurchaseListScreen
import com.mehedieh.ventorypro.ui.screens.docs.SaleDetailScreen
import com.mehedieh.ventorypro.ui.screens.docs.SaleEditorScreen
import com.mehedieh.ventorypro.ui.screens.docs.SalesListScreen
import com.mehedieh.ventorypro.ui.screens.expenses.ExpenseEditScreen
import com.mehedieh.ventorypro.ui.screens.expenses.ExpenseListScreen
import com.mehedieh.ventorypro.ui.screens.home.DashboardScreen
import com.mehedieh.ventorypro.ui.screens.inventory.AttentionScreen
import com.mehedieh.ventorypro.ui.screens.inventory.InventoryScreen
import com.mehedieh.ventorypro.ui.screens.parties.PartyDetailScreen
import com.mehedieh.ventorypro.ui.screens.parties.PartyEditScreen
import com.mehedieh.ventorypro.ui.screens.parties.PartyListScreen
import com.mehedieh.ventorypro.ui.screens.product.ProductDetailScreen
import com.mehedieh.ventorypro.ui.screens.product.ProductEditScreen
import com.mehedieh.ventorypro.ui.screens.reports.AnalyticsScreen
import com.mehedieh.ventorypro.ui.screens.reports.ReportScreen
import com.mehedieh.ventorypro.ui.screens.settings.AboutScreen
import com.mehedieh.ventorypro.ui.screens.settings.BackupScreen
import com.mehedieh.ventorypro.ui.screens.settings.BusinessScreen
import com.mehedieh.ventorypro.ui.screens.settings.CategoriesScreen
import com.mehedieh.ventorypro.ui.screens.settings.LegalScreen
import com.mehedieh.ventorypro.ui.screens.settings.MovementsScreen
import com.mehedieh.ventorypro.ui.screens.settings.PreferencesScreen
import com.mehedieh.ventorypro.ui.screens.settings.PremiumScreen
import com.mehedieh.ventorypro.ui.screens.settings.SettingsScreen
import com.mehedieh.ventorypro.ui.theme.V

private data class Tab(val route: String, val nav: String, val icon: ImageVector, val label: String)

private val TABS = listOf(
    Tab(Routes.HOME, Routes.HOME, Icons.Outlined.Home, "Home"),
    Tab(Routes.INVENTORY, Routes.inventory(0), Icons.Outlined.Inventory2, "Inventory"),
    Tab(Routes.ANALYTICS, Routes.ANALYTICS, Icons.Rounded.Insights, "Analytics"),
    Tab(Routes.SETTINGS, Routes.SETTINGS, Icons.Outlined.Settings, "Settings"),
)

@Composable
fun AppNav(main: MainViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val pendingLicense by main.pendingLicense.collectAsStateWithLifecycle()
    val pendingRoute by main.pendingRoute.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLicense) { if (pendingLicense != null && route != Routes.PREMIUM) nav.navigate(Routes.PREMIUM) }
    LaunchedEffect(pendingRoute) { pendingRoute?.let { nav.navigate(it); main.pendingRoute.value = null } }

    CrashReportPrompt()

    Scaffold(
        containerColor = V.colors.bg,
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        bottomBar = { if (route in Routes.tabs) BottomBar(nav, route) },
    ) { pad ->
        NavHost(nav, Routes.HOME, Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            val go: (String) -> Unit = { nav.navigate(it) }
            val back: () -> Unit = { nav.popBackStack() }
            composable(Routes.HOME) { DashboardScreen(go) }
            composable(Routes.INVENTORY, listOf(navArgument("filter") { type = NavType.IntType; defaultValue = 0 })) { InventoryScreen(go) }
            composable(Routes.ANALYTICS) { AnalyticsScreen(go) }
            composable(Routes.SETTINGS) { SettingsScreen(go) }
            composable(Routes.ATTENTION) { AttentionScreen(go, back) }
            composable(Routes.PRODUCT) { ProductDetailScreen(go, back) }
            composable(Routes.PRODUCT_EDIT) {
                ProductEditScreen(back, onSaved = { id, isNew ->
                    if (isNew) nav.navigate(Routes.product(id)) { popUpTo(Routes.PRODUCT_EDIT) { inclusive = true } } else nav.popBackStack()
                })
            }
            composable(Routes.SALES) { SalesListScreen(go, back) }
            composable(Routes.SALE_NEW) { SaleEditorScreen(back, onSaved = { id -> nav.navigate(Routes.sale(id, print = true)) { popUpTo(Routes.SALE_NEW) { inclusive = true } } }) }
            composable(Routes.SALE, listOf(navArgument("print") { type = NavType.StringType; nullable = true; defaultValue = null })) { SaleDetailScreen(back) }
            composable(Routes.PURCHASES) { PurchaseListScreen(go, back) }
            composable(Routes.PURCHASE_NEW) { PurchaseEditorScreen(back, onSaved = { id -> nav.navigate(Routes.purchase(id)) { popUpTo(Routes.PURCHASE_NEW) { inclusive = true } } }) }
            composable(Routes.PURCHASE) { PurchaseDetailScreen(back) }
            composable(Routes.PARTIES) { PartyListScreen(go, back) }
            composable(Routes.PARTY) { PartyDetailScreen(go, back) }
            composable(Routes.PARTY_EDIT) { PartyEditScreen(back) }
            composable(Routes.EXPENSES) { ExpenseListScreen(go, back) }
            composable(Routes.EXPENSE_EDIT) { ExpenseEditScreen(back) }
            composable(Routes.MOVEMENTS) { MovementsScreen(go, back) }
            composable(Routes.CATEGORIES) { CategoriesScreen(back) }
            composable(Routes.REPORT) { ReportScreen(go, back) }
            composable(Routes.BACKUP) { BackupScreen(go, back) }
            composable(Routes.PREMIUM) { PremiumScreen(back, pendingLicense, consumeIncoming = { main.pendingLicense.value = null }) }
            composable(Routes.BUSINESS) { BusinessScreen(back) }
            composable(Routes.PREFERENCES) { PreferencesScreen(back) }
            composable(Routes.ABOUT) { AboutScreen(back) }
            composable(Routes.LEGAL) { e -> LegalScreen(e.arguments?.getString("doc") ?: "privacy", back) }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    val c = V.colors
    Row(
        Modifier.fillMaxWidth().background(c.card).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TABS.forEach { t ->
            val selected = route == t.route
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (selected) c.brandSoft else c.card)
                        .clickable(role = Role.Tab, onClickLabel = t.label) {
                            nav.navigate(t.nav) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icon, t.label, tint = if (selected) c.brandDeep else c.text, modifier = Modifier.size(24.dp)) }
            }
        }
    }
}

/** After an unexpected close, offer to share the saved crash report with the developer. */
@Composable
private fun CrashReportPrompt() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var report by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.mehedieh.ventorypro.core.CrashLog.pending(ctx)) }
    val text = report ?: return
    val dismiss = { com.mehedieh.ventorypro.core.CrashLog.clear(ctx); report = null }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = dismiss,
        containerColor = V.colors.card,
        title = { androidx.compose.material3.Text("Ventory Pro closed unexpectedly") },
        text = { androidx.compose.material3.Text("Sorry about that. Your data is safe. You can send the error report to the developer so it can be fixed. It contains only the error, app version and phone model.") },
        confirmButton = {
            androidx.compose.material3.TextButton({
                runCatching {
                    ctx.startActivity(android.content.Intent.createChooser(
                        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_SUBJECT, "Ventory Pro crash report")
                            .putExtra(android.content.Intent.EXTRA_TEXT, text), "Send crash report"))
                }
                dismiss()
            }) { androidx.compose.material3.Text("Send report", color = V.colors.brandDeep) }
        },
        dismissButton = { androidx.compose.material3.TextButton(dismiss) { androidx.compose.material3.Text("Dismiss", color = V.colors.muted) } },
    )
}
