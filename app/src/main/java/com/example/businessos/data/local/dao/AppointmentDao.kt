package com.example.businessos.data.local.dao

import androidx.room.*
import com.example.businessos.data.local.entity.AppointmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppointmentDao {
    @Query("SELECT * FROM appointments WHERE businessId = :businessId ORDER BY startAt")
    fun observe(businessId: String): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE id = :id AND businessId = :businessId")
    suspend fun get(id: String, businessId: String): AppointmentEntity?

    @Query("SELECT * FROM appointments WHERE businessId = :businessId AND status = 'BOOKED' AND startAt < :end AND endAt > :start AND id != :except LIMIT 1")
    suspend fun clash(businessId: String, start: Long, end: Long, except: String): AppointmentEntity?

    @Query("SELECT COUNT(*) FROM appointments WHERE businessId = :businessId AND customerId = :customerId AND status != 'CANCELLED' AND id != :except")
    suspend fun countLive(businessId: String, customerId: String, except: String): Int

    @Query("SELECT * FROM appointments WHERE businessId = :businessId AND status = 'BOOKED' AND isBlock = 0 AND endAt > :now")
    suspend fun upcoming(businessId: String, now: Long): List<AppointmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(a: AppointmentEntity)

    @Query("DELETE FROM appointments WHERE id = :id AND businessId = :businessId AND isBlock = 1")
    suspend fun deleteBlock(id: String, businessId: String)
}
