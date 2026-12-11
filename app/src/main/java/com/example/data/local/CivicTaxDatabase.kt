package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.InvoiceEntity
import com.example.data.model.OutboxItemEntity
import com.example.data.model.PaymentEntity
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

@Database(
    entities = [
        TaxTypeEntity::class,
        TaxpayerEntity::class,
        InvoiceEntity::class,
        PaymentEntity::class,
        CollectionHandoverEntity::class,
        OutboxItemEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class CivicTaxDatabase : RoomDatabase() {
    abstract fun civicTaxDao(): CivicTaxDao

    companion object {
        @Volatile
        private var INSTANCE: CivicTaxDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE payments ADD COLUMN handoverId TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payments_handoverId ON payments(handoverId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS collection_handovers (
                        id TEXT NOT NULL PRIMARY KEY,
                        handoverNumber TEXT NOT NULL,
                        idempotencyKey TEXT NOT NULL,
                        districtZone TEXT NOT NULL,
                        officerId TEXT NOT NULL,
                        officerName TEXT NOT NULL,
                        officerBadge TEXT NOT NULL,
                        receiverName TEXT NOT NULL,
                        receiverRole TEXT NOT NULL,
                        depositReference TEXT NOT NULL,
                        cashTotalCents INTEGER NOT NULL,
                        checkTotalCents INTEGER NOT NULL,
                        bankTransferTotalCents INTEGER NOT NULL,
                        posTotalCents INTEGER NOT NULL,
                        expectedTotalCents INTEGER NOT NULL,
                        declaredCashCents INTEGER NOT NULL,
                        declaredTotalCents INTEGER NOT NULL,
                        varianceCents INTEGER NOT NULL,
                        paymentCount INTEGER NOT NULL,
                        pendingSyncCount INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        handedOverAtMillis INTEGER NOT NULL,
                        notes TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_collection_handovers_handoverNumber ON collection_handovers(handoverNumber)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_collection_handovers_idempotencyKey ON collection_handovers(idempotencyKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_collection_handovers_districtZone ON collection_handovers(districtZone)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sync_outbox` (" +
                        "`clientRef` TEXT NOT NULL, " +
                        "`itemType` TEXT NOT NULL, " +
                        "`payloadJson` TEXT NOT NULL, " +
                        "`idempotencyKey` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`errorMessage` TEXT, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`clientRef`))"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_outbox_idempotencyKey` ON `sync_outbox` (`idempotencyKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_status` ON `sync_outbox` (`status`)")
            }
        }

        fun getInstance(context: Context): CivicTaxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): CivicTaxDatabase {
            lateinit var db: CivicTaxDatabase
            db = Room.databaseBuilder(
                context,
                CivicTaxDatabase::class.java,
                "civictax_field.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(object : Callback() {
                    override fun onCreate(supportDb: SupportSQLiteDatabase) {
                        super.onCreate(supportDb)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            seedInitialData(db.civicTaxDao())
                        }
                    }
                })
                .build()
            return db
        }

        suspend fun seedInitialData(dao: CivicTaxDao) {
            val now = System.currentTimeMillis()
            val dayMs = 86_400_000L
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 8)
                set(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val taxTypes = listOf(
                TaxTypeEntity(
                    id = "tax_bop",
                    code = "BOP-101",
                    name = "Business Operating Permit",
                    description = "Annual municipal commercial license and premises clearance.",
                    rateBasis = "FLAT",
                    ratePercent = 0.0,
                    flatFeeCents = 12_000L,
                    adminFeeCents = 500L,
                    isOfficerAuthorized = true
                ),
                TaxTypeEntity(
                    id = "tax_mkt",
                    code = "MKT-204",
                    name = "Market Stall Assessment",
                    description = "Monthly vending bay & central market utilities fee.",
                    rateBasis = "FLAT",
                    ratePercent = 0.0,
                    flatFeeCents = 4_500L,
                    adminFeeCents = 0L,
                    isOfficerAuthorized = true
                ),
                TaxTypeEntity(
                    id = "tax_com",
                    code = "COM-301",
                    name = "Commercial Turnover Levy",
                    description = "Percentage levy on declared quarterly gross commercial receipts.",
                    rateBasis = "PERCENTAGE",
                    ratePercent = 4.5,
                    flatFeeCents = 0L,
                    adminFeeCents = 250L,
                    isOfficerAuthorized = true
                ),
                TaxTypeEntity(
                    id = "tax_sgn",
                    code = "SGN-402",
                    name = "Signage & Display Fee",
                    description = "Exterior storefront fascia & street-facing display permit.",
                    rateBasis = "FLAT",
                    ratePercent = 0.0,
                    flatFeeCents = 8_000L,
                    adminFeeCents = 0L,
                    isOfficerAuthorized = true
                ),
                TaxTypeEntity(
                    id = "tax_env",
                    code = "ENV-505",
                    name = "Sanitation & Trade Waste Levy",
                    description = "Percentage assessment based on commercial waste service tier.",
                    rateBasis = "PERCENTAGE",
                    ratePercent = 2.0,
                    flatFeeCents = 0L,
                    adminFeeCents = 150L,
                    isOfficerAuthorized = true
                ),
                TaxTypeEntity(
                    id = "tax_hot",
                    code = "HOT-601",
                    name = "Hotel, Lodge & Guest House Levy",
                    description = "Municipal tax assessment for hospitality establishments, hotels, lodges, and guest houses in Hoima.",
                    rateBasis = "FLAT",
                    ratePercent = 0.0,
                    flatFeeCents = 25_000L,
                    adminFeeCents = 1_000L,
                    isOfficerAuthorized = true
                )
            )

            val taxpayers = listOf(
                TaxpayerEntity(
                    id = "tp_101",
                    accountNumber = "TIN-401-8821",
                    name = "Amara Okafor",
                    businessOrProperty = "Okafor Fresh Produce & Dry Goods",
                    phone = "+1 (555) 234-8910",
                    email = "amara@okaforgoods.example",
                    address = "Stall 14B, Central Market Hall, District 4",
                    districtZone = "District 4 — Central Market",
                    qrCodePayload = "CIVICTAX:TP:TIN-401-8821",
                    createdAtMillis = now - 45 * dayMs
                ),
                TaxpayerEntity(
                    id = "tp_102",
                    accountNumber = "TIN-401-9045",
                    name = "Nadia Haddad",
                    businessOrProperty = "Haddad Corner Pharmacy",
                    phone = "+1 (555) 391-4420",
                    email = "nadia@haddadrx.example",
                    address = "118 Civic Plaza West, District 4",
                    districtZone = "District 4 — Central Market",
                    qrCodePayload = "CIVICTAX:TP:TIN-401-9045",
                    createdAtMillis = now - 60 * dayMs
                ),
                TaxpayerEntity(
                    id = "tp_103",
                    accountNumber = "TIN-402-1190",
                    name = "David Chen",
                    businessOrProperty = "Pacific Hardware & Supplies",
                    phone = "+1 (555) 608-7731",
                    email = "d.chen@pacifichardware.example",
                    address = "44 Elm Arcade, District 4",
                    districtZone = "District 4 — Central Market",
                    qrCodePayload = "CIVICTAX:TP:TIN-402-1190",
                    createdAtMillis = now - 30 * dayMs
                ),
                TaxpayerEntity(
                    id = "tp_104",
                    accountNumber = "TIN-404-5532",
                    name = "Sofia Morales",
                    businessOrProperty = "Morales Artisan Bakery",
                    phone = "+1 (555) 742-1904",
                    email = "sofia@moralesbakery.example",
                    address = "72 Market Row North, District 4",
                    districtZone = "District 4 — Central Market",
                    qrCodePayload = "CIVICTAX:TP:TIN-404-5532",
                    createdAtMillis = now - 25 * dayMs
                ),
                TaxpayerEntity(
                    id = "tp_201",
                    accountNumber = "TIN-701-3310",
                    name = "Henrik Lindqvist",
                    businessOrProperty = "Harbor Cold Storage Logistics",
                    phone = "+1 (555) 812-6619",
                    email = "henrik@harborcold.example",
                    address = "Pier 9 Warehouse B, District 7",
                    districtZone = "District 7 — Harbor Commercial",
                    qrCodePayload = "CIVICTAX:TP:TIN-701-3310",
                    createdAtMillis = now - 50 * dayMs
                ),
                TaxpayerEntity(
                    id = "tp_202",
                    accountNumber = "TIN-702-4488",
                    name = "Priya Nair",
                    businessOrProperty = "Bayfront Marine Chandlery",
                    phone = "+1 (555) 904-1128",
                    email = "priya@bayfrontmarine.example",
                    address = "19 Dockside Boulevard, District 7",
                    districtZone = "District 7 — Harbor Commercial",
                    qrCodePayload = "CIVICTAX:TP:TIN-702-4488",
                    createdAtMillis = now - 40 * dayMs
                ),
                // Restricted out-of-scope zone to verify permission isolation
                TaxpayerEntity(
                    id = "tp_901",
                    accountNumber = "TIN-909-0012",
                    name = "Kestrel Heavy Fabrication",
                    businessOrProperty = "Kestrel Industrial Foundry",
                    phone = "+1 (555) 999-0100",
                    email = "accounts@kestrel.example",
                    address = "Lot 88 South Industrial Park, District 9",
                    districtZone = "District 9 — South Industrial",
                    qrCodePayload = "CIVICTAX:TP:TIN-909-0012",
                    createdAtMillis = now - 90 * dayMs
                )
            )

            val invoices = listOf(
                InvoiceEntity(
                    id = "inv_1001",
                    invoiceNumber = "INV-2026-0412",
                    taxpayerId = "tp_101",
                    taxpayerName = "Amara Okafor",
                    taxpayerAccountNumber = "TIN-401-8821",
                    districtZone = "District 4 — Central Market",
                    taxTypeId = "tax_mkt",
                    taxTypeCode = "MKT-204",
                    taxTypeName = "Market Stall Assessment",
                    baseAmountCents = 4_500L,
                    calculatedTaxCents = 4_500L,
                    adminFeeCents = 0L,
                    totalAmountCents = 4_500L,
                    paidAmountCents = 0L,
                    status = "OVERDUE",
                    dueDateMillis = now - 3 * dayMs,
                    issuedAtMillis = now - 17 * dayMs,
                    issuedByOfficerId = "off_vance",
                    issuedByOfficerName = "Elena Vance",
                    notes = "Q4 Stall 14B assessment"
                ),
                InvoiceEntity(
                    id = "inv_1002",
                    invoiceNumber = "INV-2026-0438",
                    taxpayerId = "tp_102",
                    taxpayerName = "Nadia Haddad",
                    taxpayerAccountNumber = "TIN-401-9045",
                    districtZone = "District 4 — Central Market",
                    taxTypeId = "tax_com",
                    taxTypeCode = "COM-301",
                    taxTypeName = "Commercial Turnover Levy",
                    baseAmountCents = 600_000L,
                    calculatedTaxCents = 27_000L,
                    adminFeeCents = 250L,
                    totalAmountCents = 27_250L,
                    paidAmountCents = 15_000L,
                    status = "PARTIAL",
                    dueDateMillis = now + 7 * dayMs,
                    issuedAtMillis = now - 10 * dayMs,
                    issuedByOfficerId = "off_vance",
                    issuedByOfficerName = "Elena Vance",
                    notes = "Partial installment received; balance due next week"
                ),
                InvoiceEntity(
                    id = "inv_1003",
                    invoiceNumber = "INV-2026-0451",
                    taxpayerId = "tp_103",
                    taxpayerName = "David Chen",
                    taxpayerAccountNumber = "TIN-402-1190",
                    districtZone = "District 4 — Central Market",
                    taxTypeId = "tax_bop",
                    taxTypeCode = "BOP-101",
                    taxTypeName = "Business Operating Permit",
                    baseAmountCents = 12_000L,
                    calculatedTaxCents = 12_000L,
                    adminFeeCents = 500L,
                    totalAmountCents = 12_500L,
                    paidAmountCents = 0L,
                    status = "UNPAID",
                    dueDateMillis = now + 12 * dayMs,
                    issuedAtMillis = now - 2 * dayMs,
                    issuedByOfficerId = "off_vance",
                    issuedByOfficerName = "Elena Vance",
                    notes = "Annual operating renewal"
                ),
                InvoiceEntity(
                    id = "inv_1004",
                    invoiceNumber = "INV-2026-0459",
                    taxpayerId = "tp_104",
                    taxpayerName = "Sofia Morales",
                    taxpayerAccountNumber = "TIN-404-5532",
                    districtZone = "District 4 — Central Market",
                    taxTypeId = "tax_sgn",
                    taxTypeCode = "SGN-402",
                    taxTypeName = "Signage & Display Fee",
                    baseAmountCents = 8_000L,
                    calculatedTaxCents = 8_000L,
                    adminFeeCents = 0L,
                    totalAmountCents = 8_000L,
                    paidAmountCents = 8_000L,
                    status = "PAID",
                    dueDateMillis = now + 5 * dayMs,
                    issuedAtMillis = now - 4 * dayMs,
                    issuedByOfficerId = "off_vance",
                    issuedByOfficerName = "Elena Vance",
                    notes = "Paid in full during morning inspection"
                ),
                InvoiceEntity(
                    id = "inv_2001",
                    invoiceNumber = "INV-2026-0701",
                    taxpayerId = "tp_201",
                    taxpayerName = "Henrik Lindqvist",
                    taxpayerAccountNumber = "TIN-701-3310",
                    districtZone = "District 7 — Harbor Commercial",
                    taxTypeId = "tax_com",
                    taxTypeCode = "COM-301",
                    taxTypeName = "Commercial Turnover Levy",
                    baseAmountCents = 1_200_000L,
                    calculatedTaxCents = 54_000L,
                    adminFeeCents = 250L,
                    totalAmountCents = 54_250L,
                    paidAmountCents = 0L,
                    status = "UNPAID",
                    dueDateMillis = now + 10 * dayMs,
                    issuedAtMillis = now - 3 * dayMs,
                    issuedByOfficerId = "off_cole",
                    issuedByOfficerName = "Marcus Cole",
                    notes = "Quarterly cold storage turnover filing"
                ),
                InvoiceEntity(
                    id = "inv_2002",
                    invoiceNumber = "INV-2026-0708",
                    taxpayerId = "tp_202",
                    taxpayerName = "Priya Nair",
                    taxpayerAccountNumber = "TIN-702-4488",
                    districtZone = "District 7 — Harbor Commercial",
                    taxTypeId = "tax_bop",
                    taxTypeCode = "BOP-101",
                    taxTypeName = "Business Operating Permit",
                    baseAmountCents = 12_000L,
                    calculatedTaxCents = 12_000L,
                    adminFeeCents = 500L,
                    totalAmountCents = 12_500L,
                    paidAmountCents = 12_500L,
                    status = "PAID",
                    dueDateMillis = now + 14 * dayMs,
                    issuedAtMillis = now - 5 * dayMs,
                    issuedByOfficerId = "off_cole",
                    issuedByOfficerName = "Marcus Cole",
                    notes = "Harbor permit settled"
                )
            )

            val payments = listOf(
                PaymentEntity(
                    id = "pay_101",
                    receiptNumber = "RCT-20261210-0018",
                    idempotencyKey = "seed_inv_1004_full",
                    invoiceId = "inv_1004",
                    invoiceNumber = "INV-2026-0459",
                    taxpayerId = "tp_104",
                    taxpayerName = "Sofia Morales",
                    taxpayerAccountNumber = "TIN-404-5532",
                    districtZone = "District 4 — Central Market",
                    taxTypeName = "Signage & Display Fee",
                    amountCents = 8_000L,
                    paymentMethod = "CASH",
                    externalReference = "",
                    paymentFlowMode = "MANUAL_DEMO",
                    syncStatus = "CONFIRMED",
                    collectedAtMillis = startOfToday + 3_600_000L,
                    syncedAtMillis = startOfToday + 3_605_000L,
                    officerId = "off_vance",
                    officerName = "Elena Vance",
                    officerBadge = "REV-408"
                ),
                PaymentEntity(
                    id = "pay_102",
                    receiptNumber = "RCT-20261209-0014",
                    idempotencyKey = "seed_inv_1002_part1",
                    invoiceId = "inv_1002",
                    invoiceNumber = "INV-2026-0438",
                    taxpayerId = "tp_102",
                    taxpayerName = "Nadia Haddad",
                    taxpayerAccountNumber = "TIN-401-9045",
                    districtZone = "District 4 — Central Market",
                    taxTypeName = "Commercial Turnover Levy",
                    amountCents = 15_000L,
                    paymentMethod = "CHECK",
                    externalReference = "CHK-88412",
                    paymentFlowMode = "MANUAL_DEMO",
                    syncStatus = "CONFIRMED",
                    collectedAtMillis = now - dayMs,
                    syncedAtMillis = now - dayMs + 5_000L,
                    officerId = "off_vance",
                    officerName = "Elena Vance",
                    officerBadge = "REV-408"
                ),
                PaymentEntity(
                    id = "pay_201",
                    receiptNumber = "RCT-20261210-0021",
                    idempotencyKey = "seed_inv_2002_full",
                    invoiceId = "inv_2002",
                    invoiceNumber = "INV-2026-0708",
                    taxpayerId = "tp_202",
                    taxpayerName = "Priya Nair",
                    taxpayerAccountNumber = "TIN-702-4488",
                    districtZone = "District 7 — Harbor Commercial",
                    taxTypeName = "Business Operating Permit",
                    amountCents = 12_500L,
                    paymentMethod = "BANK_TRANSFER",
                    externalReference = "TRF-90211",
                    paymentFlowMode = "MANUAL_DEMO",
                    syncStatus = "CONFIRMED",
                    collectedAtMillis = startOfToday + 2_400_000L,
                    syncedAtMillis = startOfToday + 2_410_000L,
                    officerId = "off_cole",
                    officerName = "Marcus Cole",
                    officerBadge = "REV-712"
                )
            )

            dao.seedTaxTypes(taxTypes)
            dao.seedTaxpayers(taxpayers)
            dao.seedInvoices(invoices)
            dao.seedPayments(payments)
        }
    }
}
