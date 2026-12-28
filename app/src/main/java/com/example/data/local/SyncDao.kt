package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.model.InvoiceEntity
import com.example.data.model.PaymentEntity
import com.example.data.model.TaxpayerEntity

/** Local ids start with tp_ / inv_ until the server assigns its own. */
@Dao
interface SyncDao {
    @Query("SELECT * FROM taxpayers WHERE id LIKE 'tp%'")
    suspend fun unsentTaxpayers(): List<TaxpayerEntity>

    @Query("SELECT * FROM invoices WHERE id LIKE 'inv%' AND issuedByOfficerId = :officerId")
    suspend fun unsentInvoices(officerId: String): List<InvoiceEntity>

    @Query("SELECT * FROM payments WHERE syncStatus = 'PENDING_SYNC' AND officerId = :officerId ORDER BY collectedAtMillis")
    suspend fun unsentPayments(officerId: String): List<PaymentEntity>

    @Query("SELECT * FROM taxpayers WHERE id = :id")
    suspend fun taxpayer(id: String): TaxpayerEntity?

    @Query("UPDATE taxpayers SET id = :newId WHERE id = :oldId")
    suspend fun renameTaxpayer(oldId: String, newId: String)

    @Query("UPDATE invoices SET taxpayerId = :newId WHERE taxpayerId = :oldId")
    suspend fun moveInvoices(oldId: String, newId: String)

    @Query("UPDATE payments SET taxpayerId = :newId WHERE taxpayerId = :oldId")
    suspend fun movePayments(oldId: String, newId: String)

    @Query("UPDATE invoices SET id = :newId, invoiceNumber = :number WHERE id = :oldId")
    suspend fun renameInvoice(oldId: String, newId: String, number: String)

    @Query("UPDATE payments SET invoiceId = :newId, invoiceNumber = :number WHERE invoiceId = :oldId")
    suspend fun relinkPayments(oldId: String, newId: String, number: String)

    @Query("UPDATE payments SET syncStatus = 'CONFIRMED', syncedAtMillis = :at, receiptNumber = :receipt WHERE id = :id")
    suspend fun confirmPayment(id: String, receipt: String, at: Long)

    @Query("SELECT * FROM invoices WHERE id = :id")
    suspend fun invoice(id: String): InvoiceEntity?

    @Query("SELECT COUNT(*) FROM payments WHERE id = :id OR receiptNumber = :receipt")
    suspend fun countPayment(id: String, receipt: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPayment(item: PaymentEntity)

    @Query("DELETE FROM invoices WHERE id = :id")
    suspend fun deleteInvoice(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTaxpayer(item: TaxpayerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveInvoice(item: InvoiceEntity)

    @Transaction
    suspend fun adoptTaxpayerId(oldId: String, newId: String) {
        // The server may match an existing taxpayer that is already on this phone.
        renameTaxpayer(oldId, newId)
        moveInvoices(oldId, newId)
        movePayments(oldId, newId)
    }

    @Transaction
    suspend fun adoptInvoiceId(oldId: String, newId: String, number: String) {
        renameInvoice(oldId, newId, number)
        relinkPayments(oldId, newId, number)
    }
}
