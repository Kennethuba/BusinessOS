package com.example.businessos.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A note, a follow-up reminder, or a record that a message was started, kept against one customer. */
@Entity(
    tableName = "customer_notes",
    indices = [Index(value = ["businessId"]), Index(value = ["customerId"])]
)
data class CustomerNoteEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    /** NOTE, FOLLOW_UP or MESSAGE. */
    val kind: String,
    val text: String,
    val dueAt: Long? = null,
    val doneAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
