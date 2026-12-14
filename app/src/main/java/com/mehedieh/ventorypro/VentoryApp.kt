package com.mehedieh.ventorypro

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mehedieh.ventorypro.backup.RestoreJournal
import com.mehedieh.ventorypro.core.CrashLog
import com.mehedieh.ventorypro.notify.StockNotifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class VentoryApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var notifier: StockNotifier

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        CrashLog.install(this)
        // Finish or roll back an interrupted restore before anything opens the database.
        RestoreJournal(this).recover()
        super.onCreate()
        notifier.createChannel()
        notifier.scheduleDailySummary()
    }
}
