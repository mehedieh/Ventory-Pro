package com.mehedieh.ventorypro.ui.screens.settings

import android.app.PendingIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mehedieh.ventorypro.backup.BackupManager
import com.mehedieh.ventorypro.backup.DriveAuth
import com.mehedieh.ventorypro.backup.DriveBackupService
import com.mehedieh.ventorypro.backup.DriveFile
import com.mehedieh.ventorypro.backup.ValidatedBackup
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.licensing.Feature
import com.mehedieh.ventorypro.licensing.LicenseManager
import com.mehedieh.ventorypro.ui.BaseViewModel
import com.mehedieh.ventorypro.ui.CollectMessages
import com.mehedieh.ventorypro.ui.components.BtnStyle
import com.mehedieh.ventorypro.ui.components.ConfirmDialog
import com.mehedieh.ventorypro.ui.components.IconBubble
import com.mehedieh.ventorypro.ui.components.ListRow
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.PremiumLock
import com.mehedieh.ventorypro.ui.components.SectionTitle
import com.mehedieh.ventorypro.ui.components.SubHeader
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VCard
import com.mehedieh.ventorypro.ui.components.dateTime
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Instant
import javax.inject.Inject

private enum class DriveAction { CONNECT, BACKUP, LIST, RESTORE, DELETE, DISCONNECT }

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backup: BackupManager,
    private val drive: DriveBackupService,
    private val settings: SettingsRepository,
    val license: LicenseManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : BaseViewModel() {
    var busy by mutableStateOf<String?>(null)
    var progress by mutableStateOf<Float?>(null)
    var pendingRestore by mutableStateOf<ValidatedBackup?>(null)
    var driveFiles by mutableStateOf<List<DriveFile>?>(null)
    var consent by mutableStateOf<PendingIntent?>(null)
    private var pending: Pair<DriveAction, DriveFile?>? = null

    fun suggestedName() = backup.suggestedName()

    fun exportLocal(uri: android.net.Uri) = run("Creating backup…") {
        val m = backup.createBackupTo(uri)
        message("Backup saved · ${m.counts["products"] ?: 0} products, ${m.counts["sales"] ?: 0} sales")
    }

    fun inspectLocal(uri: android.net.Uri) = run("Checking backup…") { pendingRestore = backup.validate(uri) }

    fun confirmRestore(safety: Boolean) {
        val b = pendingRestore ?: return
        pendingRestore = null
        run("Restoring data…") {
            backup.applyRestore(b, safety)
            backup.restartApp()
        }
    }

    fun cancelRestore() { pendingRestore?.dir?.deleteRecursively(); pendingRestore = null }

    private fun run(label: String, block: suspend () -> Unit) {
        busy = label
        launchSafe(onError = { busy = null; progress = null }) { block(); busy = null; progress = null }
    }

    /* ---------------- Google Drive ---------------- */

    fun drive(action: DriveActionUi, file: DriveFile? = null) {
        val a = when (action) {
            DriveActionUi.CONNECT -> DriveAction.CONNECT; DriveActionUi.BACKUP -> DriveAction.BACKUP; DriveActionUi.LIST -> DriveAction.LIST
            DriveActionUi.RESTORE -> DriveAction.RESTORE; DriveActionUi.DELETE -> DriveAction.DELETE; DriveActionUi.DISCONNECT -> DriveAction.DISCONNECT
        }
        if (!license.has(Feature.DRIVE_BACKUP) && a != DriveAction.DISCONNECT) { message("Google Drive backup is a Premium feature"); return }
        pending = a to file
        run("Connecting to Google…") {
            when (val auth = drive.authorize()) {
                is DriveAuth.NeedsConsent -> { consent = auth.pendingIntent; busy = null }
                is DriveAuth.Granted -> perform(auth)
            }
        }
    }

    fun onConsentResult(data: android.content.Intent?) {
        consent = null
        run("Connecting to Google…") { perform(drive.authResultFromIntent(data)) }
    }

    private suspend fun perform(auth: DriveAuth) {
        val token = (auth as? DriveAuth.Granted)?.accessToken ?: return
        val (action, file) = pending ?: return
        pending = null
        auth.email?.let { e -> settings.update { it.copy(driveAccount = e) } }
        if (auth.email == null) settings.update { if (it.driveAccount.isBlank()) it.copy(driveAccount = "Google account") else it }
        when (action) {
            DriveAction.CONNECT, DriveAction.LIST -> { busy = "Loading backups…"; driveFiles = drive.list(token) }
            DriveAction.BACKUP -> {
                busy = "Preparing backup…"
                val f = File(backupCacheDir(), backup.suggestedName())
                backup.createBackup(f)
                busy = "Uploading to Google Drive…"
                try { drive.upload(token, f) { progress = it } } finally { f.delete() }
                settings.update { it.copy(lastDriveBackupAt = System.currentTimeMillis()) }
                driveFiles = drive.list(token)
                message("Backed up to Google Drive")
            }
            DriveAction.RESTORE -> {
                val target = file ?: return
                busy = "Downloading backup…"
                val f = File(backupCacheDir(), "drive-restore.zip")
                drive.download(token, target.id, f) { progress = it }
                busy = "Checking backup…"; progress = null
                try { pendingRestore = backup.validate(f) } finally { f.delete() }
            }
            DriveAction.DELETE -> { file?.let { drive.delete(token, it.id) }; driveFiles = drive.list(token); message("Backup deleted from Drive") }
            DriveAction.DISCONNECT -> {
                drive.revoke(token); driveFiles = null
                settings.update { it.copy(driveAccount = "") }
                message("Google account disconnected")
            }
        }
    }

    fun forgetAccount() = launchSafe { settings.update { it.copy(driveAccount = "") }; driveFiles = null }

    private fun backupCacheDir() = File(context.cacheDir, "exports").apply { mkdirs() }
}

