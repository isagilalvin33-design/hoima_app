package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AuthorityConfig
import com.example.data.model.InvoiceEntity
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentSyncStatus
import com.example.data.model.TaxpayerEntity
import com.example.ui.components.DemoManualModeNotice
import com.example.ui.components.LoadingStateBox
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.util.Formatters
import com.example.util.QrCodeHelper
import com.example.util.ReceiptExporter

@Composable
fun ReceiptDetailScreen(
    payment: PaymentEntity?,
    taxpayer: TaxpayerEntity?,
    invoice: InvoiceEntity?,
    authorityConfig: AuthorityConfig,
    onFeedbackMessage: (String) -> Unit
) {
    if (payment == null) {
        LoadingStateBox("Loading official receipt...")
        return
    }

    val context = LocalContext.current
    var showFullView by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val res = ReceiptExporter.writeReceiptPdfToUri(context, uri, payment, taxpayer, invoice, authorityConfig)
            onFeedbackMessage(
                res.fold(
                    onSuccess = { "Receipt PDF saved (${payment.receiptNumber}.pdf)." },
                    onFailure = { err -> err.message ?: "Failed to save PDF." }
                )
            )
        }
    }

    if (showFullView) {
        Dialog(
            onDismissRequest = { showFullView = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("80mm Thermal Receipt Preview", style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { showFullView = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close preview")
                        }
                    }
                    OfficialReceiptPaperCard(
                        payment = payment,
                        taxpayer = taxpayer,
                        invoice = invoice,
                        authorityConfig = authorityConfig
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DemoManualModeNotice(
                text = "Recorded via ${payment.paymentFlowMode} flow. Formatted for 80mm thermal printer rolls."
            )

            OfficialReceiptPaperCard(
                payment = payment,
                taxpayer = taxpayer,
                invoice = invoice,
                authorityConfig = authorityConfig
            )

            // Action Grid Card: View, Download, Print, Share
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Receipt Options (80mm Thermal)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showFullView = true },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("receipt_view_button")
                        ) {
                            Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View")
                        }
                        Button(
                            onClick = { savePdfLauncher.launch("${payment.receiptNumber}.pdf") },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("receipt_download_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val activity = context as? Activity
                                if (activity != null) {
                                    ReceiptExporter.printReceipt(activity, payment, taxpayer, invoice, authorityConfig)
                                } else {
                                    onFeedbackMessage("Printing requires an active screen context.")
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("receipt_print_button")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Print 80mm")
                        }
                        OutlinedButton(
                            onClick = {
                                val res = ReceiptExporter.shareReceiptPdf(context, payment, taxpayer, invoice, authorityConfig)
                                res.onFailure { err ->
                                    onFeedbackMessage(err.message ?: "Unable to share receipt.")
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("receipt_share_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficialReceiptPaperCard(
    payment: PaymentEntity,
    taxpayer: TaxpayerEntity?,
    invoice: InvoiceEntity?,
    authorityConfig: AuthorityConfig
) {
    val context = LocalContext.current
    val inkColor = Color(0xFF1A1A1A)
    val qrPayload = "HCTM:RCT:${payment.receiptNumber}:${payment.invoiceNumber}:${payment.amountCents}"
    val qrBitmap = remember(qrPayload) { QrCodeHelper.generateQrBitmap(qrPayload, 360) }
    val posDeviceId = remember(context, payment.officerBadge) {
        ReceiptExporter.resolvePosDeviceId(context, payment.officerBadge)
    }
    val businessName = (taxpayer?.businessOrProperty?.takeIf { it.isNotBlank() } ?: payment.taxpayerName).uppercase()
    val invoiceAmountCents = invoice?.totalAmountCents ?: payment.amountCents
    val balanceCents = invoice?.remainingCents ?: 0L
    val baseStatus = if (invoice == null || invoice.remainingCents <= 0L) "PAID" else "PARTIAL"
    val statusText = if (payment.syncEnum() == PaymentSyncStatus.PENDING_SYNC) {
        "$baseStatus (PENDING SYNC)"
    } else {
        baseStatus
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RectangleShape,
        modifier = Modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Centered Logo & Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_brand_mark),
                    contentDescription = "Tax Management Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(54.dp)
                )
                Text(
                    text = authorityConfig.authorityName.uppercase(),
                    fontFamily = JetBrainsMono,
                    fontSize = 14.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = inkColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tax Management System",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = inkColor,
                    textAlign = TextAlign.Center
                )
            }

            DashedReceiptDivider()

            // Centered Receipt Title
            Text(
                text = "PAYMENT RECEIPT",
                fontFamily = JetBrainsMono,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = inkColor,
                textAlign = TextAlign.Center
            )

            DashedReceiptDivider()

            // Left-aligned Inline Receipt Details
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ReceiptInlineRow("Receipt No", payment.receiptNumber, inkColor)
                ReceiptInlineRow("Invoice No", payment.invoiceNumber.ifBlank { "N/A" }, inkColor)
                ReceiptInlineRow("Date", Formatters.formatReceiptDate(payment.collectedAtMillis), inkColor)
                ReceiptInlineRow("Time", Formatters.formatTime(payment.collectedAtMillis), inkColor)
                ReceiptInlineRow("Business", businessName, inkColor)
                ReceiptInlineRow("Officer", payment.officerName.uppercase(), inkColor)
                ReceiptInlineRow("POS Device", posDeviceId, inkColor)
            }

            DashedReceiptDivider()

            // Two-Column Amounts Summary
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ReceiptAmountRow(
                    label = "Invoice Amount",
                    value = Formatters.formatMoney(invoiceAmountCents, authorityConfig),
                    inkColor = inkColor,
                    bold = false
                )
                ReceiptAmountRow(
                    label = "Amount Paid",
                    value = Formatters.formatMoney(payment.amountCents, authorityConfig),
                    inkColor = inkColor,
                    bold = false
                )
                ReceiptAmountRow(
                    label = "Balance",
                    value = Formatters.formatMoney(balanceCents, authorityConfig),
                    inkColor = inkColor,
                    bold = true
                )
            }

            DashedReceiptDivider()

            // Payment Method & Status
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ReceiptInlineRow("Payment", payment.methodEnum().displayName.uppercase(), inkColor)
                ReceiptInlineRow(
                    label = "Status",
                    value = statusText,
                    inkColor = if (payment.syncEnum() == PaymentSyncStatus.PENDING_SYNC) {
                        CivicTheme.colors.pendingFg
                    } else {
                        inkColor
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Centered QR Code & Caption
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "Receipt verification QR code",
                        modifier = Modifier.size(116.dp)
                    )
                }
                Text(
                    text = "Scan to Verify",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = inkColor,
                    textAlign = TextAlign.Center
                )
            }

            DashedReceiptDivider()

            // Centered 2-Line Footer
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = authorityConfig.authorityName,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = inkColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Thank you for your contribution.",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = inkColor,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ReceiptInlineRow(
    label: String,
    value: String,
    inkColor: Color
) {
    Text(
        text = "$label: $value",
        fontFamily = JetBrainsMono,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        color = inkColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ReceiptAmountRow(
    label: String,
    value: String,
    inkColor: Color,
    bold: Boolean
) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = weight,
            color = inkColor,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = weight,
            color = inkColor,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun DashedReceiptDivider() {
    val lineColor = Color(0xFF909090)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawLine(
            color = lineColor,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)
        )
    }
}
