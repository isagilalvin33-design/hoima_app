package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "taxpayers",
    indices = [
        Index(value = ["accountNumber"], unique = true),
        Index(value = ["qrCodePayload"], unique = true)
    ]
)
data class TaxpayerEntity(
    @PrimaryKey val id: String,
    val accountNumber: String,
    val name: String,
    val businessOrProperty: String,
    val phone: String,
    val email: String,
    val address: String,
    val districtZone: String,
    val qrCodePayload: String,
    val createdAtMillis: Long
)