enum class DriveActionUi { CONNECT, BACKUP, LIST, RESTORE, DELETE, DISCONNECT }

@Composable
fun BackupScreen(navigate: (String) -> Unit, onBack: () -> Unit, vm: BackupViewModel = hiltViewModel()) {
    CollectMessages(vm.messages)
    val s = LocalAppSettings.current
    val ent by vm.license.state.collectAsStateWithLifecycle()
    val c = V.colors
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(vm::exportLocal) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::inspectLocal) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> vm.onConsentResult(r.data) }
    LaunchedEffect(vm.consent) { vm.consent?.let { consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) } }
    var deleteFile by remember { mutableStateOf<DriveFile?>(null) }
    var restoreFile by remember { mutableStateOf<DriveFile?>(null) }

    Column(Modifier.fillMaxSize()) {
        SubHeader("Backup & restore", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            VCard(Modifier.fillMaxWidth(), color = c.brandSoft) {
                Text("Your data lives on this phone", style = MaterialTheme.typography.titleSmall, color = c.text)
                Text("Ventory Pro works fully offline. Back up regularly so you can recover if your phone is lost or reset. Backups include products, images, sales, purchases, customers, suppliers, expenses, history, settings and your license.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            vm.busy?.let { label ->
                VCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = c.text)
                    Spacer(Modifier.height(8.dp))
                    val p = vm.progress
                    if (p != null) LinearProgressIndicator({ p }, Modifier.fillMaxWidth(), color = c.brand, trackColor = c.bg)
                    else LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.brand, trackColor = c.bg)
                }
            }
            SectionTitle("On this device / file")
            ListRow("Save backup file", if (s.lastLocalBackupAt > 0) "Last: ${dateTime(s.lastLocalBackupAt)}" else "Save a .zip to Downloads, SD card or any app",
                leading = { IconBubble(Icons.Rounded.FileDownload, c.brandDeep, c.brandSoft, 40.dp) },
                onClick = { if (vm.busy == null) create.launch(vm.suggestedName()) })
            Spacer(Modifier.height(8.dp))
            ListRow("Restore from file", "Choose a Ventory Pro backup (.zip)",
                leading = { IconBubble(Icons.Rounded.FileUpload, c.warning, c.warningSoft, 40.dp) },
                onClick = { if (vm.busy == null) open.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) })

            SectionTitle("Google Drive (optional)")
            if (!ent.isPremium && !vm.license.config.freeHas(Feature.DRIVE_BACKUP)) {
                PremiumLock("Back up to your own Google Drive and restore on any phone.", { navigate(Routes.PREMIUM) })
            } else {
                VCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Cloud, c.brandDeep, c.brandSoft, 40.dp)
                        Spacer(Modifier.padding(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (s.driveAccount.isBlank()) "Not connected" else s.driveAccount, style = MaterialTheme.typography.titleSmall, color = c.text)
                            Text(if (s.lastDriveBackupAt > 0) "Last Drive backup ${dateTime(s.lastDriveBackupAt)}" else "Backups go to a private app folder in your Drive",
                                style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (s.driveAccount.isBlank()) {
                        VButton("Connect Google account", { vm.drive(DriveActionUi.CONNECT) }, Modifier.fillMaxWidth(), enabled = vm.busy == null)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VButton("Back up now", { vm.drive(DriveActionUi.BACKUP) }, Modifier.weight(1f), icon = Icons.Rounded.CloudUpload, enabled = vm.busy == null)
                            VButton("Show backups", { vm.drive(DriveActionUi.LIST) }, Modifier.weight(1f), style = BtnStyle.OUTLINE, enabled = vm.busy == null)
                        }
                        Spacer(Modifier.height(8.dp))
                        VButton("Disconnect", { vm.drive(DriveActionUi.DISCONNECT) }, Modifier.fillMaxWidth(), style = BtnStyle.DANGER_SOFT, height = 44.dp, enabled = vm.busy == null)
                    }
                    Text("Needs internet. Nothing is uploaded unless you tap Back up now.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                }
                vm.driveFiles?.let { files ->
                    Spacer(Modifier.height(8.dp))
                    if (files.isEmpty()) Text("No backups in Drive yet.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    files.forEach { f ->
                        val created = f.createdTime?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                        ListRow(f.name, listOfNotNull(created?.let { dateTime(it) }, f.size?.toLongOrNull()?.let { "%.1f MB".format(it / 1_048_576.0) }).joinToString(" · "),
                            Modifier.padding(vertical = 4.dp),
                            leading = { IconBubble(Icons.Rounded.CloudDownload, c.brandDeep, c.brandSoft, 38.dp) },
                            trailing = { IconButton({ deleteFile = f }) { Icon(Icons.Rounded.Delete, "Delete backup", tint = c.danger) } },
                            onClick = { restoreFile = f })
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    vm.pendingRestore?.let { b ->
        var makeSafety by remember { mutableStateOf(true) }
        val m = b.manifest
        AlertDialog(onDismissRequest = vm::cancelRestore, containerColor = c.card,
            icon = { Icon(Icons.Rounded.PhoneAndroid, null, tint = c.warning) },
            title = { Text("Replace all data?") },
            text = {
                Column {
                    Text("This backup is valid. Restoring will REPLACE everything currently in the app with:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Created ${dateTime(m.createdAt)} on ${m.device}\nApp version ${m.appVersionName}\n" +
                        "${m.counts["products"] ?: 0} products · ${m.counts["sales"] ?: 0} sales · ${m.counts["purchases"] ?: 0} purchases · ${m.counts["expenses"] ?: 0} expenses",
                        style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Checkbox(makeSafety, { makeSafety = it }, colors = CheckboxDefaults.colors(checkedColor = c.brand))
                        Text("First save a safety backup of my current data", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("The app restarts when the restore finishes.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            },
            confirmButton = { TextButton({ vm.confirmRestore(makeSafety) }) { Text("Restore", color = c.danger) } },
            dismissButton = { TextButton(vm::cancelRestore) { Text("Cancel") } })
    }
    restoreFile?.let { f -> ConfirmDialog("Restore this backup?", "${f.name} will be downloaded and checked. You'll confirm before any data is replaced.", "Continue",
        { vm.drive(DriveActionUi.RESTORE, f) }, { restoreFile = null }) }
    deleteFile?.let { f -> ConfirmDialog("Delete from Drive?", "${f.name} will be permanently deleted from your Google Drive.", "Delete",
        { vm.drive(DriveActionUi.DELETE, f) }, { deleteFile = null }, destructive = true) }
}
