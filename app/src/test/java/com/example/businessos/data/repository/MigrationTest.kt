package com.example.businessos.data.repository

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.businessos.data.local.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    private fun openScratch(): SupportSQLiteDatabase {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val config = SupportSQLiteOpenHelper.Configuration.builder(ctx)
            .name("migration_scratch.db")
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {}
                override fun onUpgrade(db: SupportSQLiteDatabase, o: Int, n: Int) {}
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    private fun long(db: SupportSQLiteDatabase, sql: String): Long =
        db.query(sql).use { it.moveToFirst(); it.getLong(0) }

    @Test
    fun v1ToV2ScalesWholeQuantitiesIntoThousandths() {
        val db = openScratch()
        db.execSQL("CREATE TABLE items(id TEXT, stockQty INTEGER, lowStockThreshold INTEGER)")
        db.execSQL("CREATE TABLE stock_movements(id TEXT, quantityDelta INTEGER, balanceAfter INTEGER)")
        db.execSQL("CREATE TABLE sale_items(id TEXT, quantity INTEGER)")
        db.execSQL("CREATE TABLE job_parts(id TEXT, quantity INTEGER)")
        db.execSQL("INSERT INTO items VALUES('a', 7, 3)")
        db.execSQL("INSERT INTO stock_movements VALUES('m', -3, 7)")
        db.execSQL("INSERT INTO sale_items VALUES('s', 3)")
        db.execSQL("INSERT INTO job_parts VALUES('p', 2)")

        AppDatabase.MIGRATION_1_2.migrate(db)

        assertEquals(7000L, long(db, "SELECT stockQty FROM items"))
        assertEquals(3000L, long(db, "SELECT lowStockThreshold FROM items"))
        assertEquals(-3000L, long(db, "SELECT quantityDelta FROM stock_movements"))
        assertEquals(7000L, long(db, "SELECT balanceAfter FROM stock_movements"))
        assertEquals(3000L, long(db, "SELECT quantity FROM sale_items"))
        assertEquals(2000L, long(db, "SELECT quantity FROM job_parts"))
        db.close()
    }
}
