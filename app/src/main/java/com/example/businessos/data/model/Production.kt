package com.example.businessos.data.model

/** A material used or scrap kept in a production. [valueCents] is the total value, used for scrap (0 = none). */
data class MakeLine(val itemId: String, val sizeLabel: String?, val qty: Long, val valueCents: Long = 0L)

/** Labour or another cost of making stock. */
data class MakeCost(val description: String, val amount: Money)

/** A recipe line: [qty] of the item for the whole recipe output. */
data class BomLineSpec(val itemId: String, val qty: Long, val byProduct: Boolean = false)
