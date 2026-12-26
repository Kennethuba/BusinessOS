package com.example.businessos.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.businessos.data.model.Money

@Entity(
    tableName = "customers",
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
        Index(value = ["businessId", "phone"], unique = true),
        Index(value = ["businessId", "name"])
    ]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val phone: String,
    val balanceCents: Long = 0L,
    val dueDate: Long? = null,
    val notes: String = "",
    val lastReminderSent: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // Customer relationship details. WhatsApp is only needed when it differs from the phone number.
    val whatsapp: String = "",
    val email: String = "",
    val facebook: String = "",
    val instagram: String = "",
    val tiktok: String = "",
    val town: String = "",
    val tags: String = "",
    /** Month and day, written MM-dd, so the shop can greet on birthdays. */
    val birthday: String = "",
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
) {
    val balance: Double get() = balanceCents / 100.0
    val balanceMoney: Money get() = Money(balanceCents)
}
