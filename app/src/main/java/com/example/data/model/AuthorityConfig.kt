package com.example.data.model

data class AuthorityConfig(
    val authorityName: String = "Hoima City",
    val departmentName: String = "Tax Management System",
    val currencyCode: String = "UGX",
    val currencySymbol: String = "UGX",
    val minorUnitDivisor: Long = 100L,
    val ruleSetVersion: String = "Configurable Demo Schedule (Read-Only)",
    val paymentGatewayConfigured: Boolean = false
)
