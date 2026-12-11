package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CivicTaxDao
import com.example.data.local.CivicTaxDatabase
import com.example.data.local.SessionPreferences
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.DemoOfficers
import com.example.data.model.HandoverReceiverRole
import com.example.data.model.InvoiceEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.OutboxItemEntity
import com.example.data.model.OutboxStatus
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSyncStatus
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import com.example.data.repository.DuplicatePaymentException
import com.example.data.repository.QrLookupResult
import com.example.data.repository.TaxCollectionRepository
import com.example.util.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaxCollectionRepositoryTest {

    private lateinit var fakeDao: FakeCivicTaxDao
    private lateinit var repository: TaxCollectionRepository

    @Before
    fun setup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fakeDao = FakeCivicTaxDao()
        CivicTaxDatabase.seedInitialData(fakeDao)
        repository = TaxCollectionRepository(
            dao = fakeDao,
            sessionPreferences = SessionPreferences(context),
            appContext = null
        )
    }

    @Test
    fun `configurable invoice breakdown handles flat and percentage tax rules`() {
        val flatTax = TaxTypeEntity(
            id = "t1",
            code = "FLAT-1",
            name = "Permit",
            description = "",
            rateBasis = "FLAT",
            ratePercent = 0.0,
            flatFeeCents = 12_000L,
            adminFeeCents = 500L
        )
        val flatBreakdown = Formatters.calculateInvoiceBreakdown(12_000L, flatTax)
        assertEquals(12_500L, flatBreakdown.totalAmountCents)

        val pctTax = TaxTypeEntity(
            id = "t2",
            code = "PCT-1",
            name = "Turnover",
            description = "",
            rateBasis = "PERCENTAGE",
            ratePercent = 4.5,
            flatFeeCents = 0L,
            adminFeeCents = 250L
        )
        val pctBreakdown = Formatters.calculateInvoiceBreakdown(200_000L, pctTax)
        assertEquals(9_000L, pctBreakdown.calculatedTaxCents)
        assertEquals(9_250L, pctBreakdown.totalAmountCents)
    }

    @Test
    fun `officer cannot access out-of-zone taxpayer QR or modify rates or grant roles`() = runTest {
        val officer = DemoOfficers.all.first()

        val denied = repository.lookupTaxpayerByQr("CIVICTAX:TP:TIN-909-0012", officer)
        assertTrue(denied is QrLookupResult.AccessDenied)

        val found = repository.lookupTaxpayerByQr("CIVICTAX:TP:TIN-401-8821", officer)
        assertTrue(found is QrLookupResult.Found)

        assertTrue(repository.attemptModifyTaxRate(officer).exceptionOrNull() is SecurityException)
        assertTrue(repository.attemptGrantRole(officer).exceptionOrNull() is SecurityException)
    }

    @Test
    fun `duplicate payment is prevented and offline pending payments sync cleanly`() = runTest {
        val officer = DemoOfficers.all.first()
        val invoices = repository.observeInvoices(officer).first()
        val unpaidInvoice = invoices.first { it.id == "inv_1003" }

        val firstResult = repository.recordPayment(
            officer = officer,
            invoiceId = unpaidInvoice.id,
            amountCents = unpaidInvoice.remainingCents,
            method = PaymentMethod.CASH,
            externalReference = "",
            idempotencyKey = "idem_key_1",
            isOfflineMode = true
        )
        assertTrue(firstResult.isSuccess)
        val payment = firstResult.getOrThrow()
        assertEquals(PaymentSyncStatus.PENDING_SYNC.name, payment.syncStatus)

        val dupResult = repository.recordPayment(
            officer = officer,
            invoiceId = unpaidInvoice.id,
            amountCents = unpaidInvoice.remainingCents,
            method = PaymentMethod.CASH,
            externalReference = "",
            idempotencyKey = "idem_key_1",
            isOfflineMode = true
        )
        assertTrue(dupResult.exceptionOrNull() is DuplicatePaymentException)

        val updatedInvoice = repository.observeInvoice(unpaidInvoice.id, officer).first()!!
        assertEquals(InvoiceStatus.PAID.name, updatedInvoice.status)

        val syncResult = repository.syncPendingPayments(officer, isOfflineMode = false)
        assertEquals(1, syncResult.getOrThrow())

        val syncedPayment = repository.observeReceipt(payment.id, officer).first()!!
        assertEquals(PaymentSyncStatus.CONFIRMED.name, syncedPayment.syncStatus)
    }

    @Test
    fun `direct payment before invoicing auto-generates invoice and receipt and prevents duplicates`() = runTest {
        val officer = DemoOfficers.all.first()
        val result = repository.recordDirectPaymentBeforeInvoice(
            officer = officer,
            taxpayerId = "tp_101",
            taxTypeId = "tax_sgn",
            assessmentBaseCents = 8_000L,
            paymentAmountCents = 8_000L,
            method = PaymentMethod.POS_EXTERNAL,
            externalReference = "POS-99102",
            idempotencyKey = "direct_idem_1",
            reconcileExistingInvoicesFirst = true,
            isOfflineMode = false,
            notes = "Walk-in signage payment"
        )
        assertTrue(result.isSuccess)
        val outcome = result.getOrThrow()
        assertTrue(outcome.syncedExistingInvoices.isEmpty())
        val genInvoice = outcome.generatedInvoice!!
        assertEquals(InvoiceStatus.PAID.name, genInvoice.status)
        assertEquals(8_000L, genInvoice.paidAmountCents)
        assertEquals(genInvoice.id, outcome.primaryReceipt.invoiceId)
        assertEquals(genInvoice.invoiceNumber, outcome.primaryReceipt.invoiceNumber)

        val liveInvoices = repository.observeInvoices(officer).first()
        assertTrue(liveInvoices.any { it.id == genInvoice.id && it.status == InvoiceStatus.PAID.name })
        val liveReceipts = repository.observePayments(officer).first()
        assertTrue(liveReceipts.any { it.id == outcome.primaryReceipt.id })

        val duplicate = repository.recordDirectPaymentBeforeInvoice(
            officer = officer,
            taxpayerId = "tp_101",
            taxTypeId = "tax_sgn",
            assessmentBaseCents = 8_000L,
            paymentAmountCents = 8_000L,
            method = PaymentMethod.POS_EXTERNAL,
            externalReference = "POS-99102",
            idempotencyKey = "direct_idem_1",
            reconcileExistingInvoicesFirst = true,
            isOfflineMode = false,
            notes = "Walk-in signage payment"
        )
        assertTrue(duplicate.exceptionOrNull() is DuplicatePaymentException)
    }

    @Test
    fun `direct payment auto-syncs with matching open invoice already in system`() = runTest {
        val officer = DemoOfficers.all.first()
        val result = repository.recordDirectPaymentBeforeInvoice(
            officer = officer,
            taxpayerId = "tp_101",
            taxTypeId = "tax_mkt",
            assessmentBaseCents = 4_500L,
            paymentAmountCents = 9_000L,
            method = PaymentMethod.BANK_TRANSFER,
            externalReference = "TRF-44551",
            idempotencyKey = "direct_sync_1",
            reconcileExistingInvoicesFirst = true,
            isOfflineMode = false,
            notes = "Settle open stall fee + next stall fee"
        )
        assertTrue(result.isSuccess)
        val outcome = result.getOrThrow()
        assertEquals(1, outcome.syncedExistingInvoices.size)
        assertEquals("inv_1001", outcome.syncedExistingInvoices.first().id)
        assertEquals(InvoiceStatus.PAID.name, outcome.syncedExistingInvoices.first().status)
        assertEquals(2, outcome.allReceipts.size)

        val newInv = outcome.generatedInvoice!!
        assertEquals(InvoiceStatus.PAID.name, newInv.status)
        assertEquals(4_500L, newInv.paidAmountCents)

        val syncedExisting = repository.observeInvoice("inv_1001", officer).first()!!
        assertEquals(InvoiceStatus.PAID.name, syncedExisting.status)
        assertEquals(4_500L, syncedExisting.paidAmountCents)
    }

    @Test
    fun `daily collection handover settles today payments prevents duplicates and rejects second handover`() = runTest {
        val officer = DemoOfficers.all.first()

        val res = repository.submitCollectionHandover(
            officer = officer,
            receiverName = "Treasury Desk A",
            receiverRole = HandoverReceiverRole.TREASURY_CASHIER,
            depositReference = "BAG-101",
            declaredCashCents = 8_000L,
            idempotencyKey = "handover_idem_1",
            isOfflineMode = false,
            notes = ""
        )
        assertTrue(res.isSuccess)
        val handover = res.getOrThrow()
        assertEquals(1, handover.paymentCount)
        assertEquals(8_000L, handover.cashTotalCents)
        assertEquals(8_000L, handover.expectedTotalCents)
        assertEquals(8_000L, handover.declaredCashCents)
        assertEquals(0L, handover.varianceCents)

        val dupRes = repository.submitCollectionHandover(
            officer = officer,
            receiverName = "Treasury Desk A",
            receiverRole = HandoverReceiverRole.TREASURY_CASHIER,
            depositReference = "BAG-101",
            declaredCashCents = 8_000L,
            idempotencyKey = "handover_idem_1",
            isOfflineMode = false,
            notes = ""
        )
        assertTrue(dupRes.exceptionOrNull() is DuplicatePaymentException)

        val secondRes = repository.submitCollectionHandover(
            officer = officer,
            receiverName = "Treasury Desk A",
            receiverRole = HandoverReceiverRole.TREASURY_CASHIER,
            depositReference = "BAG-102",
            declaredCashCents = 8_000L,
            idempotencyKey = "handover_idem_2",
            isOfflineMode = false,
            notes = ""
        )
        assertTrue(secondRes.isFailure)

        val settledPay = repository.observeReceipt("pay_101", officer).first()!!
        assertEquals(handover.id, settledPay.handoverId)
    }

    @Test
    fun `collection handover requires audit note when cash variance exists and syncs when online`() = runTest {
        val officer = DemoOfficers.all.first()

        val missingNote = repository.submitCollectionHandover(
            officer = officer,
            receiverName = "Shift Supervisor",
            receiverRole = HandoverReceiverRole.ZONE_SUPERVISOR,
            depositReference = "",
            declaredCashCents = 7_500L,
            idempotencyKey = "handover_var_1",
            isOfflineMode = true,
            notes = ""
        )
        assertTrue(missingNote.isFailure)

        val okRes = repository.submitCollectionHandover(
            officer = officer,
            receiverName = "Shift Supervisor",
            receiverRole = HandoverReceiverRole.ZONE_SUPERVISOR,
            depositReference = "POUCH-77",
            declaredCashCents = 7_500L,
            idempotencyKey = "handover_var_2",
            isOfflineMode = true,
            notes = "Short $5 due to damaged bill rejected at counter"
        )
        assertTrue(okRes.isSuccess)
        val handover = okRes.getOrThrow()
        assertEquals(-500L, handover.varianceCents)
        assertEquals(7_500L, handover.declaredTotalCents)
        assertEquals(PaymentSyncStatus.PENDING_SYNC.name, handover.syncStatus)

        val syncRes = repository.syncPendingPayments(officer, isOfflineMode = false)
        assertTrue(syncRes.isSuccess)
        val syncedHandover = repository.observeHandover(handover.id, officer).first()!!
        assertEquals(PaymentSyncStatus.CONFIRMED.name, syncedHandover.syncStatus)
    }

    @Test
    fun `registering a new taxpayer auto-generates zone-scoped TIN and QR payload`() = runTest {
        val officer = DemoOfficers.all.first()

        val res = repository.registerTaxpayer(
            officer = officer,
            name = "Kofi Mensah",
            businessOrProperty = "Mensah Auto Workshop",
            phone = "+1-555-0412",
            email = "kofi@mensahauto.example",
            address = "Plot 18, West Market Road",
            customAccountNumber = ""
        )
        assertTrue(res.isSuccess)
        val created = res.getOrThrow()
        assertEquals(officer.assignedZone, created.districtZone)
        assertTrue(created.accountNumber.startsWith("TIN-401-"))
        assertEquals("CIVICTAX:TP:${created.accountNumber}", created.qrCodePayload)

        val zoneTaxpayers = repository.observeTaxpayers(officer).first()
        assertTrue(zoneTaxpayers.any { it.id == created.id && it.name == "Kofi Mensah" })

        val qrResult = repository.lookupTaxpayerByQr(created.qrCodePayload, officer)
        assertTrue(qrResult is QrLookupResult.Found)
    }

    @Test
    fun `registering taxpayer rejects duplicate account number and invalid contact fields`() = runTest {
        val officer = DemoOfficers.all.first()

        val dupRes = repository.registerTaxpayer(
            officer = officer,
            name = "Duplicate Entity",
            businessOrProperty = "Corner Shop",
            phone = "+1-555-0999",
            email = "",
            address = "12 River Street",
            customAccountNumber = "tin-401-8821"
        )
        assertTrue(dupRes.isFailure)

        val badEmail = repository.registerTaxpayer(
            officer = officer,
            name = "Valid Name",
            businessOrProperty = "Valid Shop",
            phone = "+1-555-0888",
            email = "not-an-email",
            address = "14 River Street"
        )
        assertTrue(badEmail.isFailure)

        val badPhone = repository.registerTaxpayer(
            officer = officer,
            name = "Valid Name",
            businessOrProperty = "Valid Shop",
            phone = "123",
            email = "",
            address = "14 River Street"
        )
        assertTrue(badPhone.isFailure)
    }

    @Test
    fun `authentication sign in validates badge and pin correctly`() = runTest {
        val successRes = repository.signInWithDemoCredentials("REV-408", "4080")
        assertTrue(successRes.isSuccess)
        assertEquals("off_vance", successRes.getOrThrow().id)

        val badPinRes = repository.signInWithDemoCredentials("REV-408", "0000")
        assertTrue(badPinRes.isFailure)

        val badBadgeRes = repository.signInWithDemoCredentials("UNKNOWN", "1234")
        assertTrue(badBadgeRes.isFailure)
    }

    @Test
    fun `server confirmed receipts and partial sync behavior preserve queue integrity`() = runTest {
        val officer = DemoOfficers.all.first()
        val invoices = repository.observeInvoices(officer).first()
        val unpaid = invoices.first()

        val recordRes = repository.recordPayment(
            officer = officer,
            invoiceId = unpaid.id,
            amountCents = unpaid.remainingCents,
            method = PaymentMethod.CASH,
            externalReference = "EXT-REF-1",
            idempotencyKey = "idem_sync_test",
            isOfflineMode = true
        )
        assertTrue(recordRes.isSuccess)
        val payment = recordRes.getOrThrow()
        assertEquals(PaymentSyncStatus.PENDING_SYNC.name, payment.syncStatus)

        val offlineSync = repository.syncPendingPayments(officer, isOfflineMode = true)
        assertTrue(offlineSync.isFailure)

        val pendingCount = repository.observePendingSyncCount(officer).first()
        assertTrue(pendingCount > 0)
    }
}

