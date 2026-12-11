package com.example.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.CivicTaxDatabase
import com.example.data.local.SecureSessionPreferences
import com.example.data.model.OutboxStatus
import com.example.data.remote.ApiClient
import com.example.data.remote.RemoteBankTransfer
import com.example.data.remote.RemoteBusiness
import com.example.data.remote.RemoteInvoice
import com.example.data.remote.RemotePayment
import com.example.data.remote.SyncBatchRequest
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class SyncBatchWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val dao = CivicTaxDatabase.getInstance(appContext).civicTaxDao()
    private val sessionPrefs = SecureSessionPreferences(appContext)
    private val apiService = ApiClient.getApiService(appContext)
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    override suspend fun doWork(): Result {
        val pendingItems = dao.getPendingOutboxItems()
        if (pendingItems.isEmpty()) {
            return Result.success()
        }

        val deviceId = sessionPrefs.getDeviceId() ?: "dev_unpaired"

        val taxpayers = mutableListOf<RemoteBusiness>()
        val invoices = mutableListOf<RemoteInvoice>()
        val payments = mutableListOf<RemotePayment>()
        val bankTransfers = mutableListOf<RemoteBankTransfer>()

        val businessAdapter = moshi.adapter(RemoteBusiness::class.java)
        val invoiceAdapter = moshi.adapter(RemoteInvoice::class.java)
        val paymentAdapter = moshi.adapter(RemotePayment::class.java)
        val transferAdapter = moshi.adapter(RemoteBankTransfer::class.java)

        pendingItems.forEach { item ->
            try {
                when (item.itemType) {
                    "taxpayer" -> businessAdapter.fromJson(item.payloadJson)?.let { taxpayers.add(it) }
                    "invoice" -> invoiceAdapter.fromJson(item.payloadJson)?.let { invoices.add(it) }
                    "payment" -> paymentAdapter.fromJson(item.payloadJson)?.let { payments.add(it) }
                    "bank_transfer" -> transferAdapter.fromJson(item.payloadJson)?.let { bankTransfers.add(it) }
                }
            } catch (_: Exception) {
            }
        }

        val batchRequest = SyncBatchRequest(
            device_id = deviceId,
            taxpayers = taxpayers,
            invoices = invoices,
            payments = payments,
            bank_transfers = bankTransfers
        )

        return try {
            val response = apiService.syncBatch(batchRequest)
            if (response.isSuccessful && response.body() != null) {
                val syncResult = response.body()!!.results
                val allResults = syncResult.taxpayers + syncResult.invoices + syncResult.payments + syncResult.bank_transfers

                allResults.forEach { itemRes ->
                    if (itemRes.ok) {
                        dao.updateOutboxStatus(itemRes.client_ref, OutboxStatus.SYNCED.name, null)
                    } else {
                        val errCode = itemRes.error?.code ?: "UNKNOWN_ERROR"
                        val errMsg = itemRes.error?.message ?: "Sync failed"
                        val isPermanent = errCode in listOf("VALIDATION_ERROR", "PAYMENT_CONFLICT", "INVOICE_NOT_FOUND", "NOT_FOUND")
                        val newStatus = if (isPermanent) OutboxStatus.FAILED_PERMANENT.name else OutboxStatus.PENDING.name
                        dao.updateOutboxStatus(itemRes.client_ref, newStatus, "$errCode: $errMsg")
                    }
                }
                Result.success()
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
