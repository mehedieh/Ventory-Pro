package com.mehedieh.ventorypro.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mehedieh.ventorypro.BuildConfig
import com.mehedieh.ventorypro.licensing.Entitlement
import com.mehedieh.ventorypro.licensing.Feature
import com.mehedieh.ventorypro.licensing.LicenseManager
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.BtnStyle
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class PremiumViewModel @Inject constructor(val license: LicenseManager) : BaseViewModel() {
    var code by mutableStateOf("")
    var licenseKey by mutableStateOf("")
    val request get() = license.activationRequest(code)

    fun apply(key: String = licenseKey) {
        val err = license.applyLicense(key)
        if (err == null) { licenseKey = ""; message("Premium activated. Thank you!") } else message(err)
    }
    fun remove() { license.removeLicense(); message("License removed from this device") }
}

@Composable
fun PremiumScreen(onBack: () -> Unit, incomingLicense: String?, consumeIncoming: () -> Unit, vm: PremiumViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val ent by vm.license.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val c = V.colors
    var confirmRemove by remember { mutableStateOf(false) }
    LaunchedEffect(incomingLicense) { incomingLicense?.let { vm.licenseKey = it; vm.apply(it); consumeIncoming() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        SubHeader("Premium", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            VCard(Modifier.fillMaxWidth(), color = c.brand) {
                Icon(Icons.Rounded.WorkspacePremium, null, tint = c.onBrand, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                when (val e = ent) {
                    is Entitlement.Premium -> {
                        Text("Premium is active", style = MaterialTheme.typography.headlineSmall, color = c.onBrand)
                        Text(
                            if (e.expiresAt == 0L) "Lifetime license${e.licensee?.let { " · $it" } ?: ""}. Works offline, forever, on this device."
                            else if (e.inGracePeriod) "Your ${e.plan.name.lowercase()} plan expired on ${date(e.expiresAt)}. Renew soon — grace period active."
                            else "${e.plan.name.lowercase().replaceFirstChar { it.uppercase() }} plan · valid until ${date(e.expiresAt)}",
                            style = MaterialTheme.typography.bodyMedium, color = c.onBrand.copy(alpha = 0.9f))
                        Text("License ${e.licenseId}", style = MaterialTheme.typography.labelSmall, color = c.onBrand.copy(alpha = 0.75f), modifier = Modifier.padding(top = 6.dp))
                    }
                    is Entitlement.Expired -> {
                        Text("Subscription expired", style = MaterialTheme.typography.headlineSmall, color = c.onBrand)
                        Text("Expired on ${date(e.expiredAt)}. Your data is safe; Premium features are paused until you renew.", style = MaterialTheme.typography.bodyMedium, color = c.onBrand.copy(alpha = 0.9f))
                    }
                    Entitlement.Free -> {
                        Text("Upgrade to Premium", style = MaterialTheme.typography.headlineSmall, color = c.onBrand)
                        Text("You're on the free plan (up to ${vm.license.config.freeMaxProducts} products).", style = MaterialTheme.typography.bodyMedium, color = c.onBrand.copy(alpha = 0.9f))
                    }
                }
            }
            SectionTitle("Premium includes")
            Feature.entries.forEach { f ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = if (ent.isPremium || vm.license.config.freeHas(f)) c.success else c.brand, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(f.label + if (vm.license.config.freeHas(f)) " (also in free)" else "", style = MaterialTheme.typography.bodyMedium, color = c.text)
                }
            }
            if (vm.license.config.plans.isNotEmpty()) {
                SectionTitle("Plans")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.license.config.plans.forEach { p ->
                        VCard(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.labelMedium, color = c.muted)
                            Text(p.price, style = MaterialTheme.typography.titleLarge, color = c.text)
                            Text(p.period, style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                    }
                }
                if (vm.license.config.purchaseInstructions.isNotBlank())
                    Text(vm.license.config.purchaseInstructions, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
            }
            VCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("Buy Premium or get help", style = MaterialTheme.typography.titleSmall, color = c.text)
                Text("Chat with the developer on WhatsApp: ${whatsappDisplay()}", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 2.dp))
                VButton("Contact on WhatsApp", {
                    openWhatsApp(ctx, buildString {
                        append("Hi, I want to buy Ventory Pro Premium.\n\nPlan: (Monthly / Yearly / Lifetime)\nPaid by bKash, TrxID: \nDevice ID: ${vm.license.deviceId}")
                        vm.request?.let { append("\n\nActivation request:\n$it") }
                    })
                }, Modifier.fillMaxWidth().padding(top = 10.dp), icon = Icons.AutoMirrored.Rounded.Chat, height = 46.dp)
            }

            SectionTitle("Step 1 · Enter your activation code")
            VTextField(vm.code, { vm.code = it.uppercase() }, placeholder = "VENT-PRO-XXXX-XXXX-XXXX-XXXX",
                error = if (vm.code.length > 10 && vm.request == null) "Code looks incomplete or mistyped" else null)
            Text("Device ID: ${vm.license.deviceId}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = c.muted, modifier = Modifier.padding(top = 6.dp))
            vm.request?.let { req ->
                VCard(Modifier.fillMaxWidth().padding(top = 10.dp), color = c.bg) {
                    Text("Your activation request", style = MaterialTheme.typography.labelMedium, color = c.text)
                    SelectionContainer { Text(req, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.text) }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VButton("Copy", { copy(ctx, req) }, Modifier.weight(1f), style = BtnStyle.OUTLINE, icon = Icons.Rounded.ContentCopy, height = 44.dp)
                        VButton("Send on WhatsApp", { shareRequest(ctx, req, vm.license.deviceId) }, Modifier.weight(1.4f), icon = Icons.Rounded.Send, height = 44.dp)
                    }
                    Text("Send this to the developer on WhatsApp (${whatsappDisplay()}) after paying. You'll receive a license key that permanently unlocks Premium on this device — no internet needed after that.",
                        style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
            SectionTitle("Step 2 · Paste your license key")
            VTextField(vm.licenseKey, { vm.licenseKey = it.trim() }, placeholder = "VPL1.…", singleLine = false, minLines = 3)
            VButton("Activate", { vm.apply() }, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = vm.licenseKey.isNotBlank())
            Text("Licenses are verified with a digital signature on your device. Each code can be redeemed once and is bound to one device.",
                style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
            if (ent.isPremium) VButton("Remove license from this device", { confirmRemove = true }, Modifier.fillMaxWidth().padding(top = 16.dp), style = BtnStyle.DANGER_SOFT, height = 44.dp)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmRemove) ConfirmDialog("Remove license?", "Premium will be turned off on this device. Keep your license key — you can paste it again later.",
        "Remove", vm::remove, { confirmRemove = false }, destructive = true)
}

private fun copy(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Ventory Pro activation request", text))
}

private fun shareRequest(ctx: Context, req: String, device: String) {
    val body = "Ventory Pro activation request\n\n$req\n\nDevice ID: $device"
    if (openWhatsApp(ctx, body)) return
    // No WhatsApp or browser: fall back to any app that can send text.
    val contact = BuildConfig.ACTIVATION_CONTACT
    val intent = if (contact.startsWith("mailto:")) Intent(Intent.ACTION_SENDTO, Uri.parse(contact)).putExtra(Intent.EXTRA_SUBJECT, "Ventory Pro activation").putExtra(Intent.EXTRA_TEXT, body)
    else Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body)
    runCatching { ctx.startActivity(Intent.createChooser(intent, "Send activation request")) }
}

/** Opens a WhatsApp chat with the developer, message pre-filled. Returns false if nothing can open it. */
private fun openWhatsApp(ctx: Context, message: String): Boolean = runCatching {
    val url = "https://wa.me/${BuildConfig.SUPPORT_WHATSAPP}?text=" + Uri.encode(message)
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}.isSuccess

/** 8801799453540 -> 01799-453540 for display. */
private fun whatsappDisplay(): String {
    val n = BuildConfig.SUPPORT_WHATSAPP
    val local = if (n.startsWith("880")) "0" + n.removePrefix("880") else "+$n"
    return if (local.length == 11) local.substring(0, 5) + "-" + local.substring(5) else local
}
