package com.example.businessos.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.businessos.data.local.entity.ItemSizeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemSizeDao {
    @Query("SELECT * FROM item_sizes WHERE businessId = :businessId ORDER BY CAST(label AS REAL), label")
    fun observeForBusiness(businessId: String): Flow<List<ItemSizeEntity>>

    @Query("SELECT * FROM item_sizes WHERE itemId = :itemId ORDER BY CAST(label AS REAL), label")
    suspend fun getByItem(itemId: String): List<ItemSizeEntity>

    @Query("SELECT * FROM item_sizes WHERE itemId = :itemId AND label = :label LIMIT 1")
    suspend fun find(itemId: String, label: String): ItemSizeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(size: ItemSizeEntity)

    @Query("UPDATE item_sizes SET stockQty = stockQty + :delta WHERE id = :id")
    suspend fun adjust(id: String, delta: Long)

    @Query("UPDATE item_sizes SET priceCents = :priceCents WHERE id = :id")
    suspend fun setPrice(id: String, priceCents: Long?)
}
