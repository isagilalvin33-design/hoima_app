package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AuthorityConfig
import com.example.data.model.InvoiceEntity
import com.example.data.model.OfficerProfile
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentMethod
import com.example.ui.components.DemoManualModeNotice
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PaymentMethodSelectorGrid
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.util.Formatters
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentSheet(
    invoice: InvoiceEntity,
    officer: OfficerProfile,
    authorityConfig: AuthorityConfig,
    isOfflineMode: Boolean,
    onDismiss: () -> Unit,
    onSubmitPayment: suspend (
        invoiceId: String,
        amountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        isOfflineMode: Boolean
    ) -> Result<PaymentEntity>,
    onPaymentConfirmed: (PaymentEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val idempotencyKey = remember(invoice.id) { "pay_${invoice.id}_${UUID.randomUUID()}" }
    var amountInput by remember(invoice.id) {
        mutableStateOf(Formatters.formatInputAmount(invoice.remainingCents, authorityConfig))
    }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var referenceInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val parsedAmountCents = Formatters.parseCurrencyInputToCents(amountInput)

    if (showConfirmDialog && parsedAmountCents != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Confirm Manual Payment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Verify details carefully before recording. Duplicate submissions are blocked.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    ConfirmRow("Taxpayer", invoice.taxpayerName)
                    ConfirmRow("Invoice", invoice.invoiceNumber)
                    ConfirmRow("Amount", Formatters.formatMoney(parsedAmountCents, authorityConfig))
                    ConfirmRow("Method", selectedMethod.displayName)
                    if (referenceInput.isNotBlank()) {
                        ConfirmRow("Reference", referenceInput.trim())
                    }
                    ConfirmRow("Officer", "${officer.fullName} (${officer.badgeNumber})")
                    ConfirmRow(
                        "Sync State",
                        if (isOfflineMode) "Pending Sync (Offline)" else "Confirmed Immediately"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSubmitting) return@Button
                        scope.launch {
                            isSubmitting = true
                            errorMessage = null
                            val result = onSubmitPayment(
                                invoice.id,
                                parsedAmountCents,
                                selectedMethod,
                                referenceInput,
                                idempotencyKey,
                                isOfflineMode
                            )
                            isSubmitting = false
                            showConfirmDialog = false
                            result.fold(
                                onSuccess = { payment -> onPaymentConfirmed(payment) },
                                onFailure = { err -> errorMessage = err.message ?: "Payment failed." }
                            )
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RectangleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_payment_submit_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Confirm Received")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmDialog = false },
                    enabled = !isSubmitting,
                    shape = RectangleShape,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Review")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        shape = RectangleShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Record Payment",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            DemoManualModeNotice(
                text = "Manual / Demo Flow — Confirm funds or payment slip before submitting."
            )

            if (isOfflineMode) {
                val c = CivicTheme.colors
                Card(
                    colors = CardDefaults.cardColors(containerColor = c.pendingBg),
                    border = BorderStroke(1.dp, c.pendingFg.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CloudOff, contentDescription = null, tint = c.pendingFg)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Offline mode active: payment will be saved locally as Pending Sync until synced.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.pendingFg
                        )
                    }
                }
            }

            // Invoice Summary Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${invoice.invoiceNumber} · ${invoice.taxTypeName}",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(text = invoice.taxpayerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Remaining Balance: ${Formatters.formatMoney(invoice.remainingCents, authorityConfig)}",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = {
                    amountInput = it
                    errorMessage = null
                },
                label = { Text("Payment Amount (${authorityConfig.currencyCode})") },
                supportingText = {
                    Text("Full or partial up to ${Formatters.formatMoney(invoice.remainingCents, authorityConfig)}")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = MaterialTheme.shapes.medium,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_amount_input")
            )

            if (invoice.remainingCents > 100L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            amountInput = Formatters.formatInputAmount(invoice.remainingCents, authorityConfig)
                            errorMessage = null
                        },
                        label = { Text("Full (${Formatters.formatMoney(invoice.remainingCents, authorityConfig)})") },
                        shape = RectangleShape
                    )
                    AssistChip(
                        onClick = {
                            amountInput = Formatters.formatInputAmount(invoice.remainingCents / 2L, authorityConfig)
                            errorMessage = null
                        },
                        label = { Text("50% Partial") },
                        shape = RectangleShape
                    )
                }
            }

            Text("Payment Method", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            PaymentMethodSelectorGrid(
                selectedMethod = selectedMethod,
                onSelectMethod = {
                    selectedMethod = it
                    errorMessage = null
                },
                tagPrefix = "payment_method"
            )

            OutlinedTextField(
                value = referenceInput,
                onValueChange = {
                    referenceInput = it
                    errorMessage = null
                },
                label = {
                    Text(
                        if (selectedMethod.requiresReference) {
                            "${selectedMethod.displayName} Reference # (Required)"
                        } else {
                            "Receipt / Cash Voucher Note (Optional)"
                        }
                    )
                },
                shape = MaterialTheme.shapes.medium,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_reference_input")
            )

            if (errorMessage != null) {
                ErrorStateCard(errorMessage!!)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val cents = Formatters.parseCurrencyInputToCents(amountInput)
                        when {
                            cents == null || cents <= 0L -> {
                                errorMessage = "Enter a valid positive payment amount."
                            }
                            cents > invoice.remainingCents -> {
                                errorMessage = "Amount exceeds remaining invoice balance."
                            }
                            selectedMethod.requiresReference && referenceInput.trim().length < 3 -> {
                                errorMessage = "Enter a valid ${selectedMethod.displayName} reference number."
                            }
                            else -> {
                                errorMessage = null
                                showConfirmDialog = true
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("review_payment_button")
                ) {
                    Text("Review & Confirm")
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ConfirmRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
