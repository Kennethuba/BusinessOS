package com.example.businessos.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A booked session, or time blocked out of the diary ([isBlock]). */
@Entity(
    tableName = "appointments",
    foreignKeys = [ForeignKey(entity = BusinessEntity::class, parentColumns = ["id"], childColumns = ["businessId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("businessId"), Index("customerId")]
)
data class AppointmentEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String?,
    /** Client's name, or for blocked time "Personal time" or where the counsellor will be. */
    val title: String,
    val startAt: Long,
    val endAt: Long,
    val isBlock: Boolean = false,
    val isOnline: Boolean = false,
    val feeCents: Long = 0L,
    /** BOOKED, INVOICED, CANCELLED, POSTPONED (moved to a new time) or WAITING (postponed, no date yet). */
    val status: String = "BOOKED",
    val invoiceId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
