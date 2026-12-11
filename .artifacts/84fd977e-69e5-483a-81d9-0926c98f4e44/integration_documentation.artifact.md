# CivicTax Integration & Architecture Documentation

This document describes the integration between the **CivicTax** Android application and the municipal revenue office's **Muniverse** backend collection system.

## 1. System Overview & Architecture

- **Client Framework**: Kotlin, Jetpack Compose, Material 3, ViewModel, StateFlow, Coroutines.
- **Local Persistence**: Room Database (`CivicTaxDatabase`, `CivicTaxDao`) supporting full offline-first operations.
- **Networking & API**: Retrofit REST client (`MuniverseApiService`) communicating with the Muniverse municipal backend.
- **Authentication**: Bearer token authentication with secure token refresh (`/auth/login`, `/auth/refresh`) and zone-scoped permissions.

---

## 2. Taxpayer Lookup, Obligations & Payment Workflow

1. **Taxpayer Lookup**:
   - Field officers query locally cached registered businesses and taxpayers by name, TIN/account number, phone, or QR code (`QrLookupResult`).
   - Ensures zero latency and uninterrupted operation even in areas with poor cellular coverage.

2. **Simplified Hotel & Lodge Tax Collection**:
   - The application automatically associates hospitality establishments with the **Hotel, Lodge & Guest House Levy** (`HOT-601`) in the background.
   - Officers view assessed balances, enter collected amounts, confirm payment, and issue official Hoima Municipality receipts instantly.

3. **Duplicate Prevention & Idempotency**:
   - Every payment request generates a unique `idempotencyKey` and records an external reference check.
   - The SQLite Room database enforces unique indexes on `idempotencyKey` and `receiptNumber`, completely preventing double submissions and duplicate charges during network retries.

---

## 3. Offline-First Synchronization & Connectivity Resilience

- **Unreliable Connectivity Handling**:
  - When offline or with no network connection, transactions are committed locally with `syncStatus = PaymentSyncStatus.PENDING_SYNC`.
  - Provisional offline receipts are generated and clearly marked with distinct status badges ("Pending Sync" / provisional) so officers never mistake an offline record for a server-confirmed transaction.
- **Server Synchronization**:
  - Once network connectivity is restored, `TaxCollectionRepository.syncPendingPayments` syncs pending records with the Muniverse backend via `/sync/batch`.
  - Successful items are updated to `CONFIRMED` and `syncedAtMillis` is recorded. Failed items are reported with server error codes for audit and resolution.

---

## 4. Security & Role-Based Access Control (RBAC)

- **Server Enforcement**:
  - Rate modifications and administrative role grants are restricted on the server and guarded by `SecurityException` in client repositories.
  - Field revenue officers cannot alter tax fee schedules or grant permissions.
- **Audit Trails**:
  - All payment records include officer ID, badge number, timestamp, and device-level idempotency traces.
- **Secret Protection**:
  - No API keys or backend credentials are hardcoded in client source code. Secrets are injected securely via Gradle plugins and environment files (`.env`).

---

## 5. Required Configuration for Integration

To connect the app to the Muniverse revenue office backend:
1. Configure the API base URL in local properties or environment configuration (`.env`).
2. Provide valid officer credentials or demo badges for field authentication.
3. Ensure server endpoints (`/auth/login`, `/mobile/bootstrap`, `/sync/batch`, `/payments`) match the Muniverse REST API specification.
