package com.example.businessos.data.model

/** Contact, preferred way of paying and credit terms for a customer or a supplier. */
data class PartyTerms(
    val email: String = "",
    val payMethod: String = "",
    val payBank: String = "",
    val payNumber: String = "",
    val payAccount: String = "",
    val creditDays: Int = 0,
    val creditLimit: Money = Money.ZERO
)
