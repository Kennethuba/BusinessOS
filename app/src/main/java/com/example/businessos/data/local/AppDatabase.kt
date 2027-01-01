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
        LayawayEntity::class,
        ItemSizeEntity::class,
        BomEntity::class,
        BomLineEntity::class,
        ProductionEntity::class,
        ProductionLineEntity::class,
        ProductionCostEntity::class,
        com.example.businessos.data.local.entity.CustomerNoteEntity::class,
        com.example.businessos.data.local.entity.AppointmentEntity::class
    ],
    version = AppDatabase.SCHEMA_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appointmentDao(): com.example.businessos.data.local.dao.AppointmentDao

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
    abstract fun itemSizeDao(): ItemSizeDao
    abstract fun productionDao(): ProductionDao
    abstract fun crmDao(): com.example.businessos.data.local.dao.CrmDao

    companion object {
        const val DB_NAME = "business_os.db"
        const val SCHEMA_VERSION = 8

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

        /** v2 -> v3: items can have sizes, each with its own stock and optional price. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `item_sizes` (`id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `itemId` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, `stockQty` INTEGER NOT NULL, `priceCents` INTEGER, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`itemId`) REFERENCES `items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_item_sizes_itemId_label` ON `item_sizes` (`itemId`, `label`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_sizes_businessId` ON `item_sizes` (`businessId`)")
                db.execSQL("ALTER TABLE `stock_movements` ADD COLUMN `sizeLabel` TEXT")
                db.execSQL("ALTER TABLE `sale_items` ADD COLUMN `sizeLabel` TEXT")
            }
        }

        /** v4 -> v5: customer relations: contact and social details, notes and follow-ups. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("customers", "suppliers")) {
                    for (col in listOf("payMethod", "payBank", "payNumber", "payAccount")) {
                        db.execSQL("ALTER TABLE `$table` ADD COLUMN `$col` TEXT NOT NULL DEFAULT ''")
                    }
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `creditDays` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `creditLimitCents` INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (col in listOf("whatsapp", "email", "facebook", "instagram", "tiktok", "town", "tags", "birthday")) {
                    db.execSQL("ALTER TABLE `customers` ADD COLUMN `$col` TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("CREATE TABLE IF NOT EXISTS `customer_notes` (`id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `customerId` TEXT NOT NULL, `kind` TEXT NOT NULL, `text` TEXT NOT NULL, `dueAt` INTEGER, `doneAt` INTEGER, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_notes_businessId` ON `customer_notes` (`businessId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_notes_customerId` ON `customer_notes` (`customerId`)")
            }
        }

        /** v3 -> v4: recipes (bill of materials) and productions (making stock). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `boms` (`id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `outputQty` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_boms_itemId` ON `boms` (`itemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_boms_businessId` ON `boms` (`businessId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `bom_lines` (`id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `bomId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `qty` INTEGER NOT NULL, `kind` TEXT NOT NULL, `sizeLabel` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`bomId`) REFERENCES `boms`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bom_lines_bomId` ON `bom_lines` (`bomId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bom_lines_businessId` ON `bom_lines` (`businessId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `productions` (`id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `number` TEXT NOT NULL, `itemId` TEXT NOT NULL, `itemName` TEXT NOT NULL, `sizeLabel` TEXT, `qty` INTEGER NOT NULL, `materialsCents` INTEGER NOT NULL, `extraCents` INTEGER NOT NULL, `scrapCents` INTEGER NOT NULL, `totalCostCents` INTEGER NOT NULL, `unitCostCents` INTEGER NOT NULL, `note` TEXT NOT NULL, `createdByUserId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_productions_businessId` ON `productions` (`businessId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_productions_itemId` ON `productions` (`itemId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `production_lines` (`id` TEXT NOT NULL, `productionId` TEXT NOT NULL, `businessId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `itemName` TEXT NOT NULL, `sizeLabel` TEXT, `qty` INTEGER NOT NULL, `valueCents` INTEGER NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`productionId`) REFERENCES `productions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_production_lines_productionId` ON `production_lines` (`productionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_production_lines_businessId` ON `production_lines` (`businessId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `production_costs` (`id` TEXT NOT NULL, `productionId` TEXT NOT NULL, `businessId` TEXT NOT NULL, `description` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `paidFromCode` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`productionId`) REFERENCES `productions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_production_costs_productionId` ON `production_costs` (`productionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_production_costs_businessId` ON `production_costs` (`businessId`)")
            }
        }

        /** v6 -> v7: the counselling practice business type and its diary. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `businesses` ADD COLUMN `isPracticeEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `appointments` (`id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `customerId` TEXT, `title` TEXT NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER NOT NULL, `isBlock` INTEGER NOT NULL, `isOnline` INTEGER NOT NULL, `feeCents` INTEGER NOT NULL, `status` TEXT NOT NULL, `invoiceId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`businessId`) REFERENCES `businesses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_businessId` ON `appointments` (`businessId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_customerId` ON `appointments` (`customerId`)")
            }
        }

        /** v7 -> v8: a return points at the sale it came from. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `returnOfSaleId` TEXT")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    // No fallbackToDestructiveMigration — explicit migrations required.
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
