package com.mehedieh.ventorypro

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented migration test (run on a device/emulator: ./gradlew connectedDebugAndroidTest).
 * Creates every exported schema version and migrates it to the latest, validating the result
 * against Room's expected schema. Add a step here whenever VentoryDatabase.VERSION is bumped.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), VentoryDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory(),
    )

    @Test fun createLatestSchemaAndValidate() {
        helper.createDatabase(DB, VentoryDatabase.VERSION).apply {
            execSQL("INSERT INTO products (name, description, sku, unit, purchasePrice, sellingPrice, avgCost, qtyMilli, minStockMilli, archived, createdAt, updatedAt) VALUES ('Test', '', 'T-1', 'pcs', 100, 200, 100, 1000, 0, 0, 0, 0)")
            close()
        }
        helper.runMigrationsAndValidate(DB, VentoryDatabase.VERSION, true, *VentoryDatabase.MIGRATIONS).close()
    }

    @Test fun migrateAllVersions() {
        for (start in 1 until VentoryDatabase.VERSION) {
            helper.createDatabase("$DB-$start", start).close()
            helper.runMigrationsAndValidate("$DB-$start", VentoryDatabase.VERSION, true, *VentoryDatabase.MIGRATIONS).close()
        }
    }

    private companion object { const val DB = "migration-test" }
}
