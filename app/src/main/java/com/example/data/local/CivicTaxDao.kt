package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.InvoiceEntity
import com.example.data.model.OutboxItemEntity
import com.example.data.model.PaymentEntity
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CivicTaxDao {

    // Read-only tax schedule for officers (no officer mutation methods exposed)
    @Query("SELECT * FROM tax_types WHERE isActive = 1 AND isOfficerAuthorized = 1 ORDER BY code ASC")
    fun observeAuthorizedTaxTypes(): Flow<List<TaxTypeEntity>>

    @Query("SELECT * FROM tax_types WHERE id = :taxTypeId LIMIT 1")
    suspend fun getTaxTypeById(taxTypeId: String): TaxTypeEntity?

    // Scoped taxpayer queries by officer jurisdiction
    @Query("SELECT * FROM taxpayers WHERE districtZone = :zone ORDER BY name ASC")
    fun observeTaxpayersByZone(zone: String): Flow<List<TaxpayerEntity>>

    @Query("SELECT * FROM taxpayers WHERE id = :taxpayerId AND districtZone = :zone LIMIT 1")
    fun observeTaxpayerByIdInZone(taxpayerId: String, zone: String): Flow<TaxpayerEntity?>

    @Query("SELECT * FROM taxpayers WHERE id = :taxpayerId AND districtZone = :zone LIMIT 1")
    suspend fun getTaxpayerByIdInZone(taxpayerId: String, zone: String): TaxpayerEntity?

    @Query("SELECT * FROM taxpayers WHERE qrCodePayload = :qrPayload LIMIT 1")
    suspend fun findTaxpayerRawByQr(qrPayload: String): TaxpayerEntity?

    @Query("SELECT * FROM taxpayers WHERE accountNumber = :accountNumber LIMIT 1")
    suspend fun findTaxpayerRawByAccount(accountNumber: String): TaxpayerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTaxpayer(taxpayer: TaxpayerEntity)

    // Scoped invoice queries by officer jurisdiction
    @Query("SELECT * FROM invoices WHERE districtZone = :zone ORDER BY issuedAtMillis DESC")
    fun observeInvoicesByZone(zone: String): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE taxpayerId = :taxpayerId AND districtZone = :zone ORDER BY issuedAtMillis DESC")
    fun observeInvoicesForTaxpayer(taxpayerId: String, zone: String): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE id = :invoiceId AND districtZone = :zone LIMIT 1")
    fun observeInvoiceByIdInZone(invoiceId: String, zone: String): Flow<InvoiceEntity?>

    @Query("SELECT * FROM invoices WHERE id = :invoiceId AND districtZone = :zone LIMIT 1")
    suspend fun getInvoiceByIdInZone(invoiceId: String, zone: String): InvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: InvoiceEntity)

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    // Scoped payment / receipt queries by officer jurisdiction
    @Query("SELECT * FROM payments WHERE districtZone = :zone ORDER BY collectedAtMillis DESC")
    fun observePaymentsByZone(zone: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE taxpayerId = :taxpayerId AND districtZone = :zone ORDER BY collectedAtMillis DESC")
    fun observePaymentsForTaxpayer(taxpayerId: String, zone: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE id = :paymentId AND districtZone = :zone LIMIT 1")
    fun observePaymentByIdInZone(paymentId: String, zone: String): Flow<PaymentEntity?>

    @Query("SELECT * FROM payments WHERE invoiceId = :invoiceId ORDER BY collectedAtMillis DESC")
    suspend fun getPaymentsForInvoice(invoiceId: String): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findPaymentByIdempotencyKey(idempotencyKey: String): PaymentEntity?

    @Query("SELECT COUNT(*) FROM payments WHERE districtZone = :zone AND syncStatus = 'PENDING_SYNC'")
    fun observePendingSyncCount(zone: String): Flow<Int>

    @Query(
        "SELECT * FROM invoices WHERE taxpayerId = :taxpayerId AND districtZone = :zone " +
            "AND status != 'PAID' ORDER BY dueDateMillis ASC"
    )
    suspend fun getOpenInvoicesForTaxpayer(taxpayerId: String, zone: String): List<InvoiceEntity>

    @Query("SELECT * FROM payments WHERE taxpayerId = :taxpayerId AND districtZone = :zone ORDER BY collectedAtMillis DESC")
    suspend fun getPaymentsForTaxpayerSync(taxpayerId: String, zone: String): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentEntity)

    @Query(
        "UPDATE payments SET syncStatus = 'CONFIRMED', syncedAtMillis = :syncedAtMillis " +
            "WHERE districtZone = :zone AND syncStatus = 'PENDING_SYNC'"
    )
    suspend fun markPendingPaymentsSynced(zone: String, syncedAtMillis: Long): Int

    @Transaction
    suspend fun insertPaymentAndUpdateInvoice(
        payment: PaymentEntity,
        updatedInvoice: InvoiceEntity
    ) {
        insertPayment(payment)
        updateInvoice(updatedInvoice)
    }

    @Transaction
    suspend fun applyDirectPaymentAndSyncInvoices(
        newInvoice: InvoiceEntity?,
        updatedInvoices: List<InvoiceEntity>,
        payments: List<PaymentEntity>
    ) {
        if (newInvoice != null) {
            insertInvoice(newInvoice)
        }
        updatedInvoices.forEach { updateInvoice(it) }
        payments.forEach { insertPayment(it) }
    }

    // Collection Handover queries & atomic close-out
    @Query("SELECT * FROM collection_handovers WHERE districtZone = :zone ORDER BY handedOverAtMillis DESC")
    fun observeHandoversByZone(zone: String): Flow<List<CollectionHandoverEntity>>

    @Query("SELECT * FROM collection_handovers WHERE id = :handoverId AND districtZone = :zone LIMIT 1")
    fun observeHandoverByIdInZone(handoverId: String, zone: String): Flow<CollectionHandoverEntity?>

    @Query("SELECT * FROM collection_handovers WHERE idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findHandoverByIdempotencyKey(idempotencyKey: String): CollectionHandoverEntity?

    @Query(
        "SELECT * FROM payments WHERE officerId = :officerId AND districtZone = :zone " +
            "AND handoverId IS NULL ORDER BY collectedAtMillis DESC"
    )
    suspend fun getUnsettledPaymentsForOfficerInZone(officerId: String, zone: String): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHandover(handover: CollectionHandoverEntity)

    @Query("UPDATE payments SET handoverId = :handoverId WHERE id IN (:paymentIds)")
    suspend fun markPaymentsHandedOver(paymentIds: List<String>, handoverId: String)

    @Query("UPDATE collection_handovers SET syncStatus = 'CONFIRMED' WHERE districtZone = :zone AND syncStatus = 'PENDING_SYNC'")
    suspend fun markPendingHandoversSynced(zone: String): Int

    @Transaction
    suspend fun submitCollectionHandover(
        handover: CollectionHandoverEntity,
        paymentIds: List<String>
    ) {
        insertHandover(handover)
        if (paymentIds.isNotEmpty()) {
            markPaymentsHandedOver(paymentIds, handover.id)
        }
    }

    // Internal seed helpers (called only during Room database creation)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedTaxTypes(items: List<TaxTypeEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedTaxpayers(items: List<TaxpayerEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedInvoices(items: List<InvoiceEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedPayments(items: List<PaymentEntity>)

    // Sync Outbox queries
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOutboxItem(item: OutboxItemEntity)

    @Query("SELECT * FROM sync_outbox WHERE status = 'PENDING' ORDER BY createdAtMillis ASC")
    suspend fun getPendingOutboxItems(): List<OutboxItemEntity>

    @Query("SELECT * FROM sync_outbox WHERE status = 'FAILED_PERMANENT' ORDER BY createdAtMillis DESC")
    suspend fun getFailedOutboxItems(): List<OutboxItemEntity>

    @Query("UPDATE sync_outbox SET status = :status, errorMessage = :errorMessage WHERE clientRef = :clientRef")
    suspend fun updateOutboxStatus(clientRef: String, status: String, errorMessage: String? = null)
}
