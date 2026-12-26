package com.example.businessos.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "suppliers",
    foreignKeys = [
        ForeignKey(
            entity = BusinessEntity::class,
            parentColumns = ["id"],
            childColumns = ["businessId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["businessId"]),
        Index(value = ["businessId", "name"])
    ]
)
data class SupplierEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val balanceCents: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    /** How we pay them / how they pay us: CASH, MPESA_PAYBILL, MPESA_TILL, MPESA_SEND or BANK. */
    val payMethod: String = "",
    val payBank: String = "",
    /** Account number, paybill number, till number or phone number, depending on payMethod. */
    val payNumber: String = "",
    /** The account name for a paybill. */
    val payAccount: String = "",
    val creditDays: Int = 0,
    /** 0 means no limit. */
    val creditLimitCents: Long = 0L
)
