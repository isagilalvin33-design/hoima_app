package com.example.util

import com.example.data.model.AuthorityConfig
import com.example.data.model.TaxRateBasis
import com.example.data.model.TaxTypeEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class InvoiceBreakdown(
    val baseAmountCents: Long,
    val calculatedTaxCents: Long,
    val adminFeeCents: Long,
    val totalAmountCents: Long
)

object Formatters {

    fun formatMoney(cents: Long, config: AuthorityConfig): String {
        val amount = cents.toDouble() / config.minorUnitDivisor.toDouble()
        if (config.currencyCode.equals("UGX", ignoreCase = true)) {
            val rounded = amount.roundToLong()
            val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                maximumFractionDigits = 0
                minimumFractionDigits = 0
            }
            return if (rounded < 0L) {
                "-${config.currencyCode} ${nf.format(-rounded)}"
            } else {
                "${config.currencyCode} ${nf.format(rounded)}"
            }
        }
        return try {
            val nf = NumberFormat.getCurrencyInstance(Locale.US)
            nf.currency = Currency.getInstance(config.currencyCode)
            nf.format(amount)
        } catch (_: Exception) {
            String.format(Locale.US, "%s%.2f", config.currencySymbol, amount)
        }
    }

    fun formatInputAmount(cents: Long, config: AuthorityConfig): String {
        val amount = cents.toDouble() / config.minorUnitDivisor.toDouble()
        return if (config.currencyCode.equals("UGX", ignoreCase = true)) {
            amount.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", amount)
        }
    }

    fun parseCurrencyInputToCents(raw: String): Long? {
        val sanitized = raw.trim().replace(",", "")
        if (sanitized.isEmpty()) return null
        val parsed = sanitized.toDoubleOrNull() ?: return null
        if (parsed <= 0.0 || parsed > 1_000_000_000.0) return null
        return (parsed * 100.0).roundToLong()
    }

    fun calculateInvoiceBreakdown(baseAmountCents: Long, taxType: TaxTypeEntity): InvoiceBreakdown {
        val taxCents = when (taxType.basisEnum()) {
            TaxRateBasis.FLAT -> taxType.flatFeeCents
            TaxRateBasis.PERCENTAGE -> ((baseAmountCents.toDouble() * taxType.ratePercent) / 100.0).roundToLong()
        }
        val adminCents = taxType.adminFeeCents
        return InvoiceBreakdown(
            baseAmountCents = baseAmountCents,
            calculatedTaxCents = taxCents,
            adminFeeCents = adminCents,
            totalAmountCents = taxCents + adminCents
        )
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatReceiptDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatTime(millis: Long): String {
        val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun isSameLocalDay(millisA: Long, millisB: Long = System.currentTimeMillis()): Boolean {
        val calA = Calendar.getInstance().apply { timeInMillis = millisA }
        val calB = Calendar.getInstance().apply { timeInMillis = millisB }
        return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
    }
}
