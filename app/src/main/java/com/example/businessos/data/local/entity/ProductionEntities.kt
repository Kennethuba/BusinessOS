package com.example.businessos.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A recipe (bill of materials): what goes into [outputQty] of a finished stock item. */
@Entity(
    tableName = "boms",
    indices = [Index(value = ["itemId"], unique = true), Index(value = ["businessId"])]
)
data class BomEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val itemId: String,
    /** Milli-units the recipe makes, e.g. 1000 = 1 pair. */
    val outputQty: Long = 1000L,
    val updatedAt: Long = System.currentTimeMillis()
)

/** One line of a recipe. [qty] is for the whole [BomEntity.outputQty]. kind is COMPONENT or BYPRODUCT. */
@Entity(
    tableName = "bom_lines",
    foreignKeys = [ForeignKey(entity = BomEntity::class, parentColumns = ["id"], childColumns = ["bomId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["bomId"]), Index(value = ["businessId"])]
)
data class BomLineEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val bomId: String,
    val itemId: String,
    val qty: Long,
    val kind: String = "COMPONENT",
    val sizeLabel: String? = null
)

/** One making of stock (a stock journal): materials used, scrap kept, extra costs, finished goods. */
@Entity(tableName = "productions", indices = [Index(value = ["businessId"]), Index(value = ["itemId"])])
data class ProductionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val number: String,
    val itemId: String,
    val itemName: String,
    val sizeLabel: String?,
    val qty: Long,
    val materialsCents: Long,
    val extraCents: Long,
    val scrapCents: Long,
    val totalCostCents: Long,
    val unitCostCents: Long,
    val note: String,
    val createdByUserId: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** A line of a production. kind is USED (consumed) or SCRAP (kept by-product). */
@Entity(
    tableName = "production_lines",
    foreignKeys = [ForeignKey(entity = ProductionEntity::class, parentColumns = ["id"], childColumns = ["productionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["productionId"]), Index(value = ["businessId"])]
)
data class ProductionLineEntity(
    @PrimaryKey val id: String,
    val productionId: String,
    val businessId: String,
    val itemId: String,
    val itemName: String,
    val sizeLabel: String?,
    val qty: Long,
    val valueCents: Long,
    val kind: String
)

/** Labour and other costs of a production, paid from [paidFromCode] (cash, M-Pesa or a bank). */
@Entity(
    tableName = "production_costs",
    foreignKeys = [ForeignKey(entity = ProductionEntity::class, parentColumns = ["id"], childColumns = ["productionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["productionId"]), Index(value = ["businessId"])]
)
data class ProductionCostEntity(
    @PrimaryKey val id: String,
    val productionId: String,
    val businessId: String,
    val description: String,
    val amountCents: Long,
    val paidFromCode: String
)
