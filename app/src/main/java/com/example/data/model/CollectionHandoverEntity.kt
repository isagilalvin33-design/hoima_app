package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class HandoverReceiverRole(val displayName: String) {
    TREASURY_CASHIER("Treasury Cashier"),
    ZONE_SUPERVISOR("Zone Supervisor"),
    BANK_DEPOSIT("Bank Deposit")
}

@Entity(
    tableName = "collection_handovers",
    indices = [
        Index(value = ["handoverNumber"], unique = true),
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["districtZone"])
    ]
)
data class CollectionHandoverEntity(
    @PrimaryKey val id: String,
    val handoverNumber: String,
    val idempotencyKey: String,
    val districtZone: String,
    val officerId: String,
    val officerName: String,
    val officerBadge: String,
    val receiverName: String,
    val receiverRole: String,
    val depositReference: String,
    val cashTotalCents: Long,
    val checkTotalCents: Long,
    val bankTransferTotalCents: Long,
    val posTotalCents: Long,
    val expectedTotalCents: Long,
    val declaredCashCents: Long,
    val declaredTotalCents: Long,
    val varianceCents: Long,
    val paymentCount: Int,
    val pendingSyncCount: Int,
    val syncStatus: String, // CONFIRMED or PENDING_SYNC
    val handedOverAtMillis: Long,
    val notes: String
) {
    fun receiverRoleEnum(): HandoverReceiverRole =
        HandoverReceiverRole.entries.firstOrNull { it.name == receiverRole } ?: HandoverReceiverRole.TREASURY_CASHIER

    fun syncEnum(): PaymentSyncStatus =
        PaymentSyncStatus.entries.firstOrNull { it.name == syncStatus } ?: PaymentSyncStatus.PENDING_SYNC
}
