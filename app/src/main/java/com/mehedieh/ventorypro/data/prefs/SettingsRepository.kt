package com.mehedieh.ventorypro.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class Currency(val code: String, val symbol: String, val name: String)

val CURRENCIES = listOf(
    Currency("BDT", "৳", "Bangladeshi Taka"),
    Currency("USD", "$", "US Dollar"),
    Currency("EUR", "€", "Euro"),
    Currency("GBP", "£", "British Pound"),
    Currency("INR", "₹", "Indian Rupee"),
    Currency("PKR", "Rs ", "Pakistani Rupee"),
    Currency("NPR", "Rs ", "Nepalese Rupee"),
    Currency("LKR", "Rs ", "Sri Lankan Rupee"),
    Currency("AED", "AED ", "UAE Dirham"),
    Currency("SAR", "SAR ", "Saudi Riyal"),
    Currency("MYR", "RM ", "Malaysian Ringgit"),
    Currency("SGD", "S$", "Singapore Dollar"),
    Currency("CAD", "C$", "Canadian Dollar"),
    Currency("AUD", "A$", "Australian Dollar"),
)

val DATE_FORMATS = listOf("dd/MM/yyyy", "dd MMM yyyy", "MM/dd/yyyy", "yyyy-MM-dd")
val PAYMENT_METHODS = listOf("Cash", "bKash", "Nagad", "Rocket", "Card", "Bank transfer", "Other")
val UNITS = listOf("pcs", "box", "pack", "dozen", "kg", "g", "litre", "ml", "metre", "pair", "set")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class AppSettings(
    val onboarded: Boolean = false,
    val businessName: String = "",
    val ownerName: String = "",
    val businessAddress: String = "",
    val businessPhone: String = "",
    val businessEmail: String = "",
    val taxId: String = "",
    val currencyCode: String = "BDT",
    val dateFormat: String = "dd MMM yyyy",
    val theme: String = ThemeMode.SYSTEM.name,
    val language: String = "en",
    val allowNegativeStock: Boolean = false,
    val defaultMinStockMilli: Long = 5_000,
    val defaultTaxBp: Int = 0,
    val invoicePrefix: String = "INV-",
    val purchasePrefix: String = "PO-",
    val lowStockNotifications: Boolean = true,
    val lastLocalBackupAt: Long = 0,
    val lastDriveBackupAt: Long = 0,
    val driveAccount: String = "",
    /** POS receipt paper width in millimetres: 58 or 80. */
    val receiptWidthMm: Int = 58,
    val receiptFooter: String = "Thank you! Please come again.",
    /** Open the print dialog with a POS receipt right after a new sale is saved. */
    val autoPrintReceipt: Boolean = false,
) {
    val currency: Currency get() = CURRENCIES.firstOrNull { it.code == currencyCode } ?: CURRENCIES[0]
    val themeMode: ThemeMode get() = runCatching { ThemeMode.valueOf(theme) }.getOrDefault(ThemeMode.SYSTEM)
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val businessName = stringPreferencesKey("business_name")
        val ownerName = stringPreferencesKey("owner_name")
        val businessAddress = stringPreferencesKey("business_address")
        val businessPhone = stringPreferencesKey("business_phone")
        val businessEmail = stringPreferencesKey("business_email")
        val taxId = stringPreferencesKey("tax_id")
        val currency = stringPreferencesKey("currency")
        val dateFormat = stringPreferencesKey("date_format")
        val theme = stringPreferencesKey("theme")
        val language = stringPreferencesKey("language")
        val allowNegative = booleanPreferencesKey("allow_negative_stock")
        val defaultMin = longPreferencesKey("default_min_stock")
        val defaultTax = intPreferencesKey("default_tax_bp")
        val invoicePrefix = stringPreferencesKey("invoice_prefix")
        val purchasePrefix = stringPreferencesKey("purchase_prefix")
        val lowStockNotif = booleanPreferencesKey("low_stock_notifications")
        val lastLocalBackup = longPreferencesKey("last_local_backup")
        val lastDriveBackup = longPreferencesKey("last_drive_backup")
        val driveAccount = stringPreferencesKey("drive_account")
        val receiptWidth = intPreferencesKey("receipt_width_mm")
        val receiptFooter = stringPreferencesKey("receipt_footer")
        val autoPrint = booleanPreferencesKey("auto_print_receipt")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            onboarded = p[K.onboarded] ?: d.onboarded,
            businessName = p[K.businessName] ?: d.businessName,
            ownerName = p[K.ownerName] ?: d.ownerName,
            businessAddress = p[K.businessAddress] ?: d.businessAddress,
            businessPhone = p[K.businessPhone] ?: d.businessPhone,
            businessEmail = p[K.businessEmail] ?: d.businessEmail,
            taxId = p[K.taxId] ?: d.taxId,
            currencyCode = p[K.currency] ?: d.currencyCode,
            dateFormat = p[K.dateFormat] ?: d.dateFormat,
            theme = p[K.theme] ?: d.theme,
            language = p[K.language] ?: d.language,
            allowNegativeStock = p[K.allowNegative] ?: d.allowNegativeStock,
            defaultMinStockMilli = p[K.defaultMin] ?: d.defaultMinStockMilli,
            defaultTaxBp = p[K.defaultTax] ?: d.defaultTaxBp,
            invoicePrefix = p[K.invoicePrefix] ?: d.invoicePrefix,
            purchasePrefix = p[K.purchasePrefix] ?: d.purchasePrefix,
            lowStockNotifications = p[K.lowStockNotif] ?: d.lowStockNotifications,
            lastLocalBackupAt = p[K.lastLocalBackup] ?: d.lastLocalBackupAt,
            lastDriveBackupAt = p[K.lastDriveBackup] ?: d.lastDriveBackupAt,
            driveAccount = p[K.driveAccount] ?: d.driveAccount,
            receiptWidthMm = p[K.receiptWidth] ?: d.receiptWidthMm,
            receiptFooter = p[K.receiptFooter] ?: d.receiptFooter,
            autoPrintReceipt = p[K.autoPrint] ?: d.autoPrintReceipt,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val cur = settingsFrom(p)
            write(p, transform(cur))
        }
    }

    private fun settingsFrom(p: Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            p[K.onboarded] ?: d.onboarded, p[K.businessName] ?: d.businessName, p[K.ownerName] ?: d.ownerName,
            p[K.businessAddress] ?: d.businessAddress, p[K.businessPhone] ?: d.businessPhone,
            p[K.businessEmail] ?: d.businessEmail, p[K.taxId] ?: d.taxId, p[K.currency] ?: d.currencyCode,
            p[K.dateFormat] ?: d.dateFormat, p[K.theme] ?: d.theme, p[K.language] ?: d.language,
            p[K.allowNegative] ?: d.allowNegativeStock, p[K.defaultMin] ?: d.defaultMinStockMilli,
            p[K.defaultTax] ?: d.defaultTaxBp, p[K.invoicePrefix] ?: d.invoicePrefix,
            p[K.purchasePrefix] ?: d.purchasePrefix, p[K.lowStockNotif] ?: d.lowStockNotifications,
            p[K.lastLocalBackup] ?: d.lastLocalBackupAt, p[K.lastDriveBackup] ?: d.lastDriveBackupAt,
            p[K.driveAccount] ?: d.driveAccount,
            p[K.receiptWidth] ?: d.receiptWidthMm, p[K.receiptFooter] ?: d.receiptFooter, p[K.autoPrint] ?: d.autoPrintReceipt,
        )
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, s: AppSettings) {
        p[K.onboarded] = s.onboarded
        p[K.businessName] = s.businessName
        p[K.ownerName] = s.ownerName
        p[K.businessAddress] = s.businessAddress
        p[K.businessPhone] = s.businessPhone
        p[K.businessEmail] = s.businessEmail
        p[K.taxId] = s.taxId
        p[K.currency] = s.currencyCode
        p[K.dateFormat] = s.dateFormat
        p[K.theme] = s.theme
        p[K.language] = s.language
        p[K.allowNegative] = s.allowNegativeStock
        p[K.defaultMin] = s.defaultMinStockMilli
        p[K.defaultTax] = s.defaultTaxBp
        p[K.invoicePrefix] = s.invoicePrefix
        p[K.purchasePrefix] = s.purchasePrefix
        p[K.lowStockNotif] = s.lowStockNotifications
        p[K.lastLocalBackup] = s.lastLocalBackupAt
        p[K.lastDriveBackup] = s.lastDriveBackupAt
        p[K.driveAccount] = s.driveAccount
        p[K.receiptWidth] = s.receiptWidthMm
        p[K.receiptFooter] = s.receiptFooter
        p[K.autoPrint] = s.autoPrintReceipt
    }

    /** Settings included in backups (device-specific backup/Drive state excluded). */
    suspend fun exportJson(): String = json.encodeToString(AppSettings.serializer(), current())

    suspend fun importJson(text: String) {
        val incoming = json.decodeFromString(AppSettings.serializer(), text)
        update { cur ->
            incoming.copy(
                onboarded = true,
                lastLocalBackupAt = cur.lastLocalBackupAt,
                lastDriveBackupAt = cur.lastDriveBackupAt,
                driveAccount = cur.driveAccount,
            )
        }
    }

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
