package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TaxRateBasis {
    PERCENTAGE,
    FLAT
}

@Entity(tableName = "tax_types")
data class TaxTypeEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val description: String,
    val rateBasis: String, // "PERCENTAGE" or "FLAT"
    val ratePercent: Double,
    val flatFeeCents: Long,
    val adminFeeCents: Long,
    val isOfficerAuthorized: Boolean = true,
    val isActive: Boolean = true
) {
    fun basisEnum(): TaxRateBasis =
        TaxRateBasis.entries.firstOrNull { it.name == rateBasis } ?: TaxRateBasis.FLAT
}
