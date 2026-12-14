package com.mehedieh.ventorypro.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mehedieh.ventorypro.MainActivity
import com.mehedieh.ventorypro.R
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.repo.StockAlertSink
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val CHANNEL = "stock_alerts"

@Singleton
class StockNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: VentoryDatabase,
    private val settings: SettingsRepository,
) : StockAlertSink {

    private val prefs = context.getSharedPreferences("stock_alert_state", Context.MODE_PRIVATE)

    fun createChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.low_stock_channel), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Notifies once when a product crosses into low/out-of-stock; resets when it is restocked. */
    override suspend fun onStockChanged(productIds: Collection<Long>) {
        val enabled = settings.current().lowStockNotifications
        productIds.distinct().forEach { id ->
            val p = db.productDao().get(id) ?: return@forEach
            val state = when { p.qtyMilli <= 0 -> "OUT"; p.qtyMilli <= p.minStockMilli -> "LOW"; else -> "IN" }
            val key = "p$id"
            val previous = prefs.getString(key, "IN")
            prefs.edit().putString(key, state).apply()
            if (state == "IN" || state == previous || !enabled || !canNotify() || p.archived) return@forEach
            val title = if (state == "OUT") "Out of stock: ${p.name}" else "Low stock: ${p.name}"
            val text = "${Qty.format(p.qtyMilli)} ${p.unit} left (minimum ${Qty.format(p.minStockMilli)})"
            notify(id.toInt(), title, text, "ventorypro://product/$id")
        }
    }

    fun notify(id: Int, title: String, text: String, link: String? = null) {
        if (!canNotify()) return
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("open", link ?: "attention")
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_box)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(pi).setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) { }
    }

    fun scheduleDailySummary() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "daily_stock_summary", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<StockSummaryWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}

@HiltWorker
class StockSummaryWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val db: VentoryDatabase,
    private val settings: SettingsRepository,
    private val notifier: StockNotifier,
) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!settings.current().lowStockNotifications) return Result.success()
        val list = db.productDao().attention()
        if (list.isNotEmpty()) {
            val out = list.count { it.qtyMilli <= 0 }
            notifier.notify(
                0x5A11, "${list.size} products need restocking",
                "$out out of stock, ${list.size - out} running low. Tap to review.",
            )
        }
        return Result.success()
    }
}
