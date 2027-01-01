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

    /** Columns, foreign keys and indexes of a table, so two databases can be compared. */
    private fun shape(db: SupportSQLiteDatabase, table: String): List<String> {
        val out = mutableListOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) out += "col ${c.getString(1)} ${c.getString(2)} notnull=${c.getInt(3)} pk=${c.getInt(5)}"
        }
        db.query("PRAGMA foreign_key_list(`$table`)").use { c ->
            while (c.moveToNext()) out += "fk ${c.getString(2)} ${c.getString(3)}->${c.getString(4)} del=${c.getString(6)}"
        }
        db.query("PRAGMA index_list(`$table`)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                val cols = mutableListOf<String>()
                db.query("PRAGMA index_info(`$name`)").use { i -> while (i.moveToNext()) cols += i.getString(2) }
                out += "idx $name unique=${c.getInt(2)} ${cols.joinToString(",")}"
            }
        }
        return out.sorted()
    }

    @Test
    fun v2ToV3BuildsTheSameTablesRoomExpects() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        // What Room creates for the newest version...
        val room = androidx.room.Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val roomDb = room.openHelper.writableDatabase
        // ...versus an old-shaped database upgraded with our migration.
        val db = openScratch()
        db.execSQL("CREATE TABLE items(id TEXT NOT NULL PRIMARY KEY)")
        db.execSQL("CREATE TABLE stock_movements(id TEXT NOT NULL PRIMARY KEY)")
        db.execSQL("CREATE TABLE sale_items(id TEXT NOT NULL PRIMARY KEY)")
        AppDatabase.MIGRATION_2_3.migrate(db)

        assertEquals(shape(roomDb, "item_sizes"), shape(db, "item_sizes"))
        val sizeCols = { d: SupportSQLiteDatabase, t: String ->
            shape(d, t).filter { it.startsWith("col sizeLabel") }
        }
        assertEquals(sizeCols(roomDb, "stock_movements"), sizeCols(db, "stock_movements"))
        assertEquals(sizeCols(roomDb, "sale_items"), sizeCols(db, "sale_items"))
        db.close()
        room.close()
    }

    @Test
    fun v3ToV4BuildsTheSameTablesRoomExpects() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val room = androidx.room.Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val roomDb = room.openHelper.writableDatabase
        val db = openScratch()
        AppDatabase.MIGRATION_3_4.migrate(db)
        for (t in listOf("boms", "bom_lines", "productions", "production_lines", "production_costs")) {
            assertEquals(t, shape(roomDb, t), shape(db, t))
        }
        db.close()
        room.close()
    }

    @Test
    fun v4ToV5AddsTheCustomerRelationColumnsAndNotes() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val room = androidx.room.Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val roomDb = room.openHelper.writableDatabase
        val db = openScratch()
        db.execSQL("CREATE TABLE customers(id TEXT NOT NULL PRIMARY KEY)")
        AppDatabase.MIGRATION_4_5.migrate(db)
        assertEquals(shape(roomDb, "customer_notes"), shape(db, "customer_notes"))
        for (col in listOf("whatsapp", "email", "facebook", "instagram", "tiktok", "town", "tags", "birthday")) {
            assertEquals(col, colOf(roomDb, "customers", col), colOf(db, "customers", col))
        }
        db.close()
        room.close()
    }

    @Test
    fun v5ToV6AddsPaymentTermsToCustomersAndSuppliers() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val room = androidx.room.Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val roomDb = room.openHelper.writableDatabase
        val db = openScratch()
        for (t in listOf("customers", "suppliers")) db.execSQL("CREATE TABLE $t(id TEXT NOT NULL PRIMARY KEY)")
        AppDatabase.MIGRATION_5_6.migrate(db)
        for (t in listOf("customers", "suppliers")) {
            for (col in listOf("payMethod", "payBank", "payNumber", "payAccount", "creditDays", "creditLimitCents")) {
                assertEquals("$t.$col", colOf(roomDb, t, col), colOf(db, t, col))
            }
        }
        db.close()
        room.close()
    }

    private fun colOf(db: SupportSQLiteDatabase, table: String, col: String): List<String> =
        shape(db, table).filter { it.startsWith("col $col ") }.also { assertEquals("missing $table.$col", 1, it.size) }

    @Test
    fun v6ToV7AddsThePracticeTypeAndDiaryAsRoomExpects() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val room = androidx.room.Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val roomDb = room.openHelper.writableDatabase
        val db = openScratch()
        db.execSQL("CREATE TABLE businesses(id TEXT NOT NULL PRIMARY KEY)")
        db.execSQL("INSERT INTO businesses(id) VALUES('b1')")
        AppDatabase.MIGRATION_6_7.migrate(db)
        assertEquals(colOf(roomDb, "businesses", "isPracticeEnabled"), colOf(db, "businesses", "isPracticeEnabled"))
        assertEquals(shape(roomDb, "appointments"), shape(db, "appointments"))
        db.close()
        room.close()
    }

    @Test
    fun v7ToV8LinksAReturnToItsSale() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val room = androidx.room.Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val roomDb = room.openHelper.writableDatabase
        val db = openScratch()
        db.execSQL("CREATE TABLE sales(id TEXT NOT NULL PRIMARY KEY)")
        AppDatabase.MIGRATION_7_8.migrate(db)
        assertEquals(colOf(roomDb, "sales", "returnOfSaleId"), colOf(db, "sales", "returnOfSaleId"))
        db.close()
        room.close()
    }
}
