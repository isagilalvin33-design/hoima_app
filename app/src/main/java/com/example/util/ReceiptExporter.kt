package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.AuthorityConfig
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.InvoiceEntity
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentSyncStatus
import com.example.data.model.TaxpayerEntity
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object ReceiptExporter {

    // Standard 80mm thermal receipt roll: 80mm = 226.77pt -> 226pt width (3150 mils)
    private const val THERMAL_80MM_WIDTH_PT = 226
    private const val THERMAL_MARGIN_PT = 12f
    private const val THERMAL_80MM_WIDTH_MILS = 3150

    // Standard handover slip dimensions
    private const val PAGE_WIDTH = 420
    private const val PAGE_HEIGHT = 640

    private data class ThermalDrawResult(val totalHeightPt: Int)

    fun buildReceiptPdf(
        payment: PaymentEntity,
        taxpayer: TaxpayerEntity?,
        invoice: InvoiceEntity?,
        config: AuthorityConfig
    ): PdfDocument {
        val measured = renderThermalReceipt(
            canvas = null,
            payment = payment,
            taxpayer = taxpayer,
            invoice = invoice,
            config = config
        )
        val pageHeightPt = measured.totalHeightPt.coerceAtLeast(220)

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(THERMAL_80MM_WIDTH_PT, pageHeightPt, 1).create()
        val page = doc.startPage(pageInfo)
        renderThermalReceipt(
            canvas = page.canvas,
            payment = payment,
            taxpayer = taxpayer,
            invoice = invoice,
            config = config
        )
        doc.finishPage(page)
        return doc
    }

    private fun renderThermalReceipt(
        canvas: Canvas?,
        payment: PaymentEntity,
        taxpayer: TaxpayerEntity?,
        invoice: InvoiceEntity?,
        config: AuthorityConfig
    ): ThermalDrawResult {
        val pageWidth = THERMAL_80MM_WIDTH_PT.toFloat()
        val leftX = THERMAL_MARGIN_PT
        val rightX = pageWidth - THERMAL_MARGIN_PT
        val centerX = pageWidth / 2f
        val maxContentWidth = pageWidth - (THERMAL_MARGIN_PT * 2f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#444444")
            textSize = 8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val rowLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#444444")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }
        val rowValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 8.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val amountLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#444444")
            textSize = 8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 15f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#444444")
            textSize = 8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val dashedDividerPaint = Paint().apply {
            color = Color.parseColor("#888888")
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(3f, 2.5f), 0f)
        }

        if (canvas != null) {
            val bgPaint = Paint().apply { color = Color.WHITE }
            canvas.drawRect(0f, 0f, pageWidth, 1600f, bgPaint)
        }

        var y = 16f

        fun drawDashedDivider() {
            y += 3f
            canvas?.drawLine(leftX, y, rightX, y, dashedDividerPaint)
            y += 11f
        }

        fun drawKeyValueRow(label: String, value: String) {
            val labelWidth = rowLabelPaint.measureText(label)
            val maxValWidth = (maxContentWidth - labelWidth - 8f).coerceAtLeast(60f)
            val count = rowValuePaint.breakText(value, true, maxValWidth, null).coerceAtLeast(1)
            val firstLine = value.substring(0, count)
            val rest = value.substring(count).trim()

            canvas?.drawText(label, leftX, y, rowLabelPaint)
            canvas?.drawText(firstLine, rightX, y, rowValuePaint)
            y += 11.5f
            if (rest.isNotEmpty()) {
                val secondCount = rowValuePaint.breakText(rest, true, maxValWidth, null).coerceAtLeast(1)
                canvas?.drawText(rest.substring(0, secondCount), rightX, y, rowValuePaint)
                y += 11.5f
            }
        }

        // Centered Header
        y = drawCenteredWrappedText(canvas, config.authorityName.uppercase(), centerX, y, maxContentWidth, titlePaint, 12.5f)
        y = drawCenteredWrappedText(canvas, "Revenue Management System", centerX, y, maxContentWidth, subtitlePaint, 10f)
        drawDashedDivider()

        // Key-Value Receipt Rows
        drawKeyValueRow("Receipt #", payment.receiptNumber)
        drawKeyValueRow("Date", Formatters.formatDateTime(payment.collectedAtMillis))
        drawKeyValueRow("Taxpayer", payment.taxpayerName.uppercase())
        drawKeyValueRow("TIN / Acct", payment.taxpayerAccountNumber)
        if (!taxpayer?.phone.isNullOrBlank()) {
            drawKeyValueRow("Phone", taxpayer!!.phone)
        }
        drawKeyValueRow("Invoice #", payment.invoiceNumber)
        drawKeyValueRow("Officer", payment.officerName)
        drawKeyValueRow("Badge", payment.officerBadge)
        drawKeyValueRow("Method", payment.methodEnum().displayName.lowercase())
        if (payment.externalReference.isNotBlank()) {
            drawKeyValueRow("Ref #", payment.externalReference)
        }
        val prevBalance = invoice?.let { (it.totalAmountCents - (it.paidAmountCents - payment.amountCents)).coerceAtLeast(0L) } ?: 0L
        val remBalance = invoice?.remainingCents ?: 0L
        drawKeyValueRow("Prev Bal", Formatters.formatMoney(prevBalance, config))
        drawKeyValueRow("Rem Bal", Formatters.formatMoney(remBalance, config))
        val confStatus = if (payment.syncEnum() == PaymentSyncStatus.CONFIRMED) "SERVER CONFIRMED" else "PROVISIONAL OFFLINE"
        drawKeyValueRow("Conf Status", confStatus)

        drawDashedDivider()

        // Centered AMOUNT Block
        y = drawCenteredWrappedText(canvas, "AMOUNT", centerX, y, maxContentWidth, amountLabelPaint, 11f)
        y += 3f
        y = drawCenteredWrappedText(
            canvas,
            Formatters.formatMoney(payment.amountCents, config),
            centerX,
            y,
            maxContentWidth,
            amountPaint,
            15f
        )

        drawDashedDivider()

        // Centered QR + SCAN TO VERIFY
        val qrSizePx = 68
        val qrPayload = "CIVICTAX:RCT:${payment.receiptNumber}:${payment.invoiceNumber}:${payment.amountCents}"
        if (canvas != null) {
            val qrBitmap = QrCodeHelper.generateQrBitmap(qrPayload, qrSizePx)
            if (qrBitmap != null) {
                canvas.drawBitmap(qrBitmap, centerX - (qrSizePx / 2f), y, null)
            }
        }
        y += qrSizePx + 10f
        y = drawCenteredWrappedText(canvas, "SCAN TO VERIFY", centerX, y, maxContentWidth, amountLabelPaint, 10f)

        drawDashedDivider()

        // Centered Footer
        y = drawCenteredWrappedText(canvas, "Thank you for your contribution", centerX, y, maxContentWidth, footerPaint, 10.5f)
        if (invoice != null && invoice.remainingCents > 0L) {
            y = drawCenteredWrappedText(
                canvas,
                "Balance due: ${Formatters.formatMoney(invoice.remainingCents, config)}",
                centerX,
                y,
                maxContentWidth,
                footerPaint,
                10f
            )
        }

        return ThermalDrawResult(totalHeightPt = (y + 6f).toInt())
    }

    private fun drawCenteredWrappedText(
        canvas: Canvas?,
        text: String,
        centerX: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float
    ): Float {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return startY + lineHeight

        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines += current
                }
                if (paint.measureText(word) <= maxWidth) {
                    current = word
                } else {
                    // Hard-split very long unbroken tokens (e.g. long reference IDs)
                    var remaining = word
                    while (remaining.isNotEmpty()) {
                        val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                        lines += remaining.substring(0, count)
                        remaining = remaining.substring(count)
                    }
                    current = ""
                }
            }
        }
        if (current.isNotEmpty()) {
            lines += current
        }

        var y = startY
        for (line in lines) {
            canvas?.drawText(line, centerX, y, paint)
            y += lineHeight
        }
        return y
    }

    fun writeReceiptPdfToUri(
        context: Context,
        uri: Uri,
        payment: PaymentEntity,
        taxpayer: TaxpayerEntity?,
        invoice: InvoiceEntity?,
        config: AuthorityConfig
    ): Result<Unit> {
        return try {
            val doc = buildReceiptPdf(payment, taxpayer, invoice, config)
            context.contentResolver.openOutputStream(uri)?.use { stream: OutputStream ->
                doc.writeTo(stream)
            } ?: return Result.failure(IllegalStateException("Could not open destination file."))
            doc.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printReceipt(
        activity: Activity,
        payment: PaymentEntity,
        taxpayer: TaxpayerEntity?,
        invoice: InvoiceEntity?,
        config: AuthorityConfig
    ) {
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val measuredHeightPt = renderThermalReceipt(null, payment, taxpayer, invoice, config).totalHeightPt.coerceAtLeast(220)
        val heightMils = ((measuredHeightPt / 72f) * 1000f).toInt().coerceAtLeast(2800)
        val thermalMediaSize = PrintAttributes.MediaSize(
            "THERMAL_80MM",
            "80mm Thermal Roll",
            THERMAL_80MM_WIDTH_MILS,
            heightMils
        )

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("${payment.receiptNumber}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = buildReceiptPdf(payment, taxpayer, invoice, config)
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    doc.close()
                }
            }
        }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(thermalMediaSize)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print("Receipt_${payment.receiptNumber}", adapter, attributes)
    }

    fun shareReceiptPdf(
        context: Context,
        payment: PaymentEntity,
        taxpayer: TaxpayerEntity?,
        invoice: InvoiceEntity?,
        config: AuthorityConfig
    ): Result<Unit> {
        return try {
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(receiptsDir, "${payment.receiptNumber}.pdf")
            val doc = buildReceiptPdf(payment, taxpayer, invoice, config)
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val summaryText = buildString {
                appendLine("${config.authorityName} — Official Receipt")
                appendLine("Receipt #: ${payment.receiptNumber}")
                appendLine("Taxpayer: ${payment.taxpayerName} (${payment.taxpayerAccountNumber})")
                appendLine("Invoice: ${payment.invoiceNumber}")
                appendLine("Amount: ${Formatters.formatMoney(payment.amountCents, config)}")
                appendLine("Method: ${payment.methodEnum().displayName}")
                appendLine("Status: ${payment.syncEnum().label}")
                appendLine("Officer: ${payment.officerName} (${payment.officerBadge})")
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Official Receipt ${payment.receiptNumber}")
                putExtra(Intent.EXTRA_TEXT, summaryText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Official Receipt")
            if (context !is Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildHandoverPdf(
        handover: CollectionHandoverEntity,
        config: AuthorityConfig
    ): PdfDocument {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint)

        val headerPaint = Paint().apply { color = Color.parseColor("#104027") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 88f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5F6EB")
            textSize = 10.5f
        }
        canvas.drawText(config.authorityName.uppercase(), 24f, 34f, titlePaint)
        canvas.drawText("DAILY COLLECTION HANDOVER SLIP", 24f, 54f, subtitlePaint)
        canvas.drawText(handover.districtZone, 24f, 70f, subtitlePaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111822")
            textSize = 11.5f
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F8245")
            textSize = 12f
            typeface = Typeface.MONOSPACE
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E1E5EA")
            strokeWidth = 1f
        }

        var y = 114f
        canvas.drawText("HANDOVER NUMBER", 24f, y, labelPaint)
        canvas.drawText(handover.handoverNumber, 24f, y + 16f, monoPaint)

        y += 32f
        canvas.drawLine(24f, y, PAGE_WIDTH - 24f, y, dividerPaint)

        y += 22f
        canvas.drawText("OFFICER & RECEIVER", 24f, y, labelPaint)
        y += 16f
        canvas.drawText("Officer: ${handover.officerName} (${handover.officerBadge})", 24f, y, valuePaint)
        y += 15f
        canvas.drawText("Handed Over To: ${handover.receiverName} (${handover.receiverRoleEnum().displayName})", 24f, y, valuePaint)
        if (handover.depositReference.isNotBlank()) {
            y += 15f
            canvas.drawText("Deposit / Bag Ref: ${handover.depositReference}", 24f, y, valuePaint)
        }
        y += 15f
        canvas.drawText("Handover Time: ${Formatters.formatDateTime(handover.handedOverAtMillis)}", 24f, y, valuePaint)

        y += 20f
        canvas.drawLine(24f, y, PAGE_WIDTH - 24f, y, dividerPaint)

        y += 22f
        canvas.drawText("COLLECTION BREAKDOWN (${handover.paymentCount} PAYMENT(S))", 24f, y, labelPaint)
        y += 16f
        canvas.drawText("Cash Expected: ${Formatters.formatMoney(handover.cashTotalCents, config)}", 24f, y, valuePaint)
        y += 15f
        canvas.drawText("Cash Counted: ${Formatters.formatMoney(handover.declaredCashCents, config)}", 24f, y, valuePaint)
        y += 15f
        canvas.drawText("Cash Variance: ${Formatters.formatMoney(handover.varianceCents, config)}", 24f, y, valuePaint)
        y += 15f
        canvas.drawText("Checks / Drafts: ${Formatters.formatMoney(handover.checkTotalCents, config)}", 24f, y, valuePaint)
        y += 15f
        canvas.drawText("Bank Transfers: ${Formatters.formatMoney(handover.bankTransferTotalCents, config)}", 24f, y, valuePaint)
        y += 15f
        canvas.drawText("POS External Slips: ${Formatters.formatMoney(handover.posTotalCents, config)}", 24f, y, valuePaint)

        y += 20f
        canvas.drawLine(24f, y, PAGE_WIDTH - 24f, y, dividerPaint)

        y += 24f
        canvas.drawText("TOTAL HANDED OVER", 24f, y, labelPaint)
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F8245")
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        y += 24f
        canvas.drawText(Formatters.formatMoney(handover.declaredTotalCents, config), 24f, y, amountPaint)

        if (handover.notes.isNotBlank()) {
            y += 18f
            canvas.drawText("Notes: ${handover.notes}", 24f, y, valuePaint)
        }

        val qrPayload = "CIVICTAX:HND:${handover.handoverNumber}:${handover.declaredTotalCents}"
        val qrBitmap = QrCodeHelper.generateQrBitmap(qrPayload, 96)
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, 24f, y + 18f, null)
        }

        doc.finishPage(page)
        return doc
    }

    fun printHandover(
        activity: Activity,
        handover: CollectionHandoverEntity,
        config: AuthorityConfig
    ) {
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("${handover.handoverNumber}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = buildHandoverPdf(handover, config)
                try {
                    FileOutputStream(destination.fileDescriptor).use { out -> doc.writeTo(out) }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    doc.close()
                }
            }
        }
        printManager.print("Handover_${handover.handoverNumber}", adapter, PrintAttributes.Builder().build())
    }

    fun shareHandoverPdf(
        context: Context,
        handover: CollectionHandoverEntity,
        config: AuthorityConfig
    ): Result<Unit> {
        return try {
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(dir, "${handover.handoverNumber}.pdf")
            val doc = buildHandoverPdf(handover, config)
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val summary = buildString {
                appendLine("${config.authorityName} — Collection Handover")
                appendLine("Handover #: ${handover.handoverNumber}")
                appendLine("Officer: ${handover.officerName} (${handover.officerBadge})")
                appendLine("Received By: ${handover.receiverName} (${handover.receiverRoleEnum().displayName})")
                appendLine("Payments: ${handover.paymentCount}")
                appendLine("Total Declared: ${Formatters.formatMoney(handover.declaredTotalCents, config)}")
                appendLine("Cash Variance: ${Formatters.formatMoney(handover.varianceCents, config)}")
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Collection Handover ${handover.handoverNumber}")
                putExtra(Intent.EXTRA_TEXT, summary)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Handover Slip")
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
