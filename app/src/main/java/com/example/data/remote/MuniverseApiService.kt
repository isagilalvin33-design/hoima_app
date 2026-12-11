package com.example.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

// --- Error Handling ---
sealed class ApiError(val code: String, override val message: String) : Exception(message) {
    class SystemLocked(message: String) : ApiError("SYSTEM_LOCKED", message)
    class SessionRevoked(message: String) : ApiError("SESSION_REVOKED", message)
    class DeviceLocked(message: String) : ApiError("DEVICE_LOCKED", message)
    class DeviceNotApproved(message: String) : ApiError("DEVICE_NOT_APPROVED", message)
    class DeviceAssignmentMismatch(message: String) : ApiError("DEVICE_ASSIGNMENT_MISMATCH", message)
    class HandoverOverdue(message: String) : ApiError("HANDOVER_OVERDUE", message)
    class InvoiceNotFound(message: String) : ApiError("INVOICE_NOT_FOUND", message)
    class PaymentConflict(message: String) : ApiError("PAYMENT_CONFLICT", message)
    class RateLimited(message: String) : ApiError("RATE_LIMITED", message)
    class ValidationError(message: String) : ApiError("VALIDATION_ERROR", message)
    class Unauthenticated(message: String) : ApiError("UNAUTHENTICATED", message)
    class Unauthorized(message: String) : ApiError("UNAUTHORIZED", message)
    class NotFound(message: String) : ApiError("NOT_FOUND", message)
    class InternalError(message: String) : ApiError("INTERNAL_ERROR", message)
    class Unknown(code: String, message: String) : ApiError(code, message)

    companion object {
        fun fromCode(code: String, message: String): ApiError {
            return when (code) {
                "SYSTEM_LOCKED" -> SystemLocked(message)
                "SESSION_REVOKED" -> SessionRevoked(message)
                "DEVICE_LOCKED" -> DeviceLocked(message)
                "DEVICE_NOT_APPROVED" -> DeviceNotApproved(message)
                "DEVICE_ASSIGNMENT_MISMATCH" -> DeviceAssignmentMismatch(message)
                "HANDOVER_OVERDUE" -> HandoverOverdue(message)
                "INVOICE_NOT_FOUND" -> InvoiceNotFound(message)
                "PAYMENT_CONFLICT" -> PaymentConflict(message)
                "RATE_LIMITED" -> RateLimited(message)
                "VALIDATION_ERROR" -> ValidationError(message)
                "UNAUTHENTICATED" -> Unauthenticated(message)
                "UNAUTHORIZED" -> Unauthorized(message)
                "NOT_FOUND" -> NotFound(message)
                "INTERNAL_ERROR" -> InternalError(message)
                else -> Unknown(code, message)
            }
        }
    }
}

data class ErrorEnvelope(val error: ErrorDetail?)
data class ErrorDetail(val code: String, val message: String, val correlation_id: String?)

// --- Auth DTOs ---
data class LoginRequest(val identifier: String, val password: String)
data class LoginResponse(
    val access_token: String,
    val refresh_token: String,
    val expires_at: Long,
    val token_type: String,
    val user: RemoteUser?,
    val officer: RemoteOfficerProfile?,
    val system_access: SystemAccessResponse?
)
data class RemoteUser(
    val id: String,
    val email: String,
    val username: String,
    val full_name: String,
    val roles: List<String>
)

data class RefreshRequest(val refresh_token: String)
data class RefreshResponse(
    val access_token: String,
    val refresh_token: String
)

data class SystemAccessResponse(
    val allowed: Boolean,
    val locked: Boolean,
    val session_revoked: Boolean,
    val version: String?,
    val can_manage: Boolean?,
    val message: String?
)

data class RemoteOfficerProfile(
    val id: String,
    val employee_id: String,
    val full_name: String,
    val division: String,
    val collection_area: String,
    val status: String,
    val handover_deadline: String?
)

// --- Bootstrap DTOs ---
data class BootstrapResponse(
    val system_access: SystemAccessResponse?,
    val roles: List<String>,
    val officer: RemoteOfficerProfile?,
    val device: RemoteDevice?,
    val businesses: List<RemoteBusiness>,
    val invoices: List<RemoteInvoice>,
    val payments: List<RemotePayment>
)

data class RemoteDevice(
    val id: String,
    val status: String,
    val device_type: String
)

// --- Device Pairing DTOs ---
data class PairRequestPayload(
    val device_type: String,
    val imei: String,
    val model: String,
    val manufacturer: String,
    val android_version: String
)
data class PairRequestResponse(
    val id: String,
    val code: String,
    val status: String,
    val expires_at: String
)
data class PairStatusResponse(
    val id: String,
    val code: String,
    val status: String,
    val device_id: String?
)

