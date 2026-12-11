package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.CivicTaxDao
import com.example.data.local.CivicTaxDatabase
import com.example.data.local.SessionPreferences
import com.example.data.model.AuthorityConfig
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.DemoOfficers
import com.example.data.model.HandoverReceiverRole
import com.example.data.model.InvoiceEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.OfficerProfile
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSyncStatus
import com.example.data.model.TaxRateBasis
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import com.example.util.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface QrLookupResult {
    data class Found(val taxpayer: TaxpayerEntity) : QrLookupResult
    data class AccessDenied(val restrictedZone: String) : QrLookupResult
    data object NotFound : QrLookupResult
}

class DuplicatePaymentException(message: String) : IllegalStateException(message)

data class DirectPaymentOutcome(
    val primaryReceipt: PaymentEntity,
    val allReceipts: List<PaymentEntity>,
    val generatedInvoice: InvoiceEntity?,
    val syncedExistingInvoices: List<InvoiceEntity>
)

class TaxCollectionRepository(
    private val dao: CivicTaxDao,
    private val sessionPreferences: SessionPreferences,
    private val appContext: Context? = null,
    val authorityConfig: AuthorityConfig = AuthorityConfig()
) {
    constructor(context: Context) : this(
        dao = CivicTaxDatabase.getInstance(context.applicationContext).civicTaxDao(),
        sessionPreferences = SessionPreferences(context.applicationContext),
        appContext = context.applicationContext
    )

    val signedInOfficer: Flow<OfficerProfile?> = sessionPreferences.signedInOfficerId.map { id ->
        DemoOfficers.findById(id)
    }

    val offlineFieldMode: Flow<Boolean> = sessionPreferences.offlineFieldMode

    suspend fun signInWithDemoCredentials(badgeOrId: String, pin: String): Result<OfficerProfile> {
        val normalized = badgeOrId.trim()
        val officer = DemoOfficers.all.firstOrNull {
            it.id.equals(normalized, ignoreCase = true) ||
                it.badgeNumber.equals(normalized, ignoreCase = true)
        } ?: return Result.failure(IllegalArgumentException("Officer badge not found in demo directory."))

        if (officer.demoPin != pin.trim()) {
            return Result.failure(IllegalArgumentException("Incorrect badge PIN. Check demo credentials below."))
        }
        sessionPreferences.setSignedInOfficer(officer.id)
        return Result.success(officer)
    }

    suspend fun signInQuickDemo(officer: OfficerProfile): Result<OfficerProfile> {
        sessionPreferences.setSignedInOfficer(officer.id)
        return Result.success(officer)
    }

    suspend fun signOut() {
        sessionPreferences.setSignedInOfficer(null)
    }

    suspend fun setOfflineFieldMode(enabled: Boolean) {
        sessionPreferences.setOfflineFieldMode(enabled)
    }

    fun isDeviceNetworkAvailable(): Boolean {
        val ctx = appContext ?: return true
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    // Read-only tax catalog
    fun observeAuthorizedTaxTypes(): Flow<List<TaxTypeEntity>> = dao.observeAuthorizedTaxTypes()

    suspend fun getHotelTaxTypeId(): String {
        val taxTypes = dao.observeAuthorizedTaxTypes().first()
        val match = taxTypes.firstOrNull {
            it.name.contains("hotel", ignoreCase = true) ||
                it.name.contains("lodge", ignoreCase = true) ||
                it.name.contains("guest", ignoreCase = true) ||
                it.code.startsWith("HOT", ignoreCase = true)
        } ?: taxTypes.firstOrNull()
        return match?.id ?: "tax_hot"
    }

    // Role & permission enforcement guards (officers cannot mutate rates or grant roles)
    fun attemptModifyTaxRate(@Suppress("UNUSED_PARAMETER") officer: OfficerProfile): Result<Unit> =
        Result.failure(SecurityException("Access denied: Only Revenue Authority administrators can modify tax rates."))

    fun attemptGrantRole(@Suppress("UNUSED_PARAMETER") officer: OfficerProfile): Result<Unit> =
        Result.failure(SecurityException("Access denied: Field officers cannot grant or modify roles."))

    // Zone-scoped observers
    fun observeTaxpayers(officer: OfficerProfile): Flow<List<TaxpayerEntity>> =
        dao.observeTaxpayersByZone(officer.assignedZone)

    fun observeTaxpayerDetail(taxpayerId: String, officer: OfficerProfile): Flow<TaxpayerEntity?> =
        dao.observeTaxpayerByIdInZone(taxpayerId, officer.assignedZone)

    fun observeInvoices(officer: OfficerProfile): Flow<List<InvoiceEntity>> =
        dao.observeInvoicesByZone(officer.assignedZone)

    fun observeInvoicesForTaxpayer(taxpayerId: String, officer: OfficerProfile): Flow<List<InvoiceEntity>> =
        dao.observeInvoicesForTaxpayer(taxpayerId, officer.assignedZone)

    fun observeInvoice(invoiceId: String, officer: OfficerProfile): Flow<InvoiceEntity?> =
        dao.observeInvoiceByIdInZone(invoiceId, officer.assignedZone)

    fun observePayments(officer: OfficerProfile): Flow<List<PaymentEntity>> =
        dao.observePaymentsByZone(officer.assignedZone)

    fun observePaymentsForTaxpayer(taxpayerId: String, officer: OfficerProfile): Flow<List<PaymentEntity>> =
        dao.observePaymentsForTaxpayer(taxpayerId, officer.assignedZone)

    fun observeReceipt(paymentId: String, officer: OfficerProfile): Flow<PaymentEntity?> =
        dao.observePaymentByIdInZone(paymentId, officer.assignedZone)

    fun observePendingSyncCount(officer: OfficerProfile): Flow<Int> =
        dao.observePendingSyncCount(officer.assignedZone)

    fun observeHandovers(officer: OfficerProfile): Flow<List<CollectionHandoverEntity>> =
        dao.observeHandoversByZone(officer.assignedZone)

    fun observeHandover(handoverId: String, officer: OfficerProfile): Flow<CollectionHandoverEntity?> =
        dao.observeHandoverByIdInZone(handoverId, officer.assignedZone)

    suspend fun lookupTaxpayerByQr(rawPayload: String, officer: OfficerProfile): QrLookupResult {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return QrLookupResult.NotFound
        val match = dao.findTaxpayerRawByQr(trimmed)
            ?: dao.findTaxpayerRawByAccount(trimmed)
            ?: return QrLookupResult.NotFound

        return if (match.districtZone == officer.assignedZone || officer.canViewAllZones) {
            QrLookupResult.Found(match)
        } else {
            QrLookupResult.AccessDenied(match.districtZone)
        }
    }

    suspend fun registerTaxpayer(
        officer: OfficerProfile,
        name: String,
        businessOrProperty: String,
        phone: String,
        email: String,
        address: String,
        customAccountNumber: String = ""
    ): Result<TaxpayerEntity> {
        return try {
            val trimmedName = name.trim()
            val trimmedBusiness = businessOrProperty.trim()
            val trimmedPhone = phone.trim()
            val trimmedEmail = email.trim()
            val trimmedAddress = address.trim()
            val trimmedCustomAcct = customAccountNumber.trim().uppercase(Locale.US)

            if (trimmedName.length < 2) {
                return Result.failure(IllegalArgumentException("Enter the taxpayer's full name or legal entity name."))
            }
            if (trimmedBusiness.length < 2) {
                return Result.failure(IllegalArgumentException("Enter the business name, stall, or property description."))
            }
            if (trimmedPhone.length < 6) {
                return Result.failure(IllegalArgumentException("Enter a valid contact phone number."))
            }
            if (trimmedEmail.isNotEmpty() && (!trimmedEmail.contains("@") || !trimmedEmail.contains("."))) {
                return Result.failure(IllegalArgumentException("Enter a valid email address or leave email blank."))
            }
            if (trimmedAddress.length < 3) {
                return Result.failure(IllegalArgumentException("Enter the physical address or stall location."))
            }

            val zoneDigits = officer.assignedZone.filter { it.isDigit() }.ifEmpty { "1" }
            var accountNumber = if (trimmedCustomAcct.isNotEmpty()) {
                if (trimmedCustomAcct.length < 4) {
                    return Result.failure(IllegalArgumentException("Account / TIN must be at least 4 characters."))
                }
                if (dao.findTaxpayerRawByAccount(trimmedCustomAcct) != null) {
                    return Result.failure(
                        IllegalArgumentException("Account / TIN \"$trimmedCustomAcct\" is already registered.")
                    )
                }
                trimmedCustomAcct
            } else {
                var candidate: String
                var attempts = 0
                do {
                    val seq = (1000..9999).random()
                    candidate = "TIN-${zoneDigits}01-$seq"
                    attempts++
                } while (dao.findTaxpayerRawByAccount(candidate) != null && attempts < 10)
                candidate
            }

            if (dao.findTaxpayerRawByAccount(accountNumber) != null) {
                return Result.failure(IllegalArgumentException("Account / TIN \"$accountNumber\" already exists."))
            }

            val now = System.currentTimeMillis()
            val taxpayer = TaxpayerEntity(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                accountNumber = accountNumber,
                name = trimmedName.take(120),
                businessOrProperty = trimmedBusiness.take(140),
                phone = trimmedPhone.take(40),
                email = trimmedEmail.take(120),
                address = trimmedAddress.take(180),
                districtZone = officer.assignedZone,
                qrCodePayload = "CIVICTAX:TP:$accountNumber",
                createdAtMillis = now
            )
            dao.insertTaxpayer(taxpayer)
            Result.success(taxpayer)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createInvoice(
        officer: OfficerProfile,
        taxpayerId: String,
        taxTypeId: String,
        enteredBaseCents: Long,
        dueDateMillis: Long,
        notes: String
    ): Result<InvoiceEntity> {
        return try {
            val taxpayer = dao.getTaxpayerByIdInZone(taxpayerId, officer.assignedZone)
                ?: return Result.failure(SecurityException("Taxpayer not found in your assigned jurisdiction."))

            val taxType = dao.getTaxTypeById(taxTypeId)
                ?: return Result.failure(IllegalArgumentException("Selected tax or fee type does not exist."))

            if (!taxType.isActive || !taxType.isOfficerAuthorized) {
                return Result.failure(SecurityException("You are not authorized to issue invoices for this tax type."))
            }

            if (taxType.basisEnum() == TaxRateBasis.PERCENTAGE && enteredBaseCents <= 0L) {
                return Result.failure(IllegalArgumentException("Taxable amount must be greater than zero."))
            }

            val effectiveBaseCents = if (taxType.basisEnum() == TaxRateBasis.FLAT) {
                if (enteredBaseCents > 0L) enteredBaseCents else taxType.flatFeeCents
            } else {
                enteredBaseCents
            }

            val breakdown = if (taxType.basisEnum() == TaxRateBasis.FLAT) {
                // Keep official flat fee immutable even if officer passes quantity=1
                Formatters.calculateInvoiceBreakdown(taxType.flatFeeCents, taxType)
            } else {
                Formatters.calculateInvoiceBreakdown(effectiveBaseCents, taxType)
            }

            if (breakdown.totalAmountCents <= 0L) {
                return Result.failure(IllegalArgumentException("Calculated invoice total must be positive."))
            }

            val now = System.currentTimeMillis()
            val randomSuffix = (1000..9999).random()
            val dateCode = SimpleDateFormat("yyyy", Locale.US).format(Date(now))
            val invoice = InvoiceEntity(
                id = "inv_${UUID.randomUUID().toString().take(8)}",
                invoiceNumber = "INV-$dateCode-$randomSuffix",
                taxpayerId = taxpayer.id,
                taxpayerName = taxpayer.name,
                taxpayerAccountNumber = taxpayer.accountNumber,
                districtZone = officer.assignedZone,
                taxTypeId = taxType.id,
                taxTypeCode = taxType.code,
                taxTypeName = taxType.name,
                baseAmountCents = breakdown.baseAmountCents,
                calculatedTaxCents = breakdown.calculatedTaxCents,
                adminFeeCents = breakdown.adminFeeCents,
                totalAmountCents = breakdown.totalAmountCents,
                paidAmountCents = 0L,
                status = if (dueDateMillis < now - 86_400_000L) InvoiceStatus.OVERDUE.name else InvoiceStatus.UNPAID.name,
                dueDateMillis = dueDateMillis,
                issuedAtMillis = now,
                issuedByOfficerId = officer.id,
                issuedByOfficerName = officer.fullName,
                notes = notes.trim().take(240)
            )
            dao.insertInvoice(invoice)
            Result.success(invoice)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordPayment(
        officer: OfficerProfile,
        invoiceId: String,
        amountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        isOfflineMode: Boolean
    ): Result<PaymentEntity> {
        return try {
            // 1. Idempotency check (prevents double-submit / duplicate payment)
            val existingByKey = dao.findPaymentByIdempotencyKey(idempotencyKey)
            if (existingByKey != null) {
                return Result.failure(
                    DuplicatePaymentException("Duplicate submission prevented: Receipt ${existingByKey.receiptNumber} already exists for this attempt.")
                )
            }

            // 2. Scope & invoice existence check
            val invoice = dao.getInvoiceByIdInZone(invoiceId, officer.assignedZone)
                ?: return Result.failure(SecurityException("Invoice not accessible in your assigned zone."))

            if (invoice.statusEnum() == InvoiceStatus.PAID || invoice.remainingCents <= 0L) {
                return Result.failure(
                    DuplicatePaymentException("Invoice ${invoice.invoiceNumber} is already paid in full.")
                )
            }

            if (amountCents <= 0L) {
                return Result.failure(IllegalArgumentException("Payment amount must be greater than zero."))
            }

            if (amountCents > invoice.remainingCents) {
                return Result.failure(
                    IllegalArgumentException(
                        "Payment exceeds remaining balance (${Formatters.formatMoney(invoice.remainingCents, authorityConfig)})."
                    )
                )
            }

            val trimmedRef = externalReference.trim()
            if (method.requiresReference && trimmedRef.length < 3) {
                return Result.failure(
                    IllegalArgumentException("Please enter a valid ${method.displayName} reference number.")
                )
            }

            // 3. Duplicate guard against rapid repeat or matching external reference on same invoice
            val existingPayments = dao.getPaymentsForInvoice(invoice.id)
            val now = System.currentTimeMillis()
            if (trimmedRef.isNotEmpty() && existingPayments.any {
                    it.externalReference.equals(trimmedRef, ignoreCase = true)
                }
            ) {
                return Result.failure(
                    DuplicatePaymentException("Reference \"$trimmedRef\" was already recorded on invoice ${invoice.invoiceNumber}.")
                )
            }
            val recentIdentical = existingPayments.any {
                it.amountCents == amountCents &&
                    it.paymentMethod == method.name &&
                    (now - it.collectedAtMillis) < 30_000L
            }
            if (recentIdentical) {
                return Result.failure(
                    DuplicatePaymentException("A matching payment for ${invoice.invoiceNumber} was just recorded. Duplicate prevented.")
                )
            }

            // 4. Generate unique receipt number & atomic persistence
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
            val seq = (1000..9999).random()
            val receiptNumber = "RCT-$dateStamp-$seq"

            val effectiveOffline = isOfflineMode || !isDeviceNetworkAvailable()
            val syncStatus = if (effectiveOffline) PaymentSyncStatus.PENDING_SYNC else PaymentSyncStatus.CONFIRMED

            val payment = PaymentEntity(
                id = "pay_${UUID.randomUUID().toString().take(8)}",
                receiptNumber = receiptNumber,
                idempotencyKey = idempotencyKey,
                invoiceId = invoice.id,
                invoiceNumber = invoice.invoiceNumber,
                taxpayerId = invoice.taxpayerId,
                taxpayerName = invoice.taxpayerName,
                taxpayerAccountNumber = invoice.taxpayerAccountNumber,
                districtZone = officer.assignedZone,
                taxTypeName = invoice.taxTypeName,
                amountCents = amountCents,
                paymentMethod = method.name,
                externalReference = trimmedRef,
                paymentFlowMode = if (authorityConfig.paymentGatewayConfigured) "GATEWAY" else "MANUAL_DEMO",
                syncStatus = syncStatus.name,
                collectedAtMillis = now,
                syncedAtMillis = if (effectiveOffline) null else now,
                officerId = officer.id,
                officerName = officer.fullName,
                officerBadge = officer.badgeNumber
            )

            val newPaidCents = invoice.paidAmountCents + amountCents
            val newStatus = when {
                newPaidCents >= invoice.totalAmountCents -> InvoiceStatus.PAID.name
                invoice.dueDateMillis < now -> InvoiceStatus.OVERDUE.name
                else -> InvoiceStatus.PARTIAL.name
            }

            val updatedInvoice = invoice.copy(
                paidAmountCents = newPaidCents,
                status = newStatus
            )

            dao.insertPaymentAndUpdateInvoice(payment, updatedInvoice)
            Result.success(payment)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordDirectPaymentBeforeInvoice(
        officer: OfficerProfile,
        taxpayerId: String,
        taxTypeId: String,
        assessmentBaseCents: Long,
        paymentAmountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        reconcileExistingInvoicesFirst: Boolean,
        isOfflineMode: Boolean,
        notes: String
    ): Result<DirectPaymentOutcome> {
        return try {
            // 1. Idempotency check
            val existingByKey = dao.findPaymentByIdempotencyKey(idempotencyKey)
            if (existingByKey != null) {
                return Result.failure(
                    DuplicatePaymentException(
                        "Duplicate submission prevented: Receipt ${existingByKey.receiptNumber} already exists."
                    )
                )
            }

            // 2. Scope & authorization checks
            val taxpayer = dao.getTaxpayerByIdInZone(taxpayerId, officer.assignedZone)
                ?: return Result.failure(SecurityException("Taxpayer not found in your assigned jurisdiction."))

            val taxType = dao.getTaxTypeById(taxTypeId)
                ?: return Result.failure(IllegalArgumentException("Selected tax or fee type does not exist."))

            if (!taxType.isActive || !taxType.isOfficerAuthorized) {
                return Result.failure(SecurityException("You are not authorized to collect this tax or fee type."))
            }

            if (paymentAmountCents <= 0L) {
                return Result.failure(IllegalArgumentException("Payment amount must be greater than zero."))
            }

            val trimmedRef = externalReference.trim()
            if (method.requiresReference && trimmedRef.length < 3) {
                return Result.failure(
                    IllegalArgumentException("Please enter a valid ${method.displayName} reference number.")
                )
            }

            // 3. Duplicate guard against recent identical direct payment or duplicate external reference
            val now = System.currentTimeMillis()
            val taxpayerPayments = dao.getPaymentsForTaxpayerSync(taxpayer.id, officer.assignedZone)
            if (trimmedRef.isNotEmpty() && taxpayerPayments.any {
                    it.externalReference.equals(trimmedRef, ignoreCase = true)
                }
            ) {
                return Result.failure(
                    DuplicatePaymentException("Reference \"$trimmedRef\" was already recorded for ${taxpayer.name}.")
                )
            }
            val recentIdentical = taxpayerPayments.any {
                it.taxTypeName == taxType.name &&
                    it.amountCents == paymentAmountCents &&
                    it.paymentMethod == method.name &&
                    (now - it.collectedAtMillis) < 30_000L
            }
            if (recentIdentical) {
                return Result.failure(
                    DuplicatePaymentException("A matching direct payment for ${taxpayer.name} was just recorded. Duplicate prevented.")
                )
            }

            // 4. Inspect open invoices already in the system for auto-sync
            val openInvoices = dao.getOpenInvoicesForTaxpayer(taxpayer.id, officer.assignedZone)
            val matchingOpenInvoices = if (reconcileExistingInvoicesFirst) {
                openInvoices.filter { it.taxTypeId == taxType.id && it.remainingCents > 0L }
            } else {
                emptyList()
            }

            val existingRemainingTotal = matchingOpenInvoices.sumOf { it.remainingCents }

            // Compute itemized breakdown for a newly auto-generated invoice (when needed)
            val effectiveBaseCents = if (taxType.basisEnum() == TaxRateBasis.FLAT) {
                taxType.flatFeeCents
            } else {
                if (assessmentBaseCents > 0L) assessmentBaseCents else paymentAmountCents
            }
            val newInvoiceBreakdown = Formatters.calculateInvoiceBreakdown(effectiveBaseCents, taxType)

            val effectiveOffline = isOfflineMode || !isDeviceNetworkAvailable()
            val syncStatus = if (effectiveOffline) PaymentSyncStatus.PENDING_SYNC else PaymentSyncStatus.CONFIRMED
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
            val yearCode = SimpleDateFormat("yyyy", Locale.US).format(Date(now))

            val updatedInvoices = mutableListOf<InvoiceEntity>()
            val createdPayments = mutableListOf<PaymentEntity>()
            var remainingPaymentToAllocate = paymentAmountCents

            // 5. Auto-sync across matching existing open invoices first (when enabled & present)
            matchingOpenInvoices.forEachIndexed { index, openInv ->
                if (remainingPaymentToAllocate <= 0L) return@forEachIndexed
                val applyCents = minOf(remainingPaymentToAllocate, openInv.remainingCents)
                val newPaid = openInv.paidAmountCents + applyCents
                val newStatus = when {
                    newPaid >= openInv.totalAmountCents -> InvoiceStatus.PAID.name
                    openInv.dueDateMillis < now -> InvoiceStatus.OVERDUE.name
                    else -> InvoiceStatus.PARTIAL.name
                }
                updatedInvoices += openInv.copy(paidAmountCents = newPaid, status = newStatus)

                val receiptKey = if (index == 0) idempotencyKey else "${idempotencyKey}_sync_$index"
                val seq = (1000..9999).random()
                createdPayments += PaymentEntity(
                    id = "pay_${UUID.randomUUID().toString().take(8)}",
                    receiptNumber = "RCT-$dateStamp-$seq",
                    idempotencyKey = receiptKey,
                    invoiceId = openInv.id,
                    invoiceNumber = openInv.invoiceNumber,
                    taxpayerId = taxpayer.id,
                    taxpayerName = taxpayer.name,
                    taxpayerAccountNumber = taxpayer.accountNumber,
                    districtZone = officer.assignedZone,
                    taxTypeName = openInv.taxTypeName,
                    amountCents = applyCents,
                    paymentMethod = method.name,
                    externalReference = trimmedRef,
                    paymentFlowMode = if (authorityConfig.paymentGatewayConfigured) "GATEWAY" else "MANUAL_DEMO",
                    syncStatus = syncStatus.name,
                    collectedAtMillis = now,
                    syncedAtMillis = if (effectiveOffline) null else now,
                    officerId = officer.id,
                    officerName = officer.fullName,
                    officerBadge = officer.badgeNumber
                )
                remainingPaymentToAllocate -= applyCents
            }

            // 6. If payment remains (or no matching open invoice existed), auto-generate the Invoice & Receipt
            var generatedInvoice: InvoiceEntity? = null
            if (remainingPaymentToAllocate > 0L) {
                if (taxType.basisEnum() == TaxRateBasis.PERCENTAGE && assessmentBaseCents <= 0L) {
                    return Result.failure(
                        IllegalArgumentException("Enter a positive taxable base amount for ${taxType.name}.")
                    )
                }
                if (remainingPaymentToAllocate > newInvoiceBreakdown.totalAmountCents) {
                    val maxAllowed = existingRemainingTotal + newInvoiceBreakdown.totalAmountCents
                    return Result.failure(
                        IllegalArgumentException(
                            "Payment exceeds total invoiceable amount (${Formatters.formatMoney(maxAllowed, authorityConfig)})."
                        )
                    )
                }

                val invSeq = (1000..9999).random()
                val newInvoiceId = "inv_${UUID.randomUUID().toString().take(8)}"
                val newInvoiceStatus = if (remainingPaymentToAllocate >= newInvoiceBreakdown.totalAmountCents) {
                    InvoiceStatus.PAID.name
                } else {
                    InvoiceStatus.PARTIAL.name
                }

                val newInv = InvoiceEntity(
                    id = newInvoiceId,
                    invoiceNumber = "INV-$yearCode-$invSeq",
                    taxpayerId = taxpayer.id,
                    taxpayerName = taxpayer.name,
                    taxpayerAccountNumber = taxpayer.accountNumber,
                    districtZone = officer.assignedZone,
                    taxTypeId = taxType.id,
                    taxTypeCode = taxType.code,
                    taxTypeName = taxType.name,
                    baseAmountCents = newInvoiceBreakdown.baseAmountCents,
                    calculatedTaxCents = newInvoiceBreakdown.calculatedTaxCents,
                    adminFeeCents = newInvoiceBreakdown.adminFeeCents,
                    totalAmountCents = newInvoiceBreakdown.totalAmountCents,
                    paidAmountCents = remainingPaymentToAllocate,
                    status = newInvoiceStatus,
                    dueDateMillis = now,
                    issuedAtMillis = now,
                    issuedByOfficerId = officer.id,
                    issuedByOfficerName = officer.fullName,
                    notes = notes.trim().ifBlank { "Auto-generated from direct field payment" }.take(240)
                )
                generatedInvoice = newInv

                val receiptKey = if (createdPayments.isEmpty()) idempotencyKey else "${idempotencyKey}_newinv"
                val rctSeq = (1000..9999).random()
                createdPayments += PaymentEntity(
                    id = "pay_${UUID.randomUUID().toString().take(8)}",
                    receiptNumber = "RCT-$dateStamp-$rctSeq",
                    idempotencyKey = receiptKey,
                    invoiceId = newInv.id,
                    invoiceNumber = newInv.invoiceNumber,
                    taxpayerId = taxpayer.id,
                    taxpayerName = taxpayer.name,
                    taxpayerAccountNumber = taxpayer.accountNumber,
                    districtZone = officer.assignedZone,
                    taxTypeName = newInv.taxTypeName,
                    amountCents = remainingPaymentToAllocate,
                    paymentMethod = method.name,
                    externalReference = trimmedRef,
                    paymentFlowMode = if (authorityConfig.paymentGatewayConfigured) "GATEWAY" else "MANUAL_DEMO",
                    syncStatus = syncStatus.name,
                    collectedAtMillis = now,
                    syncedAtMillis = if (effectiveOffline) null else now,
                    officerId = officer.id,
                    officerName = officer.fullName,
                    officerBadge = officer.badgeNumber
                )
            }

            if (createdPayments.isEmpty()) {
                return Result.failure(IllegalStateException("No payment could be applied."))
            }

            dao.applyDirectPaymentAndSyncInvoices(
                newInvoice = generatedInvoice,
                updatedInvoices = updatedInvoices,
                payments = createdPayments
            )

            Result.success(
                DirectPaymentOutcome(
                    primaryReceipt = createdPayments.last(),
                    allReceipts = createdPayments,
                    generatedInvoice = generatedInvoice,
                    syncedExistingInvoices = updatedInvoices
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitCollectionHandover(
        officer: OfficerProfile,
        receiverName: String,
        receiverRole: HandoverReceiverRole,
        depositReference: String,
        declaredCashCents: Long,
        idempotencyKey: String,
        isOfflineMode: Boolean,
        notes: String
    ): Result<CollectionHandoverEntity> {
        return try {
            val existingByKey = dao.findHandoverByIdempotencyKey(idempotencyKey)
            if (existingByKey != null) {
                return Result.failure(
                    DuplicatePaymentException(
                        "Duplicate handover prevented: ${existingByKey.handoverNumber} was already submitted."
                    )
                )
            }

            val trimmedReceiver = receiverName.trim()
            if (trimmedReceiver.length < 2) {
                return Result.failure(
                    IllegalArgumentException("Enter the name of the supervisor, cashier, or bank desk receiving the handover.")
                )
            }
            if (declaredCashCents < 0L) {
                return Result.failure(IllegalArgumentException("Declared cash amount cannot be negative."))
            }

            val todayUnsettled = dao.getUnsettledPaymentsForOfficerInZone(officer.id, officer.assignedZone)
                .filter { Formatters.isSameLocalDay(it.collectedAtMillis) }

            if (todayUnsettled.isEmpty()) {
                return Result.failure(
                    IllegalStateException("No un-handed-over collections found today for ${officer.fullName}.")
                )
            }

            val cashTotal = todayUnsettled
                .filter { it.methodEnum() == PaymentMethod.CASH }
                .sumOf { it.amountCents }
            val checkTotal = todayUnsettled
                .filter { it.methodEnum() == PaymentMethod.CHECK }
                .sumOf { it.amountCents }
            val bankTotal = todayUnsettled
                .filter { it.methodEnum() == PaymentMethod.BANK_TRANSFER }
                .sumOf { it.amountCents }
            val posTotal = todayUnsettled
                .filter { it.methodEnum() == PaymentMethod.POS_EXTERNAL }
                .sumOf { it.amountCents }
            val expectedTotal = cashTotal + checkTotal + bankTotal + posTotal
            val declaredTotal = declaredCashCents + checkTotal + bankTotal + posTotal
            val varianceCents = declaredCashCents - cashTotal
            val trimmedNotes = notes.trim()

            if (varianceCents != 0L && trimmedNotes.length < 5) {
                return Result.failure(
                    IllegalArgumentException("Cash variance detected. Provide an explanation note (min 5 characters).")
                )
            }

            val now = System.currentTimeMillis()
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
            val seq = (1000..9999).random()
            val effectiveOffline = isOfflineMode || !isDeviceNetworkAvailable()
            val syncStatus = if (effectiveOffline) PaymentSyncStatus.PENDING_SYNC else PaymentSyncStatus.CONFIRMED

            val handover = CollectionHandoverEntity(
                id = "hnd_${UUID.randomUUID().toString().take(8)}",
                handoverNumber = "HND-$dateStamp-$seq",
                idempotencyKey = idempotencyKey,
                districtZone = officer.assignedZone,
                officerId = officer.id,
                officerName = officer.fullName,
                officerBadge = officer.badgeNumber,
                receiverName = trimmedReceiver,
                receiverRole = receiverRole.name,
                depositReference = depositReference.trim().take(80),
                cashTotalCents = cashTotal,
                checkTotalCents = checkTotal,
                bankTransferTotalCents = bankTotal,
                posTotalCents = posTotal,
                expectedTotalCents = expectedTotal,
                declaredCashCents = declaredCashCents,
                declaredTotalCents = declaredTotal,
                varianceCents = varianceCents,
                paymentCount = todayUnsettled.size,
                pendingSyncCount = todayUnsettled.count { it.syncEnum() == PaymentSyncStatus.PENDING_SYNC },
                syncStatus = syncStatus.name,
                handedOverAtMillis = now,
                notes = trimmedNotes.take(240)
            )

            dao.submitCollectionHandover(handover, todayUnsettled.map { it.id })
            Result.success(handover)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncPendingPayments(officer: OfficerProfile, isOfflineMode: Boolean): Result<Int> {
        if (isOfflineMode || !isDeviceNetworkAvailable()) {
            return Result.failure(IllegalStateException("Still offline. Pending payments are preserved safely on device."))
        }
        return try {
            val count = dao.markPendingPaymentsSynced(officer.assignedZone, System.currentTimeMillis())
            dao.markPendingHandoversSynced(officer.assignedZone)
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
