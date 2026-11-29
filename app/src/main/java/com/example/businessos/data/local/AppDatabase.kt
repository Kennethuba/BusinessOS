package com.example.businessos.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.businessos.data.local.converters.Converters
import com.example.businessos.data.local.dao.*
import com.example.businessos.data.local.entity.*

@Database(
    entities = [
        UserEntity::class,
        BusinessEntity::class,
        BusinessMemberEntity::class,
        JobCardEntity::class,
        JobPartEntity::class,
        JobStageTransitionEntity::class,
        ItemEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        StockMovementEntity::class,
        DocumentCounterEntity::class,
        CustomerEntity::class,
        AuditLogEntity::class,
        ExpenseEntity::class,
        AccountEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        SupplierEntity::class,
        PaymentEntity::class,
        WagePaymentEntity::class,
        LayawayEntity::class
    ],
    version = AppDatabase.SCHEMA_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun businessDao(): BusinessDao
    abstract fun businessMemberDao(): BusinessMemberDao
    abstract fun jobCardDao(): JobCardDao
    abstract fun jobPartDao(): JobPartDao
    abstract fun jobStageTransitionDao(): JobStageTransitionDao
    abstract fun itemDao(): ItemDao
    abstract fun saleDao(): SaleDao
    abstract fun saleItemDao(): SaleItemDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun documentCounterDao(): DocumentCounterDao
    abstract fun customerDao(): CustomerDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun accountDao(): AccountDao
    abstract fun journalEntryDao(): JournalEntryDao
    abstract fun journalLineDao(): JournalLineDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun invoiceItemDao(): InvoiceItemDao
    abstract fun supplierDao(): SupplierDao
    abstract fun paymentDao(): PaymentDao
    abstract fun wagePaymentDao(): WagePaymentDao
    abstract fun layawayDao(): LayawayDao

    companion object {
        const val DB_NAME = "business_os.db"
        const val SCHEMA_VERSION = 2

        /** Closes the open database so its file can be replaced (restore). */
        fun closeInstance() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        /**
         * v1 -> v2: quantities become milli-units (1000 = 1 whole unit) so stock can hold decimals
         * such as 2.5 sq ft. Columns keep their names and INTEGER type; only the values are scaled.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE items SET stockQty = stockQty * 1000, lowStockThreshold = lowStockThreshold * 1000")
                db.execSQL("UPDATE stock_movements SET quantityDelta = quantityDelta * 1000, balanceAfter = balanceAfter * 1000")
                db.execSQL("UPDATE sale_items SET quantity = quantity * 1000")
                db.execSQL("UPDATE job_parts SET quantity = quantity * 1000")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    // No fallbackToDestructiveMigration — explicit migrations required.
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
