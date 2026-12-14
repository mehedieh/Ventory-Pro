package com.mehedieh.ventorypro

import com.mehedieh.ventorypro.data.db.VentoryDatabase
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards against changing entities without bumping the version and committing an exported schema + migration. */
class SchemaTest {
    @Test fun exportedSchemaExistsForCurrentVersion() {
        val f = File("schemas/com.mehedieh.ventorypro.data.db.VentoryDatabase/${VentoryDatabase.VERSION}.json")
        assertTrue("Missing exported Room schema ${f.path}. Build once and commit app/schemas/.", f.exists())
        for (v in 1 until VentoryDatabase.VERSION) {
            assertTrue("Migration from $v is missing", VentoryDatabase.MIGRATIONS.any { it.startVersion == v })
        }
    }
}
