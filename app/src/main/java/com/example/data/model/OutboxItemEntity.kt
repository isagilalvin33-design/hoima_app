package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class OutboxStatus {
    PENDING,
    SYNCED,
    FAILED_PERMANENT
}

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["status"])
    ]
)
data class OutboxItemEntity(
    @PrimaryKey val clientRef: String,
    val itemType: String, // "taxpayer", "invoice", "payment", "bank_transfer"
    val payloadJson: String,
    val idempotencyKey: String,
    val status: String = OutboxStatus.PENDING.name,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun statusEnum(): OutboxStatus =
        OutboxStatus.entries.firstOrNull { it.name == status } ?: OutboxStatus.PENDING
}
