package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class InvoiceStatus {
    UNPAID,
    PARTIAL,
    PAID,
    OVERDUE
}

@Entity(
    tableName = "invoices",
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["taxpayerId"]),
        Index(value = ["districtZone"])
    ]
)
data class InvoiceEntity(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val taxpayerId: String,
    val taxpayerName: String,
    val taxpayerAccountNumber: String,
    val districtZone: String,
    val taxTypeId: String,
    val taxTypeCode: String,
    val taxTypeName: String,
    val baseAmountCents: Long,
    val calculatedTaxCents: Long,
    val adminFeeCents: Long,
    val totalAmountCents: Long,
    val paidAmountCents: Long,
    val status: String, // UNPAID, PARTIAL, PAID, OVERDUE
    val dueDateMillis: Long,
    val issuedAtMillis: Long,
    val issuedByOfficerId: String,
    val issuedByOfficerName: String,
    val notes: String = ""
) {
    val remainingCents: Long
        get() = (totalAmountCents - paidAmountCents).coerceAtLeast(0L)

    fun statusEnum(): InvoiceStatus =
        InvoiceStatus.entries.firstOrNull { it.name == status } ?: InvoiceStatus.UNPAID
}
