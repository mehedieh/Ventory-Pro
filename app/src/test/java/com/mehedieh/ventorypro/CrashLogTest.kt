package com.mehedieh.ventorypro

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mehedieh.ventorypro.core.CrashLog
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashLogTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test fun reportIncludesErrorAndVersion_andCanBeCleared() {
        val text = CrashLog.format(Thread.currentThread(), IllegalArgumentException("Key \"1\" was already used"))
        assertTrue(text.contains("Version: "))
        assertTrue(text.contains("IllegalArgumentException"))
        assertTrue(text.contains("already used"))

        File(ctx.filesDir, "last_crash.txt").writeText(text)
        assertTrue(CrashLog.pending(ctx)!!.contains("already used"))
        CrashLog.clear(ctx)
        assertNull(CrashLog.pending(ctx))
    }
}
