package com.example.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

data class LoginRequest(val usernameOrEmail: String, val pinOrPassword: String)
data class LoginResponse(
    val accessToken: String,
    val refreshToken: String,
    val officerId: String,
    val expiresIn: Long
)
data class RefreshRequest(val refreshToken: String)
data class RefreshResponse(
    val accessToken: String,
    val refreshToken: String
)

data class SystemAccessResponse(
    val allowed: Boolean,
    val systemLocked: Boolean,
    val sessionRevoked: Boolean,
    val message: String?
)

data class BootstrapResponse(
    val officer: RemoteOfficerProfile?,
    val businesses: List<RemoteBusiness>,
    val taxTypes: List<RemoteTaxType>,
    val invoices: List<RemoteInvoice>,
    val payments: List<RemotePayment>
)

data class RemoteOfficerProfile(
    val id: String,
    val fullName: String,
    val badgeNumber: String,
    val email: String,
    val assignedZone: String,
    val roleTitle: String
)

data class RemoteBusiness(
    val id: String,
    val accountNumber: String,
    val name: String,
    val businessOrProperty: String,
    val phone: String,
    val email: String,
    val address: String,
    val districtZone: String,
    val qrCodePayload: String
)

data class RemoteTaxType(
    val id: String,
    val code: String,
    val name: String,
    val description: String,
    val rateBasis: String,
    val ratePercent: Double,
    val flatFeeCents: Long,
    val adminFeeCents: Long,
    val isActive: Boolean,
    val isOfficerAuthorized: Boolean
)

data class RemoteInvoice(
    val id: String,
    val taxpayerId: String,
    val taxTypeId: String,
    val invoiceNumber: String,
    val assessmentBaseCents: Long,
    val calculatedTaxCents: Long,
    val adminFeeCents: Long,
    val totalAmountCents: Long,
    val paidCents: Long,
    val remainingCents: Long,
    val status: String,
    val dueDateMillis: Long,
    val districtZone: String
)

data class RemotePayment(
    val id: String,
    val taxpayerId: String,
    val invoiceId: String,
    val receiptNumber: String,
    val amountCents: Long,
    val method: String,
    val externalReference: String?,
    val idempotencyKey: String,
    val syncStatus: String,
    val collectedAtMillis: Long,
    val verificationData: String?,
    val officerId: String,
    val districtZone: String
)

data class SyncBatchRequest(
    val payments: List<RemotePayment>,
    val businesses: List<RemoteBusiness>,
    val invoices: List<RemoteInvoice>
)

data class SyncBatchResponse(
    val successCount: Int,
    val failedItems: List<SyncFailureItem>
)

data class SyncFailureItem(
    val clientReferenceId: String,
    val errorCode: String,
    val errorMessage: String
)

interface MuniverseApiService {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): Response<RefreshResponse>

    @POST("auth/logout")
    suspend fun logout(): Response<Unit>

    @GET("system/access")
    suspend fun checkSystemAccess(): Response<SystemAccessResponse>

    @GET("mobile/bootstrap")
    suspend fun bootstrap(): Response<BootstrapResponse>

    @GET("businesses")
    suspend fun getBusinesses(@Query("zone") zone: String?): Response<List<RemoteBusiness>>

    @POST("businesses")
    suspend fun registerBusiness(@Body business: RemoteBusiness): Response<RemoteBusiness>

    @GET("invoices")
    suspend fun getInvoices(@Query("zone") zone: String?): Response<List<RemoteInvoice>>

    @POST("invoices")
    suspend fun createInvoice(@Body invoice: RemoteInvoice): Response<RemoteInvoice>

    @GET("payments")
    suspend fun getPayments(@Query("zone") zone: String?): Response<List<RemotePayment>>

    @POST("payments")
    suspend fun recordPayment(@Body payment: RemotePayment): Response<RemotePayment>

    @POST("sync/batch")
    suspend fun syncBatch(@Body request: SyncBatchRequest): Response<SyncBatchResponse>
}