private 0class FakeCivicTaxDao : CivicTaxDao {
    private val taxTypes = MutableStateFlow<List<TaxTypeEntity>>(emptyList())
    private val taxpayers = MutableStateFlow<List<TaxpayerEntity>>(emptyList())
    private val invoices = MutableStateFlow<List<InvoiceEntity>>(emptyList())
    private val payments = MutableStateFlow<List<PaymentEntity>>(emptyList())
    private val handovers = MutableStateFlow<List<CollectionHandoverEntity>>(emptyList())

    override fun observeAuthorizedTaxTypes(): Flow<List<TaxTypeEntity>> =
        taxTypes.map { list -> list.filter { it.isActive && it.isOfficerAuthorized } }

    override suspend fun getTaxTypeById(taxTypeId: String): TaxTypeEntity? =
        taxTypes.value.firstOrNull { it.id == taxTypeId }

    override fun observeTaxpayersByZone(zone: String): Flow<List<TaxpayerEntity>> =
        taxpayers.map { list -> list.filter { it.districtZone == zone } }

    override fun observeTaxpayerByIdInZone(taxpayerId: String, zone: String): Flow<TaxpayerEntity?> =
        taxpayers.map { list -> list.firstOrNull { it.id == taxpayerId && it.districtZone == zone } }

    override suspend fun getTaxpayerByIdInZone(taxpayerId: String, zone: String): TaxpayerEntity? =
        taxpayers.value.firstOrNull { it.id == taxpayerId && it.districtZone == zone }

    override suspend fun findTaxpayerRawByQr(qrPayload: String): TaxpayerEntity? =
        taxpayers.value.firstOrNull { it.qrCodePayload == qrPayload }

    override suspend fun findTaxpayerRawByAccount(accountNumber: String): TaxpayerEntity? =
        taxpayers.value.firstOrNull { it.accountNumber == accountNumber }

    override suspend fun insertTaxpayer(taxpayer: TaxpayerEntity) {
        taxpayers.value = taxpayers.value + taxpayer
    }

    override fun observeInvoicesByZone(zone: String): Flow<List<InvoiceEntity>> =
        invoices.map { list -> list.filter { it.districtZone == zone } }

    override fun observeInvoicesForTaxpayer(taxpayerId: String, zone: String): Flow<List<InvoiceEntity>> =
        invoices.map { list -> list.filter { it.taxpayerId == taxpayerId && it.districtZone == zone } }

    override fun observeInvoiceByIdInZone(invoiceId: String, zone: String): Flow<InvoiceEntity?> =
        invoices.map { list -> list.firstOrNull { it.id == invoiceId && it.districtZone == zone } }

    override suspend fun getInvoiceByIdInZone(invoiceId: String, zone: String): InvoiceEntity? =
        invoices.value.firstOrNull { it.id == invoiceId && it.districtZone == zone }

    override suspend fun insertInvoice(invoice: InvoiceEntity) {
        invoices.value = invoices.value + invoice
    }

    override suspend fun updateInvoice(invoice: InvoiceEntity) {
        invoices.value = invoices.value.map { if (it.id == invoice.id) invoice else it }
    }

    override fun observePaymentsByZone(zone: String): Flow<List<PaymentEntity>> =
        payments.map { list -> list.filter { it.districtZone == zone } }

    override fun observePaymentsForTaxpayer(taxpayerId: String, zone: String): Flow<List<PaymentEntity>> =
        payments.map { list -> list.filter { it.taxpayerId == taxpayerId && it.districtZone == zone } }

    override fun observePaymentByIdInZone(paymentId: String, zone: String): Flow<PaymentEntity?> =
        payments.map { list -> list.firstOrNull { it.id == paymentId && it.districtZone == zone } }

    override suspend fun getPaymentsForInvoice(invoiceId: String): List<PaymentEntity> =
        payments.value.filter { it.invoiceId == invoiceId }

    override suspend fun findPaymentByIdempotencyKey(idempotencyKey: String): PaymentEntity? =
        payments.value.firstOrNull { it.idempotencyKey == idempotencyKey }

    override fun observePendingSyncCount(zone: String): Flow<Int> =
        payments.map { list -> list.count { it.districtZone == zone && it.syncStatus == PaymentSyncStatus.PENDING_SYNC.name } }

    override suspend fun getOpenInvoicesForTaxpayer(taxpayerId: String, zone: String): List<InvoiceEntity> =
        invoices.value.filter { it.taxpayerId == taxpayerId && it.districtZone == zone && it.status != InvoiceStatus.PAID.name }

    override suspend fun getPaymentsForTaxpayerSync(taxpayerId: String, zone: String): List<PaymentEntity> =
        payments.value.filter { it.taxpayerId == taxpayerId && it.districtZone == zone }

    override suspend fun insertPayment(payment: PaymentEntity) {
        payments.value = payments.value + payment
    }

    override suspend fun markPendingPaymentsSynced(zone: String, syncedAtMillis: Long): Int {
        var count = 0
        payments.value = payments.value.map { p ->
            if (p.districtZone == zone && p.syncStatus == PaymentSyncStatus.PENDING_SYNC.name) {
                count++
                p.copy(syncStatus = PaymentSyncStatus.CONFIRMED.name, syncedAtMillis = syncedAtMillis)
            } else {
                p
            }
        }
        return count
    }

    override fun observeHandoversByZone(zone: String): Flow<List<CollectionHandoverEntity>> =
        handovers.map { list -> list.filter { it.districtZone == zone } }

    override fun observeHandoverByIdInZone(handoverId: String, zone: String): Flow<CollectionHandoverEntity?> =
        handovers.map { list -> list.firstOrNull { it.id == handoverId && it.districtZone == zone } }

    override suspend fun findHandoverByIdempotencyKey(idempotencyKey: String): CollectionHandoverEntity? =
        handovers.value.firstOrNull { it.idempotencyKey == idempotencyKey }

    override suspend fun getUnsettledPaymentsForOfficerInZone(officerId: String, zone: String): List<PaymentEntity> =
        payments.value.filter { it.officerId == officerId && it.districtZone == zone && it.handoverId == null }

    override suspend fun insertHandover(handover: CollectionHandoverEntity) {
        handovers.value = handovers.value + handover
    }

    override suspend fun markPaymentsHandedOver(paymentIds: List<String>, handoverId: String) {
        payments.value = payments.value.map { p ->
            if (p.id in paymentIds) p.copy(handoverId = handoverId) else p
        }
    }

    override suspend fun markPendingHandoversSynced(zone: String): Int {
        var count = 0
        handovers.value = handovers.value.map { h ->
            if (h.districtZone == zone && h.syncStatus == PaymentSyncStatus.PENDING_SYNC.name) {
                count++
                h.copy(syncStatus = PaymentSyncStatus.CONFIRMED.name)
            } else {
                h
            }
        }
        return count
    }

    override suspend fun seedTaxTypes(items: List<TaxTypeEntity>) {
        taxTypes.value = items
    }

    override suspend fun seedTaxpayers(items: List<TaxpayerEntity>) {
        taxpayers.value = items
    }

    override suspend fun seedInvoices(items: List<InvoiceEntity>) {
        invoices.value = items
    }

    override suspend fun seedPayments(items: List<PaymentEntity>) {
        payments.value = items
    }

    private val outbox = MutableStateFlow<List<OutboxItemEntity>>(emptyList())

    override suspend fun insertOutboxItem(item: OutboxItemEntity) {
        outbox.value = outbox.value + item
    }

    override suspend fun getPendingOutboxItems(): List<OutboxItemEntity> =
        outbox.value.filter { it.status == OutboxStatus.PENDING.name }

    override suspend fun getFailedOutboxItems(): List<OutboxItemEntity> =
        outbox.value.filter { it.status == OutboxStatus.FAILED_PERMANENT.name }

    override suspend fun updateOutboxStatus(clientRef: String, status: String, errorMessage: String?) {
        outbox.value = outbox.value.map { item ->
            if (item.clientRef == clientRef) item.copy(status = status, errorMessage = errorMessage) else item
        }
    }
}
