package com.example.businessos.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.businessos.data.local.entity.CustomerNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CrmDao {
    @Query("SELECT * FROM customer_notes WHERE customerId = :customerId AND businessId = :businessId ORDER BY createdAt DESC")
    fun observeNotes(customerId: String, businessId: String): Flow<List<CustomerNoteEntity>>

    @Insert
    suspend fun insertNote(note: CustomerNoteEntity)

    @Query("UPDATE customer_notes SET doneAt = :doneAt WHERE id = :id AND businessId = :businessId")
    suspend fun setDone(id: String, businessId: String, doneAt: Long?)

    @Query("DELETE FROM customer_notes WHERE id = :id AND businessId = :businessId")
    suspend fun deleteNote(id: String, businessId: String)

    @Query("DELETE FROM customer_notes WHERE customerId = :customerId AND businessId = :businessId")
    suspend fun deleteForCustomer(customerId: String, businessId: String)
}
