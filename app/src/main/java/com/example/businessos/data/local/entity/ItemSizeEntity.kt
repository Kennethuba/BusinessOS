package com.example.businessos.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One size of an item, e.g. "Oxford" in size 42, with its own stock and an optional own price. */
@Entity(
    tableName = "item_sizes",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["itemId", "label"], unique = true),
        Index(value = ["businessId"])
    ]
)
data class ItemSizeEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val itemId: String,
    val label: String,
    val stockQty: Long = 0L,
    /** Null means this size sells at the item's normal price. */
    val priceCents: Long? = null
)
