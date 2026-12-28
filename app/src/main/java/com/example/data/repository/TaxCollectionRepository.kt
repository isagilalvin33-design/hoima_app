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
import com.example.data.local.SyncDao
import com.example.data.remote.ApiClient
import com.example.data.remote.ApiException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.Flow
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
    val authorityConfig: AuthorityConfig = AuthorityConfig(),
    private val remote: ApiClient? = null,
    private val syncDao: SyncDao? = null
) {
    constructor(context: Context) : this(
        dao = CivicTaxDatabase.getInstance(context.applicationContext).civicTaxDao(),
        sessionPreferences = SessionPreferences(context.applicationContext),
        appContext = context.applicationContext,
        remote = ApiClient.fromBuildConfig(),
        syncDao = CivicTaxDatabase.getInstance(context.applicationContext).syncDao()
    )

    /** False means demo mode: nothing leaves the phone. */
    val isServerConnected: Boolean get() = remote != null

    val signedInOfficer: Flow<OfficerProfile?> =
        if (remote != null) sessionPreferences.remoteOfficer
        else sessionPreferences.signedInOfficerId.map { DemoOfficers.findById(it) }

    val offlineFieldMode: Flow<Boolean> = sessionPreferences.offlineFieldMode

    suspend fun signInWithDemoCredentials(usernameOrId: String, password: String): Result<OfficerProfile> {
        val normalized = usernameOrId.trim()
        if (remote != null) {
            return try {
                val (officer, tokens) = withContext(Dispatchers.IO) { remote.login(normalized, password) }
                sessionPreferences.setRemoteSession(officer, tokens.refresh)
                sessionPreferences.setLastAccessOk(System.currentTimeMillis())
                Result.success(officer)
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.message ?: "Sign-in failed. Check your connection."))
            }
        }
        val officer = DemoOfficers.all.firstOrNull {
            it.username.equals(normalized, ignoreCase = true) ||
                it.email.equals(normalized, ignoreCase = true) ||
                it.badgeNumber.equals(normalized, ignoreCase = true) ||
                it.id.equals(normalized, ignoreCase = true)
        } ?: return Result.failure(IllegalArgumentException("Username not found. Please check your username and try again."))

        if (officer.demoPin != password.trim()) {
            return Result.failure(IllegalArgumentException("Incorrect password. Please try again."))
        }
        sessionPreferences.setSignedInOfficer(officer.id)
        return Result.success(officer)
    }

    suspend fun signInQuickDemo(officer: OfficerProfile): Result<OfficerProfile> {
        if (remote != null) return Result.failure(SecurityException("Demo sign-in is disabled."))
        sessionPreferences.setSignedInOfficer(officer.id)
        return Result.success(officer)
    }

    suspend fun signOut() {
        if (remote != null) sessionPreferences.clearRemoteSession()
        else sessionPreferences.setSignedInOfficer(null)
    }

    suspend fun setOfflineFieldMode(enabled: Boolean) {
        sessionPreferences.setOfflineFieldMode(enabled)
    }

    private fun shortCode(): String = UUID.randomUUID().toString().take(8).uppercase(Locale.US)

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
        val accountCandidate = when {
            trimmed.startsWith("HCTM:TP:", ignoreCase = true) -> trimmed.substringAfter(":TP:").trim()
            trimmed.startsWith("CIVICTAX:TP:", ignoreCase = true) -> trimmed.substringAfter(":TP:").trim()
            else -> trimmed
        }
        val match = dao.findTaxpayerRawByQr(trimmed)
            ?: dao.findTaxpayerRawByAccount(accountCandidate)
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
            if (remote != null) {
                collectionBlock(officer)?.let { return Result.failure(IllegalStateException(it)) }
            }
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
                    val seq = shortCode()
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
                id = "tp_${UUID.randomUUID()}",
                accountNumber = accountNumber,
                name = trimmedName.take(120),
                businessOrProperty = trimmedBusiness.take(140),
                phone = trimmedPhone.take(40),
                email = trimmedEmail.take(120),
                address = trimmedAddress.take(180),
                districtZone = officer.assignedZone,
                qrCodePayload = "HCTM:TP:$accountNumber",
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
            if (remote != null) {
                collectionBlock(officer)?.let { return Result.failure(IllegalStateException(it)) }
            }
            if (remote != null && enteredBaseCents % 100L != 0L) {
                return Result.failure(IllegalArgumentException("Enter whole shillings."))
            }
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
            val randomSuffix = shortCode()
            val dateCode = SimpleDateFormat("yyyy", Locale.US).format(Date(now))
            val invoice = InvoiceEntity(
                id = "inv_${UUID.randomUUID()}",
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
            if (remote != null) {
                collectionBlock(officer)?.let { return Result.failure(IllegalStateException(it)) }
                referenceProblem(method, externalReference)?.let { return Result.failure(IllegalArgumentException(it)) }
            }
            if (remote != null && amountCents % 100L != 0L) {
                return Result.failure(IllegalArgumentException("Enter whole shillings."))
            }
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
            val seq = shortCode()
            val receiptNumber = "RCT-$dateStamp-$seq"

            val effectiveOffline = remote != null || isOfflineMode || !isDeviceNetworkAvailable()
            val syncStatus = if (effectiveOffline) PaymentSyncStatus.PENDING_SYNC else PaymentSyncStatus.CONFIRMED

            val payment = PaymentEntity(
                id = "pay_${UUID.randomUUID()}",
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
            if (remote != null) {
                collectionBlock(officer)?.let { return Result.failure(IllegalStateException(it)) }
                referenceProblem(method, externalReference)?.let { return Result.failure(IllegalArgumentException(it)) }
            }
            if (remote != null && paymentAmountCents % 100L != 0L) {
                return Result.failure(IllegalArgumentException("Enter whole shillings."))
            }
            if (remote != null && assessmentBaseCents % 100L != 0L) {
                return Result.failure(IllegalArgumentException("Enter whole shillings."))
            }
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

            val effectiveOffline = remote != null || isOfflineMode || !isDeviceNetworkAvailable()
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
                val seq = shortCode()
                createdPayments += PaymentEntity(
                    id = "pay_${UUID.randomUUID()}",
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

                val invSeq = shortCode()
                val newInvoiceId = "inv_${UUID.randomUUID()}"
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
                val rctSeq = shortCode()
                createdPayments += PaymentEntity(
                    id = "pay_${UUID.randomUUID()}",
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
            if (remote != null) {
                return serverHandover(remote, syncDao!!, officer, receiverName, receiverRole,
                    depositReference, declaredCashCents, idempotencyKey, notes)
            }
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
            val seq = shortCode()
            val effectiveOffline = remote != null || isOfflineMode || !isDeviceNetworkAvailable()
            val syncStatus = if (effectiveOffline) PaymentSyncStatus.PENDING_SYNC else PaymentSyncStatus.CONFIRMED

            val handover = CollectionHandoverEntity(
                id = "hnd_${UUID.randomUUID()}",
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
        if (remote != null) return syncWithServer(remote, syncDao!!, officer)
        return try {
            val count = dao.markPendingPaymentsSynced(officer.assignedZone, System.currentTimeMillis())
            dao.markPendingHandoversSynced(officer.assignedZone)
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun syncWithServer(api: ApiClient, sync: SyncDao, officer: OfficerProfile): Result<Int> =
        withContext(Dispatchers.IO) { syncLock.withLock { runSync(api, sync, officer) } }

    private suspend fun runSync(api: ApiClient, sync: SyncDao, officer: OfficerProfile): Result<Int> {
        try {
            val deviceId = sessionPreferences.deviceId(officer.id).first() ?: error("Pair this device first.")
            val token = accessToken(api)
            val failures = mutableListOf<String>()
            var sent = 0

            // One bad record must not block the rest; lock and session errors stop everything.
            suspend fun attempt(label: String, block: suspend () -> Unit) {
                try {
                    block()
                } catch (e: ApiException) {
                    if (e.code in STOP_CODES) throw e
                    failures += "$label: ${e.message}"
                }
            }

            sync.unsentTaxpayers().forEach { t ->
                attempt(t.name) {
                    val body = JSONObject()
                        .put("business_name", t.businessOrProperty).put("owner_name", t.name)
                        .put("tin", t.accountNumber).put("phone", t.phone)
                        .put("email", t.email.ifBlank { null })
                        .put("physical_address", t.address)
                        .put("client_ref", t.id)
                        .put("device_id", deviceId)
                    sync.adoptTaxpayerId(t.id, api.post("/businesses", body, token).getString("id"))
                }
            }

            sync.unsentInvoices(officer.id).filterNot { it.taxpayerId.startsWith("tp") }.forEach { inv ->
                attempt(inv.invoiceNumber) {
                    val body = JSONObject()
                        .put("business_id", inv.taxpayerId).put("tax_type", inv.taxTypeName)
                        .put("base_amount", inv.totalAmountCents / 100)
                        .put("due_date", isoUtc(inv.dueDateMillis))
                        .put("notes", inv.notes.ifBlank { null })
                        .put("idempotency_key", inv.id)
                        .put("device_id", deviceId)
                    val res = api.post("/invoices", body, token)
                    sync.adoptInvoiceId(inv.id, res.getString("id"), res.getString("invoice_number"))
                }
            }

            sync.unsentPayments(officer.id).filterNot { it.invoiceId.startsWith("inv") }.forEach { p ->
                attempt(p.receiptNumber) {
                    val receipt = sendPayment(api, p, deviceId, token)
                    sync.confirmPayment(p.id, receipt, System.currentTimeMillis())
                    sent++
                }
            }

            // Download only when everything went up, so unsent payments are never overwritten.
            val unsent = sync.unsentTaxpayers().size + sync.unsentInvoices(officer.id).size +
                sync.unsentPayments(officer.id).size
            if (failures.isEmpty() && unsent == 0) {
                download(api.get("/mobile/bootstrap?device_id=$deviceId", token), sync, officer)
                downloadHistory(api, token, sync, officer)
            }
            api.post("/devices/heartbeat", JSONObject().put("device_id", deviceId)
                .put("sync_status", if (failures.isEmpty()) "synced" else "failed"), token)
            sessionPreferences.setLastAccessOk(System.currentTimeMillis())

            return if (failures.isEmpty()) Result.success(sent)
            else Result.failure(IllegalStateException("${failures.size} record(s) not sent. ${failures.first()}"))
        } catch (e: ApiException) {
            if (e.code in SIGN_OUT_CODES) sessionPreferences.clearRemoteSession()
            return Result.failure(IllegalStateException(e.message))
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Sync failed, records kept on phone. ${e.message.orEmpty()}"))
        }
    }

    // ---- connected mode: pairing, lock checks, payments, handover, history ----

    fun deviceId(officer: OfficerProfile): Flow<String?> = sessionPreferences.deviceId(officer.id)
    fun pairingCode(officer: OfficerProfile): Flow<String?> = sessionPreferences.pairingCode(officer.id)

    /** Refresh tokens rotate, so callers must hold syncLock. */
    private suspend fun accessToken(api: ApiClient): String {
        val saved = sessionPreferences.refreshToken.first() ?: error("Sign out and sign in again.")
        val tokens = api.refresh(saved)
        sessionPreferences.setRefreshToken(tokens.refresh)
        return tokens.access
    }

    private suspend fun <T> online(block: suspend (ApiClient, String) -> T): Result<T> =
        withContext(Dispatchers.IO) {
            val api = remote ?: return@withContext Result.failure(IllegalStateException("No server configured."))
            syncLock.withLock {
                try {
                    Result.success(block(api, accessToken(api)))
                } catch (e: ApiException) {
                    if (e.code in SIGN_OUT_CODES) sessionPreferences.clearRemoteSession()
                    Result.failure(e)
                } catch (e: Exception) {
                    Result.failure(IllegalStateException("Cannot reach the server. ${e.message.orEmpty()}"))
                }
            }
        }

    suspend fun requestPairing(officer: OfficerProfile): Result<Unit> = online { api, token ->
        val body = JSONObject().put("device_type", "android_pos")
            .put("model", android.os.Build.MODEL).put("manufacturer", android.os.Build.MANUFACTURER)
        sessionPreferences.setPairingCode(officer.id, api.post("/devices/pair/request", body, token).getString("code"))
    }

    suspend fun checkPairing(officer: OfficerProfile): Result<Unit> = online { api, token ->
        val code = sessionPreferences.pairingCode(officer.id).first() ?: error("Request a code first.")
        val res = api.get("/devices/pair/status?code=$code", token)
        check(res.optString("status") == "approved" && !res.isNull("approved_device_id")) {
            "Not approved yet (${res.optString("status")})."
        }
        sessionPreferences.setDeviceId(officer.id, res.getString("approved_device_id"))
    }

    /** Signs out if the system is locked or the session was ended. Silent when offline. */
    suspend fun checkAccess() {
        online { api, token ->
            val access = api.get("/system/access", token)
            if (access.optBoolean("allowed") && !access.optBoolean("locked")) {
                sessionPreferences.setLastAccessOk(System.currentTimeMillis())
            } else {
                sessionPreferences.clearRemoteSession()
            }
        }
    }

    /** Non-null means this phone may not collect right now. */
    private suspend fun collectionBlock(officer: OfficerProfile): String? {
        if (sessionPreferences.deviceId(officer.id).first() == null) return "Pair this device first."
        val since = System.currentTimeMillis() - sessionPreferences.lastAccessOk.first()
        // A negative value means the phone's clock was turned back.
        return if (since > OFFLINE_LIMIT_MILLIS || since < -5 * 60 * 1000L) {
            "Offline too long. Connect to the internet and press Sync Now."
        } else null
    }

    private fun referenceProblem(method: PaymentMethod, reference: String): String? {
        val parts = reference.split(",", limit = 2).map { it.trim() }
        return when {
            method == PaymentMethod.CASH -> null
            method == PaymentMethod.CHECK || method == PaymentMethod.BANK_TRANSFER ->
                if (parts.size == 2 && parts.all { it.isNotEmpty() }) null
                else "Enter bank name, then a comma, then the number. Example: Stanbic, 000123"
            reference.isBlank() -> "Enter the transaction reference."
            else -> null
        }
    }

    /** Returns the server's receipt number. */
    private fun sendPayment(api: ApiClient, p: PaymentEntity, deviceId: String, token: String): String {
        val method = p.methodEnum()
        val body = JSONObject()
            .put("invoice_id", p.invoiceId).put("device_id", deviceId)
            .put("amount", p.amountCents / 100)

        // Cheques and bank transfers wait for the office to verify them.
        if (method == PaymentMethod.CHECK || method == PaymentMethod.BANK_TRANSFER) {
            val parts = p.externalReference.split(",", limit = 2).map { it.trim() }
            body.put("business_id", p.taxpayerId)
                .put("bank_name", parts.first()).put("transaction_reference", parts.last())
                .put("notes", method.displayName).put("client_ref", p.idempotencyKey)
            return api.post("/bank-transfers", body, token).getString("receipt_number")
        }

        val wire = when (method) {
            PaymentMethod.MOBILE_MONEY -> "mobile_money"
            PaymentMethod.POS_EXTERNAL -> "pos"
            else -> "cash"
        }
        body.put("payment_method", wire)
            .put("reference_number", p.externalReference.ifBlank { null })
            .put("receipt_number", p.receiptNumber)
            .put("paid_at", isoUtc(p.collectedAtMillis))
            .put("idempotency_key", p.idempotencyKey)
        return api.post("/payments", body, token).getJSONObject("payment").getString("receipt_number")
    }

    private suspend fun downloadHistory(api: ApiClient, token: String, sync: SyncDao, officer: OfficerProfile) {
        val seen = mutableSetOf<String>()
        var offset = 0
        while (offset < 20_000) {
            val items = api.get("/payments?offset=$offset", token).getJSONArray("items")
            var fresh = 0
            for (n in 0 until items.length()) {
                val p = items.getJSONObject(n)
                fun text(key: String) = if (p.isNull(key)) "" else p.optString(key)
                val id = p.getString("id")
                if (!seen.add(id)) continue
                fresh++
                val status = text("status")
                if (status !in setOf("success", "completed", "pending")) continue
                if (sync.countPayment(id, p.getString("receipt_number")) > 0) continue

                val invoice = sync.invoice(text("invoice_id"))
                val taxpayer = sync.taxpayer(text("business_id"))
                val method = when (text("payment_method")) {
                    "mobile_money" -> PaymentMethod.MOBILE_MONEY
                    "bank_transfer" -> PaymentMethod.BANK_TRANSFER
                    "pos", "card" -> PaymentMethod.POS_EXTERNAL
                    else -> PaymentMethod.CASH
                }
                val paidAt = millis(text("paid_at"))
                val note = if (status == "pending") " (pending verification)" else ""
                sync.addPayment(
                    PaymentEntity(
                        id = id, receiptNumber = p.getString("receipt_number"), idempotencyKey = "server_$id",
                        invoiceId = text("invoice_id"), invoiceNumber = invoice?.invoiceNumber ?: "-",
                        taxpayerId = text("business_id"), taxpayerName = taxpayer?.name ?: "Taxpayer",
                        taxpayerAccountNumber = taxpayer?.accountNumber ?: "-",
                        districtZone = officer.assignedZone, taxTypeName = invoice?.taxTypeName ?: "Revenue",
                        amountCents = p.getLong("amount") * 100, paymentMethod = method.name,
                        externalReference = text("reference_number") + note,
                        syncStatus = PaymentSyncStatus.CONFIRMED.name,
                        collectedAtMillis = paidAt, syncedAtMillis = paidAt,
                        officerId = officer.id, officerName = officer.fullName,
                        officerBadge = officer.badgeNumber,
                        handoverId = "server" // already counted by the server's cash balance
                    )
                )
            }
            if (items.length() < 200 || fresh == 0) break
            offset += 200
        }
    }

    private suspend fun serverHandover(
        api: ApiClient, sync: SyncDao, officer: OfficerProfile, receiverName: String,
        receiverRole: HandoverReceiverRole, depositReference: String, declaredCashCents: Long,
        idempotencyKey: String, notes: String
    ): Result<CollectionHandoverEntity> {
        if (declaredCashCents < 0L || declaredCashCents % 100L != 0L) {
            return Result.failure(IllegalArgumentException("Enter the cash in whole shillings."))
        }
        // Cash still on the phone must reach the server first, or the expected total is short.
        val synced = withContext(Dispatchers.IO) { syncLock.withLock { runSync(api, sync, officer) } }
        if (sync.unsentPayments(officer.id).any { it.methodEnum() == PaymentMethod.CASH }) {
            return Result.failure(IllegalStateException(
                synced.exceptionOrNull()?.message ?: "Some cash payments are not uploaded yet."))
        }
        return online { _, token ->
            val deviceId = sessionPreferences.deviceId(officer.id).first() ?: error("Pair this device first.")
            val body = JSONObject().put("device_id", deviceId).put("actual_amount", declaredCashCents / 100)
                .put("notes", listOf(receiverName, depositReference, notes)
                    .filter { it.isNotBlank() }.joinToString(" | ").take(500))
            val res = api.post("/handovers", body, token)
            check(!res.optBoolean("already_pending")) {
                "A handover is already waiting for the office to confirm it."
            }
            val expected = res.getLong("expected_amount") * 100
            val unsettled = dao.getUnsettledPaymentsForOfficerInZone(officer.id, officer.assignedZone)
                .filter { it.methodEnum() == PaymentMethod.CASH && it.syncEnum() == PaymentSyncStatus.CONFIRMED }
            val handover = CollectionHandoverEntity(
                id = res.getString("id"), handoverNumber = "HND-" + res.getString("id").take(8).uppercase(Locale.US),
                idempotencyKey = idempotencyKey, districtZone = officer.assignedZone,
                officerId = officer.id, officerName = officer.fullName, officerBadge = officer.badgeNumber,
                receiverName = receiverName.trim(), receiverRole = receiverRole.name,
                depositReference = depositReference.trim().take(80),
                cashTotalCents = expected, checkTotalCents = 0L, bankTransferTotalCents = 0L,
                posTotalCents = 0L, expectedTotalCents = expected,
                declaredCashCents = declaredCashCents, declaredTotalCents = declaredCashCents,
                varianceCents = declaredCashCents - expected, paymentCount = unsettled.size,
                pendingSyncCount = 0, syncStatus = PaymentSyncStatus.CONFIRMED.name,
                handedOverAtMillis = System.currentTimeMillis(), notes = notes.trim().take(240)
            )
            dao.submitCollectionHandover(handover, unsettled.map { it.id })
            handover
        }
    }

    private suspend fun download(json: JSONObject, sync: SyncDao, officer: OfficerProfile) {
        fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
        fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

        json.getJSONArray("businesses").objects().forEach { b ->
            val id = b.getString("id")
            val old = sync.taxpayer(id)
            val account = b.text("tin").ifBlank { "BIZ-" + id.take(8).uppercase(Locale.US) }
            sync.saveTaxpayer(
                TaxpayerEntity(
                    id = id, accountNumber = account,
                    name = b.text("owner_name").ifBlank { b.text("business_name") },
                    businessOrProperty = b.text("business_name"), phone = b.text("phone"),
                    email = old?.email.orEmpty(), address = old?.address ?: b.text("division"),
                    districtZone = officer.assignedZone, qrCodePayload = "HCTM:TP:$account",
                    createdAtMillis = old?.createdAtMillis ?: System.currentTimeMillis()
                )
            )
        }

        json.getJSONArray("invoices").objects().forEach { i ->
            val id = i.getString("id")
            if (i.text("status") == "voided") {
                sync.deleteInvoice(id)
                return@forEach
            }
            val taxpayer = sync.taxpayer(i.text("business_id")) ?: return@forEach
            val type = CivicTaxDatabase.serverTaxTypes.firstOrNull { it.name == i.text("tax_type") }
            val total = i.getLong("total") * 100
            val paid = i.getLong("paid_amount") * 100
            val due = millis(i.text("due_date"))
            val status = when {
                paid >= total -> InvoiceStatus.PAID
                due > 0 && due < System.currentTimeMillis() -> InvoiceStatus.OVERDUE
                paid > 0 -> InvoiceStatus.PARTIAL
                else -> InvoiceStatus.UNPAID
            }
            sync.saveInvoice(
                InvoiceEntity(
                    id = id, invoiceNumber = i.getString("invoice_number"), taxpayerId = taxpayer.id,
                    taxpayerName = taxpayer.name, taxpayerAccountNumber = taxpayer.accountNumber,
                    districtZone = officer.assignedZone, taxTypeId = type?.id ?: "srv_9",
                    taxTypeCode = type?.code ?: "REV-10", taxTypeName = i.text("tax_type"),
                    baseAmountCents = total, calculatedTaxCents = total, adminFeeCents = 0L,
                    totalAmountCents = total, paidAmountCents = paid, status = status.name,
                    dueDateMillis = due, issuedAtMillis = millis(i.text("issue_date")),
                    issuedByOfficerId = "server", issuedByOfficerName = "Dashboard",
                    notes = i.text("notes")
                )
            )
        }
    }

    private fun utcFormat(pattern: String) =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun isoUtc(millis: Long): String = utcFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").format(Date(millis))

    /** Server timestamps are UTC. */
    private fun millis(value: String): Long = runCatching {
        if (value.length >= 19) utcFormat("yyyy-MM-dd'T'HH:mm:ss").parse(value.take(19))!!.time
        else utcFormat("yyyy-MM-dd").parse(value)!!.time
    }.getOrDefault(0L)

    private companion object {
        val syncLock = Mutex()
        val SIGN_OUT_CODES = setOf("SYSTEM_LOCKED", "SESSION_REVOKED", "UNAUTHENTICATED")
        val STOP_CODES = SIGN_OUT_CODES + setOf(
            "DEVICE_LOCKED", "DEVICE_NOT_APPROVED", "DEVICE_ASSIGNMENT_MISMATCH", "HANDOVER_OVERDUE"
        )
        /** How long a phone may collect without reaching the server. */
        const val OFFLINE_LIMIT_MILLIS = 24 * 60 * 60 * 1000L
    }
}
