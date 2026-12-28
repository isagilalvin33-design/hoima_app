package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PaymentMethod(val displayName: String, val requiresReference: Boolean) {
    CASH("Cash", false),
    MOBILE_MONEY("Mobile Money", true),
    CHECK("Check / Bank Draft", true),
    BANK_TRANSFER("Manual Bank Transfer", true),
    POS_EXTERNAL("External POS Slip", true)
}

enum class PaymentSyncStatus(val label: String) {
    CONFIRMED("Confirmed"),
    PENDING_SYNC("Pending Sync")
}

@Entity(
    tableName = "payments",
    indices = [
        Index(value = ["receiptNumber"], unique = true),
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["invoiceId"]),
        Index(value = ["taxpayerId"]),
        Index(value = ["districtZone"]),
        Index(value = ["handoverId"])
    ]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val receiptNumber: String,
    val idempotencyKey: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val taxpayerId: String,
    val taxpayerName: String,
    val taxpayerAccountNumber: String,
    val districtZone: String,
    val taxTypeName: String,
    val amountCents: Long,
    val paymentMethod: String,
    val externalReference: String,
    val paymentFlowMode: String = "MANUAL_DEMO",
    val syncStatus: String, // CONFIRMED or PENDING_SYNC
    val collectedAtMillis: Long,
    val syncedAtMillis: Long?,
    val officerId: String,
    val officerName: String,
    val officerBadge: String,
    val handoverId: String? = null
) {
    fun methodEnum(): PaymentMethod =
        PaymentMethod.entries.firstOrNull { it.name == paymentMethod } ?: PaymentMethod.CASH

    fun syncEnum(): PaymentSyncStatus =
        PaymentSyncStatus.entries.firstOrNull { it.name == syncStatus } ?: PaymentSyncStatus.PENDING_SYNC
}
