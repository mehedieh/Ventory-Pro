package com.mehedieh.ventorypro.licensing

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class Feature(val label: String) {
    UNLIMITED_PRODUCTS("Unlimited products"),
    ADVANCED_REPORTS("Advanced reports (P&L, performance, movements)"),
    PDF_EXPORT("PDF report export"),
    CSV_EXPORT("CSV report export"),
    DRIVE_BACKUP("Google Drive backup & restore"),
    ADVANCED_ANALYTICS("Custom date ranges & analytics"),
}

@Serializable
data class PlanPrice(val id: String, val title: String, val price: String, val period: String, val description: String = "")

@Serializable
data class PlanConfig(
    val freeMaxProducts: Int = 50,
    val freeFeatures: List<String> = emptyList(),
    val subscriptionGraceDays: Int = 3,
    val plans: List<PlanPrice> = emptyList(),
    val purchaseInstructions: String = "",
) {
    fun freeHas(f: Feature) = f.name in freeFeatures

    companion object {
        /** Loaded from assets/plans.json so prices and limits change without code edits. */
        fun load(context: Context): PlanConfig = runCatching {
            context.assets.open("plans.json").use { s ->
                Json { ignoreUnknownKeys = true }.decodeFromString(serializer(), s.readBytes().decodeToString())
            }
        }.getOrDefault(PlanConfig())
    }
}
