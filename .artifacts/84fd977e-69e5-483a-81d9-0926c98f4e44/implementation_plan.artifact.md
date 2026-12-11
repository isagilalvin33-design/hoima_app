# Implementation Plan - Backend Alignment & Integration (Hoima City Council Backend)

This plan outlines the implementation to fully connect CivicTax to the live Muniverse backend (`https://hoima-system.vercel.app/api/v1`), covering networking, secure session storage, device pairing, offline outbox synchronization, GPS heartbeat, and mandatory system-lock handling.

## User Review Required

> [!IMPORTANT]
> - **Base URL**: Configured via `BuildConfig.BASE_URL` per build type (debug test URL vs release production URL).
> - **Secure Storage**: Tokens stored using `EncryptedSharedPreferences`.
> - **System Lock**: Mandatory real-time polling of `GET /system/access` every 5 seconds and on app resume/collection actions, locking down the app when `locked == true` or `session_revoked == true`.

## Proposed Changes

### 1. Build & Dependencies (`app/build.gradle.kts`, `libs.versions.toml`)
- Add `androidx.security:security-crypto` for EncryptedSharedPreferences.
- Add `androidx.work:work-runtime-ktx` for offline WorkManager sync outbox.
- Configure `buildConfigField("String", "BASE_URL", ...)` for debug and release build types.

### 2. Networking & Error Handling (`com.example.data.remote`)
- Update `MuniverseApiService.kt` to match exact backend endpoints (`/health`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/system/access`, `/mobile/bootstrap`, `/devices/pair/request`, `/devices/pair/status`, `/devices/heartbeat`, `/businesses`, `/invoices`, `/payments`, `/bank-transfers`, `/sync/batch`, `/verify`).
- Implement OkHttp `AuthInterceptor` (attaching Bearer token) and `TokenAuthenticator` (handling 401 refresh once).
- Implement structured `ApiError` sealed class parsing backend error codes (`SYSTEM_LOCKED`, `SESSION_REVOKED`, etc.).
- Ensure logging is debug-only and never logs sensitive tokens, passwords, or payment bodies.

### 3. Secure Session & Device Pairing (`com.example.data.local` & `ui`)
- Implement `SecureSessionPreferences` using `EncryptedSharedPreferences`.
- Implement device pairing flow (Request code -> display 6-digit code -> poll status -> store `device_id`).

### 4. Offline-First Outbox & Sync (`com.example.data` & WorkManager)
- Create Room outbox entities and DAO methods supporting `client_ref` (UUID) and `idempotency_key` (UUID) reused on retries.
- Implement WorkManager worker for `POST /sync/batch`.

### 5. GPS Heartbeat & System Lock (`com.example.service` / `ui`)
- Implement background/foreground heartbeat worker sending GPS coordinates, battery, network, app version, and sync status every 60s (`POST /devices/heartbeat`).
- Implement system lock check (`GET /system/access`) every 5 seconds and before critical actions, displaying the mandatory license expiry / session ended lock screen when locked or revoked.

### 6. Verification & Tests
- Write unit tests for money handling (`Long` UGX), idempotency key reuse, error-code mapping, and lock handling.
