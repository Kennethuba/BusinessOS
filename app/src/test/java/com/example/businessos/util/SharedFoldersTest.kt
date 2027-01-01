package com.example.businessos.util

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Every folder the app shares a file from must be declared, or the share fails on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedFoldersTest {
    @Test
    fun backupsReceiptsAndUpdatesCanBeShared() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        for (folder in listOf("backups", "receipts", "updates")) {
            val file = File(File(ctx.cacheDir, folder).apply { mkdirs() }, "x").apply { writeText("x") }
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        }
    }
}