// --- Heartbeat DTOs ---
data class HeartbeatPayload(
    val device_id: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val location_time: String,
    val battery_level: Int,
    val network_strength: String,
    val app_version: String,
    val sync_status: String
)
data class HeartbeatResponse(val status: String, val timestamp: String)

// --- Business / Taxpayer DTOs ---
data class RemoteBusiness(
    val client_ref: String?,
    val id: String?,
    val business_name: String,
    val owner_name: String,
    val tin: String,
    val phone: String,
    val email: String,
    val physical_address: String,
    val division: String,
    val category: String,
    val gps_lat: Double?,
    val gps_lng: Double?
)

// --- Invoice DTOs ---
data class RemoteInvoice(
    val client_ref: String?,
    val id: String?,
    val business_id: String,
    val tax_type: String,
    val base_amount: Long,
    val penalty: Long,
    val discount: Long,
    val due_date: String,
    val financial_year: String,
    val assessment_number: String,
    val notes: String?,
    val device_id: String,
    val idempotency_key: String
)

// --- Payment DTOs ---
data class RemotePayment(
    val client_ref: String?,
    val id: String?,
    val invoice_id: String,
    val business_id: String,
    val device_id: String,
    val amount: Long,
    val payment_method: String,
    val reference_number: String?,
    val receipt_number: String,
    val gps_lat: Double?,
    val gps_lng: Double?,
    val paid_at: String,
    val idempotency_key: String
)

// --- Bank Transfer DTOs ---
data class RemoteBankTransfer(
    val client_ref: String?,
    val id: String?,
    val invoice_id: String,
    val business_id: String,
    val bank_name: String,
    val bank_code: String,
    val account_name: String,
    val account_number: String,
    val transaction_reference: String,
    val amount: Long,
    val proof_document_url: String?,
    val notes: String?
)

// --- Sync Batch DTOs ---
data class SyncBatchRequest(
    val device_id: String,
    val taxpayers: List<RemoteBusiness>,
    val invoices: List<RemoteInvoice>,
    val payments: List<RemotePayment>,
    val bank_transfers: List<RemoteBankTransfer>
)

data class SyncBatchResponse(
    val synced_at: String,
    val system_access: SystemAccessResponse?,
    val device: RemoteDevice?,
    val results: SyncResults
)

data class SyncResults(
    val taxpayers: List<SyncItemResult>,
    val invoices: List<SyncItemResult>,
    val payments: List<SyncItemResult>,
    val bank_transfers: List<SyncItemResult>
)

data class SyncItemResult(
    val client_ref: String,
    val ok: Boolean,
    val id: String?,
    val error: ErrorDetail?
)

data class VerifyResponse(
    val kind: String,
    val valid: Boolean,
    val details: Map<String, Any>?
)

// --- ApiService Interface ---
interface MuniverseApiService {
    @GET("health")
    suspend fun health(): Response<Map<String, Any>>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): Response<RefreshResponse>

    @POST("auth/logout")
    suspend fun logout(): Response<Unit>

    @GET("system/access")
    suspend fun checkSystemAccess(): Response<SystemAccessResponse>

    @GET("mobile/bootstrap")
    suspend fun bootstrap(@Query("device_id") deviceId: String?): Response<BootstrapResponse>

    @POST("devices/pair/request")
    suspend fun requestPairing(@Body request: PairRequestPayload): Response<PairRequestResponse>

    @GET("devices/pair/status")
    suspend fun checkPairingStatus(@Query("code") code: String): Response<PairStatusResponse>

    @POST("devices/heartbeat")
    suspend fun sendHeartbeat(@Body heartbeat: HeartbeatPayload): Response<HeartbeatResponse>

    @GET("businesses")
    suspend fun getBusinesses(): Response<List<RemoteBusiness>>

    @POST("businesses")
    suspend fun registerBusiness(@Body business: RemoteBusiness): Response<RemoteBusiness>

    @GET("invoices")
    suspend fun getInvoices(): Response<List<RemoteInvoice>>

    @POST("invoices")
    suspend fun createInvoice(@Body invoice: RemoteInvoice): Response<RemoteInvoice>

    @GET("payments")
    suspend fun getPayments(): Response<List<RemotePayment>>

    @POST("payments")
    suspend fun recordPayment(@Body payment: RemotePayment): Response<RemotePayment>

    @POST("bank-transfers")
    suspend fun recordBankTransfer(@Body transfer: RemoteBankTransfer): Response<RemoteBankTransfer>

    @POST("sync/batch")
    suspend fun syncBatch(@Body request: SyncBatchRequest): Response<SyncBatchResponse>

    @GET("verify")
    suspend fun verifyToken(@Query("kind") kind: String, @Query("token") token: String): Response<VerifyResponse>
}
