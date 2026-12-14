package com.mehedieh.ventorypro.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mehedieh.ventorypro.BuildConfig
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.screens.docs.TotalRow
import com.mehedieh.ventorypro.ui.theme.V
import java.time.Year

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val c = V.colors
    Column(Modifier.fillMaxSize()) {
        SubHeader("About", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Text("VENTORY PRO", style = MaterialTheme.typography.displayMedium, color = c.text)
            Text("Precision inventory for growing businesses", style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            VCard(Modifier.fillMaxWidth()) {
                TotalRow("Version", BuildConfig.VERSION_NAME)
                TotalRow("Build", "${BuildConfig.VERSION_CODE} · ${BuildConfig.GIT_SHA}")
                TotalRow("Built", BuildConfig.BUILD_TIME)
                TotalRow("Data storage", "On this device (offline)")
            }
            SectionTitle("Developer")
            VCard(Modifier.fillMaxWidth()) {
                Text("Developed by Mehedi Ackerman", style = MaterialTheme.typography.titleMedium, color = c.text)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListRow("GitHub", "@mehedieh", leading = { IconBubble(Icons.Rounded.Code, c.text, c.bg, 38.dp) }, onClick = { open("https://github.com/mehedieh") })
                    ListRow("Portfolio", "www.mehedieh.cv", leading = { IconBubble(Icons.Rounded.Language, c.text, c.bg, 38.dp) }, onClick = { open("https://www.mehedieh.cv") })
                    ListRow("Instagram", "@mehedhk", leading = { IconBubble(Icons.Rounded.PhotoCamera, c.text, c.bg, 38.dp) }, onClick = { open("https://www.instagram.com/mehedhk") })
                }
            }
            SectionTitle("Open-source")
            Text("Built with Kotlin, Jetpack Compose, Room, Hilt, WorkManager, Coil, OkHttp, Google Tink and ZXing (Apache 2.0). Fonts: Plus Jakarta Sans and Bebas Neue (SIL Open Font License 1.1).",
                style = MaterialTheme.typography.bodySmall, color = c.muted)
            Spacer(Modifier.height(20.dp))
            Text("© ${Year.now().value} Mehedi Ackerman. All rights reserved.", style = MaterialTheme.typography.bodySmall, color = c.muted)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun LegalScreen(doc: String, onBack: () -> Unit) {
    val privacy = doc == "privacy"
    Column(Modifier.fillMaxSize()) {
        SubHeader(if (privacy) "Privacy policy" else "Terms & conditions", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            (if (privacy) PRIVACY else TERMS).forEach { (h, b) ->
                Text(h, style = MaterialTheme.typography.titleSmall, color = V.colors.text, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                Text(b, style = MaterialTheme.typography.bodyMedium, color = V.colors.muted)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private val PRIVACY = listOf(
    "Summary" to "Ventory Pro is an offline app. Your business data stays on your device. There is no account, no analytics, no advertising and no tracking.",
    "Data stored on your device" to "Products, images, stock history, sales, purchases, customers, suppliers, expenses, settings and your license are stored in the app's private storage on this phone. Uninstalling the app deletes this data unless you have a backup.",
    "Backups" to "Backup files are created only when you choose. A backup saved to a file goes wherever you pick (for example Downloads). Backup files are not encrypted; store them somewhere safe.",
    "Google Drive (optional)" to "If you connect Google Drive, the app asks Google for access to a private app-data folder only (drive.appdata scope). It cannot see your other Drive files. Uploads and downloads happen only when you tap Back up, Show backups or Restore. You can disconnect at any time, which revokes access.",
    "Licensing" to "To activate Premium you send the developer an activation request containing your activation code and an anonymous device ID derived from Android's per-app identifier. No other information is collected. License checks happen offline on your device.",
    "Permissions" to "Camera (optional) is used only to scan barcodes. Notifications (optional) are used only for stock alerts. Internet is used only for Google Drive backup and opening links you tap.",
    "Contact" to "Questions: github.com/mehedieh or www.mehedieh.cv",
)

private val TERMS = listOf(
    "Use of the app" to "Ventory Pro helps you record inventory and business transactions. You are responsible for the accuracy of the information you enter and for decisions made using the app's reports.",
    "No professional advice" to "Reports such as profit & loss are calculated from your records using the weighted-average cost method. They are management estimates, not audited accounts or tax advice.",
    "Your data" to "Your data belongs to you and is stored on your device. Make regular backups; the developer cannot recover data from a lost, reset or damaged device.",
    "Premium and activation codes" to "Activation codes are single-use and bound to one device once redeemed. Lifetime licenses do not expire. Subscription licenses are valid until their expiry date plus a short grace period. Device transfers are at the developer's discretion. Sharing, reselling or tampering with licenses is not permitted.",
    "Warranty" to "The app is provided \"as is\" without warranty of any kind. To the maximum extent permitted by law, the developer is not liable for any loss of data, profits or business arising from use of the app.",
    "Changes" to "These terms may be updated with new app versions. Continued use means you accept the updated terms.",
)
