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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    val c = CivicTheme.colors
    val qrPayload = "CIVICTAX:RCT:${payment.receiptNumber}:${payment.invoiceNumber}:${payment.amountCents}"
    val qrBitmap = remember(qrPayload) { QrCodeHelper.generateQrBitmap(qrPayload, 320) }
    val statusText = if (payment.syncEnum() == PaymentSyncStatus.CONFIRMED) "synced" else "pending sync"
    val statusColor = if (payment.syncEnum() == PaymentSyncStatus.CONFIRMED) c.confirmedFg else c.pendingFg

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RectangleShape,
        modifier = Modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Centered Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = authorityConfig.authorityName.uppercase(),
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Revenue Management System",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            DashedReceiptDivider()

            // Key-Value Monospace Receipt Rows
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReceiptSampleRow("Receipt #", payment.receiptNumber)
                ReceiptSampleRow("Date", Formatters.formatDateTime(payment.collectedAtMillis))
                ReceiptSampleRow("Taxpayer", payment.taxpayerName.uppercase())
                ReceiptSampleRow("TIN / Acct", payment.taxpayerAccountNumber)
                if (!taxpayer?.phone.isNullOrBlank()) {
                    ReceiptSampleRow("Phone", taxpayer!!.phone)
                }
                ReceiptSampleRow("Invoice #", payment.invoiceNumber)
                ReceiptSampleRow("Officer", payment.officerName)
                ReceiptSampleRow("Badge", payment.officerBadge)
                ReceiptSampleRow("Method", payment.methodEnum().displayName.lowercase())
                if (payment.externalReference.isNotBlank()) {
                    ReceiptSampleRow("Ref #", payment.externalReference)
                }
                val prevBalance = invoice?.let { (it.totalAmountCents - (it.paidAmountCents - payment.amountCents)).coerceAtLeast(0L) } ?: 0L
                val remBalance = invoice?.remainingCents ?: 0L
                ReceiptSampleRow("Prev Bal", Formatters.formatMoney(prevBalance, authorityConfig))
                ReceiptSampleRow("Rem Bal", Formatters.formatMoney(remBalance, authorityConfig))
                val confStatus = if (payment.syncEnum() == PaymentSyncStatus.CONFIRMED) "SERVER CONFIRMED" else "PROVISIONAL OFFLINE"
                ReceiptSampleRow("Conf Status", confStatus, valueColor = statusColor)
            }

            DashedReceiptDivider()

            // Centered Amount Block
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "AMOUNT",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = Formatters.formatMoney(payment.amountCents, authorityConfig),
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }

            DashedReceiptDivider()

            // Centered QR Verification Block
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (qrBitmap != null) {
                    Surface(
                        color = Color.White,
                        shape = RectangleShape
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Receipt verification QR code",
                            modifier = Modifier
                                .padding(4.dp)
                                .size(92.dp)
                        )
                    }
                }
                Text(
                    text = "SCAN TO VERIFY",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            DashedReceiptDivider()

            // Centered Footer
            Text(
                text = "Thank you for your contribution",
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (invoice != null && invoice.remainingCents > 0L) {
                Text(
                    text = "Remaining invoice balance: ${Formatters.formatMoney(invoice.remainingCents, authorityConfig)}",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ReceiptSampleRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DashedReceiptDivider() {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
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
