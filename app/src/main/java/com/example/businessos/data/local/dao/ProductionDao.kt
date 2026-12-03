package com.example.businessos.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.businessos.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBom(bom: BomEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBomLines(lines: List<BomLineEntity>)

    @Query("SELECT * FROM boms WHERE itemId = :itemId")
    suspend fun getBomByItem(itemId: String): BomEntity?

    @Query("DELETE FROM bom_lines WHERE bomId = :bomId")
    suspend fun deleteBomLines(bomId: String)

    @Query("DELETE FROM boms WHERE id = :bomId")
    suspend fun deleteBom(bomId: String)

    @Query("SELECT * FROM boms WHERE businessId = :businessId")
    fun observeBoms(businessId: String): Flow<List<BomEntity>>

    @Query("SELECT * FROM bom_lines WHERE businessId = :businessId")
    fun observeBomLines(businessId: String): Flow<List<BomLineEntity>>

    @Insert
    suspend fun insertProduction(p: ProductionEntity)

    @Insert
    suspend fun insertProductionLines(lines: List<ProductionLineEntity>)

    @Insert
    suspend fun insertProductionCosts(costs: List<ProductionCostEntity>)

    @Query("SELECT COUNT(*) FROM productions WHERE businessId = :businessId")
    suspend fun countProductions(businessId: String): Int
}
