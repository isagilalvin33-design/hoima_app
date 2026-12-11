package com.example.data.model

data class AuthorityConfig(
    val authorityName: String = "Municipal Revenue Authority",
    val departmentName: String = "Field Collection Division",
    val currencyCode: String = "USD",
    val currencySymbol: String = "$",
    val minorUnitDivisor: Long = 100L,
    val ruleSetVersion: String = "Configurable Demo Schedule (Read-Only)",
    val paymentGatewayConfigured: Boolean = false
)
