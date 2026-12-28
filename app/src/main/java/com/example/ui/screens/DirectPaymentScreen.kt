package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.model.InvoiceStatus
import com.example.data.model.OfficerProfile
import com.example.data.model.PaymentMethod
import com.example.data.model.TaxRateBasis
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import com.example.data.repository.DirectPaymentOutcome
import com.example.ui.components.DemoManualModeNotice
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FormStepCard
import com.example.ui.components.PaymentMethodSelectorGrid
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.util.Formatters
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectPaymentScreen(
    preselectedTaxpayerId: String?,
    officer: OfficerProfile,
    taxpayers: List<TaxpayerEntity>,
    taxTypes: List<TaxTypeEntity>,
    allInvoices: List<InvoiceEntity>,
    authorityConfig: AuthorityConfig,
    isOfflineMode: Boolean,
    onSubmitDirectPayment: suspend (
        taxpayerId: String,
        taxTypeId: String,
        assessmentBaseCents: Long,
        paymentAmountCents: Long,
        method: PaymentMethod,
        externalReference: String,
        idempotencyKey: String,
        reconcileExistingInvoicesFirst: Boolean,
        isOfflineMode: Boolean,
        notes: String
    ) -> Result<DirectPaymentOutcome>,
    onDirectPaymentConfirmed: (DirectPaymentOutcome) -> Unit
) {
    val scope = rememberCoroutineScope()
    val idempotencyKey = remember { "direct_${UUID.randomUUID()}" }

    var selectedTaxpayerId by rememberSaveable { mutableStateOf(preselectedTaxpayerId ?: "") }
    var selectedTaxTypeId by rememberSaveable { mutableStateOf("") }
    var baseAmountInput by rememberSaveable { mutableStateOf("1000.00") }
    var paymentAmountInput by rememberSaveable { mutableStateOf("") }
    var selectedMethod by rememberSaveable { mutableStateOf(PaymentMethod.CASH) }
    var referenceInput by rememberSaveable { mutableStateOf("") }
    var notesInput by rememberSaveable { mutableStateOf("") }
    var reconcileExistingFirst by rememberSaveable { mutableStateOf(true) }

    var taxpayerExpanded by remember { mutableStateOf(false) }
    var taxTypeExpanded by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(taxpayers, preselectedTaxpayerId) {
        if (selectedTaxpayerId.isBlank() && taxpayers.isNotEmpty()) {
            selectedTaxpayerId = preselectedTaxpayerId?.takeIf { id -> taxpayers.any { it.id == id } }
                ?: taxpayers.first().id
        }
    }

    LaunchedEffect(taxTypes) {
        if (selectedTaxTypeId.isBlank() && taxTypes.isNotEmpty()) {
            selectedTaxTypeId = taxTypes.first().id
        }
    }

    val selectedTaxpayer = taxpayers.firstOrNull { it.id == selectedTaxpayerId }
    val selectedTaxType = taxTypes.firstOrNull { it.id == selectedTaxTypeId }

    val matchingOpenInvoices = remember(allInvoices, selectedTaxpayerId, selectedTaxTypeId) {
        allInvoices.filter {
            it.taxpayerId == selectedTaxpayerId &&
                it.taxTypeId == selectedTaxTypeId &&
                it.statusEnum() != InvoiceStatus.PAID &&
                it.remainingCents > 0L
        }.sortedBy { it.dueDateMillis }
    }
    val existingOpenTotalCents = matchingOpenInvoices.sumOf { it.remainingCents }

    val parsedBaseCents = Formatters.parseCurrencyInputToCents(baseAmountInput) ?: 0L
    val newInvoiceBreakdown = remember(selectedTaxType, parsedBaseCents) {
        val tt = selectedTaxType ?: return@remember null
        val base = if (tt.basisEnum() == TaxRateBasis.FLAT) tt.flatFeeCents else parsedBaseCents
        if (base <= 0L) null else Formatters.calculateInvoiceBreakdown(base, tt)
    }

    LaunchedEffect(selectedTaxpayerId, selectedTaxTypeId, reconcileExistingFirst, existingOpenTotalCents, newInvoiceBreakdown?.totalAmountCents) {
        val suggested = when {
            reconcileExistingFirst && existingOpenTotalCents > 0L -> existingOpenTotalCents
            newInvoiceBreakdown != null -> newInvoiceBreakdown.totalAmountCents
            else -> 0L
        }
        if (suggested > 0L && paymentAmountInput.isBlank()) {
            paymentAmountInput = Formatters.formatInputAmount(suggested, authorityConfig)
        }
    }

    val parsedPaymentCents = Formatters.parseCurrencyInputToCents(paymentAmountInput)
    val appliedToExistingCents = if (reconcileExistingFirst && parsedPaymentCents != null) {
        minOf(parsedPaymentCents, existingOpenTotalCents)
    } else {
        0L
    }
    val newInvoicePaymentCents = ((parsedPaymentCents ?: 0L) - appliedToExistingCents).coerceAtLeast(0L)

    if (showConfirmDialog && parsedPaymentCents != null && selectedTaxpayer != null && selectedTaxType != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showConfirmDialog = false },
            icon = {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            title = { Text("Confirm Direct Payment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Confirming will record this manual/demo payment, generate the official receipt, and auto-sync the Invoices ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    DirectConfirmRow("Taxpayer", selectedTaxpayer.name)
                    DirectConfirmRow("Tax / Fee Type", "${selectedTaxType.code} · ${selectedTaxType.name}")
                    DirectConfirmRow("Payment Amount", Formatters.formatMoney(parsedPaymentCents, authorityConfig))
                    DirectConfirmRow("Method", selectedMethod.displayName)
                    if (appliedToExistingCents > 0L) {
                        DirectConfirmRow(
                            "Sync Existing Invoices",
                            Formatters.formatMoney(appliedToExistingCents, authorityConfig)
                        )
                    }
                    if (newInvoicePaymentCents > 0L) {
                        DirectConfirmRow(
                            "Auto-Generated Invoice",
                            Formatters.formatMoney(newInvoicePaymentCents, authorityConfig)
                        )
                    }
                    DirectConfirmRow(
                        "Sync State",
                        if (isOfflineMode) "Pending Sync (Offline)" else "Confirmed & Synced"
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
                            val baseToSubmit = if (selectedTaxType.basisEnum() == TaxRateBasis.FLAT) {
                                selectedTaxType.flatFeeCents
                            } else {
                                parsedBaseCents
                            }
                            val res = onSubmitDirectPayment(
                                selectedTaxpayer.id,
                                selectedTaxType.id,
                                baseToSubmit,
                                parsedPaymentCents,
                                selectedMethod,
                                referenceInput,
                                idempotencyKey,
                                reconcileExistingFirst,
                                isOfflineMode,
                                notesInput
                            )
                            isSubmitting = false
                            showConfirmDialog = false
                            res.fold(
                                onSuccess = { outcome -> onDirectPaymentConfirmed(outcome) },
                                onFailure = { err -> errorMessage = err.message ?: "Unable to record payment." }
                            )
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RectangleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("direct_payment_confirm_button")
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
                        Text("Confirm & Sync")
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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DemoManualModeNotice(
                text = "Direct Collection — Collect before invoicing; system generates invoice + receipt and syncs open bills."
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
                            text = "Offline mode active: receipt saved as Pending Sync while local ledger updates immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.pendingFg
                        )
                    }
                }
            }

            // Step 1: Taxpayer & Fee + Auto-Sync Detection
            FormStepCard(
                stepNumber = "1",
                title = "Taxpayer & Tax Schedule",
                subtitle = "Checks existing open invoices for auto-sync"
            ) {
                ExposedDropdownMenuBox(
                    expanded = taxpayerExpanded,
                    onExpandedChange = { taxpayerExpanded = !taxpayerExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedTaxpayer?.let { "${it.name} (${it.accountNumber})" } ?: "Select taxpayer",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Taxpayer Account") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = taxpayerExpanded) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("direct_pay_taxpayer_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = taxpayerExpanded,
                        onDismissRequest = { taxpayerExpanded = false }
                    ) {
                        taxpayers.forEach { tp ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(tp.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "${tp.accountNumber} · ${tp.businessOrProperty}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    selectedTaxpayerId = tp.id
                                    taxpayerExpanded = false
                                    paymentAmountInput = ""
                                    errorMessage = null
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = taxTypeExpanded,
                    onExpandedChange = { taxTypeExpanded = !taxTypeExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedTaxType?.let { "${it.code} · ${it.name}" } ?: "Select tax or fee type",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Authorized Tax / Fee Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = taxTypeExpanded) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("direct_pay_taxtype_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = taxTypeExpanded,
                        onDismissRequest = { taxTypeExpanded = false }
                    ) {
                        taxTypes.forEach { tt ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${tt.code} · ${tt.name}", style = MaterialTheme.typography.bodyLarge)
                                        val rateLabel = if (tt.basisEnum() == TaxRateBasis.FLAT) {
                                            "Fixed ${Formatters.formatMoney(tt.flatFeeCents, authorityConfig)}"
                                        } else {
                                            "${tt.ratePercent}% assessment"
                                        }
                                        Text(
                                            rateLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                onClick = {
                                    selectedTaxTypeId = tt.id
                                    taxTypeExpanded = false
                                    paymentAmountInput = ""
                                    errorMessage = null
                                }
                            )
                        }
                    }
                }

                // Existing-Invoice Sync Card
                val c = CivicTheme.colors
                Surface(
                    color = if (matchingOpenInvoices.isNotEmpty()) c.partialBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        1.dp,
                        if (matchingOpenInvoices.isNotEmpty()) c.partialFg.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (matchingOpenInvoices.isNotEmpty()) Icons.Filled.Sync else Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = if (matchingOpenInvoices.isNotEmpty()) c.partialFg else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (matchingOpenInvoices.isNotEmpty()) {
                                    "${matchingOpenInvoices.size} Matching Open Invoice(s) Found"
                                } else {
                                    "Auto-Generates New Invoice & Receipt"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (matchingOpenInvoices.isNotEmpty()) c.partialFg else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (matchingOpenInvoices.isNotEmpty()) {
                            matchingOpenInvoices.forEach { openInv ->
                                Text(
                                    text = "• ${openInv.invoiceNumber}: Remaining ${Formatters.formatMoney(openInv.remainingCents, authorityConfig)} (${openInv.status})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.partialFg
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Auto-sync & settle matching open invoice(s) first",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = c.partialFg,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = reconcileExistingFirst,
                                    onCheckedChange = {
                                        reconcileExistingFirst = it
                                        paymentAmountInput = ""
                                    },
                                    modifier = Modifier.testTag("direct_pay_reconcile_switch")
                                )
                            }
                        } else {
                            Text(
                                text = "System will create the invoice and official payment receipt automatically and sync them to the ledger.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Step 2: Amount & Payment Method
            FormStepCard(
                stepNumber = "2",
                title = "Payment Amount & Method",
                subtitle = "Tap a quick preset or enter collected amount"
            ) {
                if (selectedTaxType?.basisEnum() == TaxRateBasis.PERCENTAGE) {
                    OutlinedTextField(
                        value = baseAmountInput,
                        onValueChange = {
                            baseAmountInput = it
                            errorMessage = null
                        },
                        label = { Text("Declared Taxable Base (${authorityConfig.currencyCode})") },
                        supportingText = {
                            Text("Used if a new invoice is auto-generated at ${selectedTaxType.ratePercent}% + admin fee.")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = MaterialTheme.shapes.medium,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct_pay_base_input")
                    )
                } else if (selectedTaxType != null) {
                    Row(
                        modifier = Modifier.padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Statutory fee: ${Formatters.formatMoney((newInvoiceBreakdown?.totalAmountCents ?: selectedTaxType.flatFeeCents), authorityConfig)} (read-only)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val newMax = newInvoiceBreakdown?.totalAmountCents ?: 0L
                val maxTotal = if (reconcileExistingFirst) existingOpenTotalCents + newMax else newMax

                OutlinedTextField(
                    value = paymentAmountInput,
                    onValueChange = {
                        paymentAmountInput = it
                        errorMessage = null
                    },
                    label = { Text("Payment Amount Collected (${authorityConfig.currencyCode})") },
                    supportingText = {
                        if (maxTotal > 0L) {
                            Text("Up to ${Formatters.formatMoney(maxTotal, authorityConfig)} (partial or full)")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_pay_amount_input")
                )

                // Quick-fill amount chips
                if (maxTotal > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (reconcileExistingFirst && existingOpenTotalCents > 0L) {
                            AssistChip(
                                onClick = {
                                    paymentAmountInput = Formatters.formatInputAmount(existingOpenTotalCents, authorityConfig)
                                    errorMessage = null
                                },
                                label = { Text("Open Due (${Formatters.formatMoney(existingOpenTotalCents, authorityConfig)})") },
                                shape = RectangleShape
                            )
                        }
                        if (newMax > 0L && (!reconcileExistingFirst || existingOpenTotalCents == 0L)) {
                            AssistChip(
                                onClick = {
                                    paymentAmountInput = Formatters.formatInputAmount(newMax, authorityConfig)
                                    errorMessage = null
                                },
                                label = { Text("Full (${Formatters.formatMoney(newMax, authorityConfig)})") },
                                shape = RectangleShape
                            )
                            AssistChip(
                                onClick = {
                                    paymentAmountInput = Formatters.formatInputAmount(newMax / 2L, authorityConfig)
                                    errorMessage = null
                                },
                                label = { Text("50% Partial") },
                                shape = RectangleShape
                            )
                        }
                        if (reconcileExistingFirst && existingOpenTotalCents > 0L && newMax > 0L) {
                            AssistChip(
                                onClick = {
                                    paymentAmountInput = Formatters.formatInputAmount(maxTotal, authorityConfig)
                                    errorMessage = null
                                },
                                label = { Text("Open + New (${Formatters.formatMoney(maxTotal, authorityConfig)})") },
                                shape = RectangleShape
                            )
                        }
                    }
                }

                Text("Payment Method", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                PaymentMethodSelectorGrid(
                    selectedMethod = selectedMethod,
                    onSelectMethod = {
                        selectedMethod = it
                        errorMessage = null
                    },
                    tagPrefix = "direct_pay_method"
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
                                "Cash Voucher / Slip Note (Optional)"
                            }
                        )
                    },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_pay_reference_input")
                )

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("Collection Notes (Optional)") },
                    shape = MaterialTheme.shapes.medium,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Step 3: Live Auto-Invoice & Sync Preview
            FormStepCard(
                stepNumber = "3",
                title = "Automatic Invoice & Sync Preview"
            ) {
                HorizontalDivider()
                if (parsedPaymentCents == null || parsedPaymentCents <= 0L) {
                    Text(
                        text = "Enter a valid positive payment amount to preview invoice generation and ledger sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (appliedToExistingCents > 0L) {
                        DirectConfirmRow(
                            "Applied to Existing Open Invoice(s)",
                            Formatters.formatMoney(appliedToExistingCents, authorityConfig)
                        )
                    }
                    if (newInvoicePaymentCents > 0L) {
                        val newTotal = newInvoiceBreakdown?.totalAmountCents ?: newInvoicePaymentCents
                        val invStatus = if (newInvoicePaymentCents >= newTotal) "PAID" else "PARTIAL"
                        DirectConfirmRow(
                            "New Auto-Generated Invoice ($invStatus)",
                            "${Formatters.formatMoney(newInvoicePaymentCents, authorityConfig)} of ${Formatters.formatMoney(newTotal, authorityConfig)}"
                        )
                    }
                    DirectConfirmRow(
                        "Receipt Generated",
                        if (isOfflineMode) "Pending Sync (Local)" else "Confirmed Immediately"
                    )
                }
            }

            if (errorMessage != null) {
                ErrorStateCard(errorMessage!!)
            }

            Button(
                onClick = {
                    val tp = selectedTaxpayer
                    val tt = selectedTaxType
                    val payCents = parsedPaymentCents
                    val newMax = newInvoiceBreakdown?.totalAmountCents ?: 0L
                    val maxAllowed = if (reconcileExistingFirst) existingOpenTotalCents + newMax else newMax
                    when {
                        tp == null -> errorMessage = "Select a taxpayer account."
                        tt == null -> errorMessage = "Select an authorized tax or fee type."
                        payCents == null || payCents <= 0L -> errorMessage = "Enter a valid positive payment amount."
                        tt.basisEnum() == TaxRateBasis.PERCENTAGE && newInvoicePaymentCents > 0L && parsedBaseCents <= 0L ->
                            errorMessage = "Enter a valid positive taxable base amount."
                        maxAllowed > 0L && payCents > maxAllowed ->
                            errorMessage = "Payment exceeds maximum invoiceable amount (${Formatters.formatMoney(maxAllowed, authorityConfig)})."
                        selectedMethod.requiresReference && referenceInput.trim().length < 3 ->
                            errorMessage = "Enter a valid ${selectedMethod.displayName} reference number."
                        else -> {
                            errorMessage = null
                            showConfirmDialog = true
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("direct_pay_review_button")
            ) {
                Text("Review Payment & Auto-Generate Invoice", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun DirectConfirmRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}
