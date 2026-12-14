package com.mehedieh.ventorypro.di

import android.content.Context
import androidx.room.Room
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.repo.FeaturePolicy
import com.mehedieh.ventorypro.data.repo.StockAlertSink
import com.mehedieh.ventorypro.data.repo.StockRules
import com.mehedieh.ventorypro.licensing.LicenseManager
import com.mehedieh.ventorypro.notify.StockNotifier
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): VentoryDatabase =
        Room.databaseBuilder(context, VentoryDatabase::class.java, VentoryDatabase.NAME)
            .addMigrations(*VentoryDatabase.MIGRATIONS)
            .build()

    @Provides fun featurePolicy(l: LicenseManager): FeaturePolicy = l
    @Provides fun alerts(n: StockNotifier): StockAlertSink = n
    @Provides fun stockRules(s: SettingsRepository): StockRules = StockRules { s.current().allowNegativeStock }
}
