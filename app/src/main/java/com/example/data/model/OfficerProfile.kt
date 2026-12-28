package com.example.data.model

data class OfficerProfile(
    val id: String,
    val username: String,
    val fullName: String,
    val badgeNumber: String,
    val email: String,
    val assignedZone: String,
    val roleTitle: String = "Field Revenue Officer",
    val canEditTaxRates: Boolean = false,
    val canGrantRoles: Boolean = false,
    val canViewAllZones: Boolean = false,
    val demoPin: String
)

object DemoOfficers {
    val all: List<OfficerProfile> = listOf(
        OfficerProfile(
            id = "off_vance",
            username = "evance",
            fullName = "Elena Vance",
            badgeNumber = "REV-408",
            email = "e.vance@revenue.local",
            assignedZone = "District 4 — Central Market",
            roleTitle = "Field Revenue Officer",
            canEditTaxRates = false,
            canGrantRoles = false,
            canViewAllZones = false,
            demoPin = "4080"
        ),
        OfficerProfile(
            id = "off_cole",
            username = "mcole",
            fullName = "Marcus Cole",
            badgeNumber = "REV-712",
            email = "m.cole@revenue.local",
            assignedZone = "District 7 — Harbor Commercial",
            roleTitle = "Senior Field Collector",
            canEditTaxRates = false,
            canGrantRoles = false,
            canViewAllZones = false,
            demoPin = "7120"
        )
    )

    fun findById(id: String?): OfficerProfile? = all.firstOrNull { it.id == id }
}
