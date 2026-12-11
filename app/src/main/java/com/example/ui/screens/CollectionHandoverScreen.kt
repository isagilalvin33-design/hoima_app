package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuthorityConfig
import com.example.data.model.CollectionHandoverEntity
import com.example.data.model.HandoverReceiverRole
import com.example.data.model.OfficerProfile
import com.example.data.model.PaymentEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSyncStatus
import com.example.ui.components.DemoManualModeNotice
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FormStepCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.PaymentSyncPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.UiState
import com.example.util.Formatters
import com.example.util.ReceiptExporter
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun CollectionHandoverScreen(
    officer: OfficerProfile,
    authorityConfig: AuthorityConfig,
    todayPendingPayments: List<PaymentEntity>,
    handoversState: UiState<List<CollectionHandoverEntity>>,
    isOfflineMode: Boolean,
    onSubmitHandover: suspend (
        receiverName: String,
        receiverRole: HandoverReceiverRole,
        depositReference: String,
        declaredCashCents: Long,
        idempotencyKey: String,
        isOfflineMode: Boolean,
        notes: String
    ) -> Result<CollectionHandoverEntity>,
    onFeedbackMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cashExpectedCents = remember(todayPendingPayments) {
        todayPendingPayments.filter { it.methodEnum() == PaymentMethod.CASH }.sumOf { it.amountCents }
    }
    val checkTotalCents = remember(todayPendingPayments) {
        todayPendingPayments.filter { it.methodEnum() == PaymentMethod.CHECK }.sumOf { it.amountCents }
    }
    val bankTotalCents = remember(todayPendingPayments) {
        todayPendingPayments.filter { it.methodEnum() == PaymentMethod.BANK_TRANSFER }.sumOf { it.amountCents }
    }
    val posTotalCents = remember(todayPendingPayments) {
        todayPendingPayments.filter { it.methodEnum() == PaymentMethod.POS_EXTERNAL }.sumOf { it.amountCents }
    }
    val expectedTotalCents = cashExpectedCents + checkTotalCents + bankTotalCents + posTotalCents
    val pendingSyncPaymentsCount = remember(todayPendingPayments) {
        todayPendingPayments.count { it.syncEnum() == PaymentSyncStatus.PENDING_SYNC }
    }

    var declaredCashText by rememberSaveable {
        mutableStateOf(formatInputAmount(cashExpectedCents))
    }
    var cashEditedManually by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(cashExpectedCents) {
        if (!cashEditedManually) {
            declaredCashText = formatInputAmount(cashExpectedCents)
        }
    }

    var receiverName by rememberSaveable { mutableStateOf("Treasury Desk A") }
    var receiverRole by rememberSaveable { mutableStateOf(HandoverReceiverRole.TREASURY_CASHIER) }
    var depositReference by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var idempotencyKey by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }

    var formError by remember { mutableStateOf<String?>(null) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var lastSubmittedHandover by remember { mutableStateOf<CollectionHandoverEntity?>(null) }

    val parsedDeclaredCashCents = remember(declaredCashText) {
        parseNonNegativeCurrencyInputToCents(declaredCashText)
    }
    val varianceCents = (parsedDeclaredCashCents ?: 0L) - cashExpectedCents
    val declaredTotalCents = (parsedDeclaredCashCents ?: 0L) + checkTotalCents + bankTotalCents + posTotalCents

    if (showConfirmDialog && parsedDeclaredCashCents != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showConfirmDialog = false },
            title = { Text("Confirm Collection Handover") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Once confirmed, these ${todayPendingPayments.size} payment(s) from today are locked under a single handover slip and cannot be handed over again.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HandoverKeyValueRow("Officer", "${officer.fullName} (${officer.badgeNumber})")
                            HandoverKeyValueRow("Handover To", "${receiverName.trim()} · ${receiverRole.displayName}")
                            if (depositReference.isNotBlank()) {
                                HandoverKeyValueRow("Bag / Slip Ref", depositReference.trim())
                            }
                            HandoverKeyValueRow("Cash Expected", Formatters.formatMoney(cashExpectedCents, authorityConfig))
                            HandoverKeyValueRow("Cash Counted", Formatters.formatMoney(parsedDeclaredCashCents, authorityConfig))
                            HandoverKeyValueRow(
                                label = "Variance",
                                value = formatVarianceText(varianceCents, authorityConfig)
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            HandoverKeyValueRow(
                                label = "Total Declared",
                                value = Formatters.formatMoney(declaredTotalCents, authorityConfig),
                                emphasize = true
                            )
                        }
                    }
                    if (isOfflineMode) {
                        Text(
                            text = "Offline mode active: handover slip will be saved locally as Pending Sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CivicTheme.colors.pendingFg
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        scope.launch {
                            isSubmitting = true
                            formError = null
                            val res = onSubmitHandover(
                                receiverName,
                                receiverRole,
                                depositReference,
                                parsedDeclaredCashCents,
                                idempotencyKey,
                                isOfflineMode,
                                notes
                            )
                            isSubmitting = false
                            showConfirmDialog = false
                            res.onSuccess { handover ->
                                lastSubmittedHandover = handover
                                cashEditedManually = false
                                declaredCashText = "0.00"
                                depositReference = ""
                                notes = ""
                                idempotencyKey = UUID.randomUUID().toString()
                            }.onFailure { err ->
                                formError = err.message ?: "Failed to submit collection handover."
                            }
                        }
                    },
                    shape = RectangleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("handover_confirm_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Confirm Handover")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { showConfirmDialog = false },
                    shape = RectangleShape,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DemoManualModeNotice(
                    text = "Local Treasury Handover Ledger — Print or share signed handover slips until central treasury sync is configured."
                )
            }

            if (lastSubmittedHandover != null) {
                val recent = lastSubmittedHandover!!
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("handover_success_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Handover Slip ${recent.handoverNumber} Recorded",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${recent.paymentCount} payment(s) · ${Formatters.formatMoney(recent.declaredTotalCents, authorityConfig)} handed over to ${recent.receiverName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val act = context.findActivity()
                                        if (act != null) {
                                            ReceiptExporter.printHandover(act, recent, authorityConfig)
                                        } else {
                                            onFeedbackMessage("Unable to open print preview from this view.")
                                        }
                                    },
                                    shape = RectangleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Print Slip")
                                }
                                Button(
                                    onClick = {
                                        val res = ReceiptExporter.shareHandoverPdf(context, recent, authorityConfig)
                                        res.onFailure { err ->
                                            onFeedbackMessage(err.message ?: "Unable to share handover PDF.")
                                        }
                                    },
                                    shape = RectangleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share PDF")
                                }
                            }
                        }
                    }
                }
            }

            if (todayPendingPayments.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "All Today's Collections Handed Over",
                        subtitle = "No unsettled field payments remain for ${officer.fullName} today (${officer.assignedZone}). Any new payments recorded today will appear here for close-out.",
                        icon = Icons.Filled.AccountBalanceWallet
                    )
                }
            } else {
                // Step 1: Today's Unsettled Collections Summary
                item {
                    FormStepCard(
                        stepNumber = "1",
                        title = "Today's Unsettled Collections",
                        subtitle = "${todayPendingPayments.size} payment(s) awaiting close-out · ${officer.assignedZone}"
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "EXPECTED TOTAL",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${todayPendingPayments.size} unsettled receipt(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = Formatters.formatMoney(expectedTotalCents, authorityConfig),
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MethodBreakdownRow(
                                icon = Icons.Filled.Payments,
                                label = "Physical Cash",
                                count = todayPendingPayments.count { it.methodEnum() == PaymentMethod.CASH },
                                amountCents = cashExpectedCents,
                                config = authorityConfig
                            )
                            MethodBreakdownRow(
                                icon = Icons.Filled.Description,
                                label = "Checks / Money Orders",
                                count = todayPendingPayments.count { it.methodEnum() == PaymentMethod.CHECK },
                                amountCents = checkTotalCents,
                                config = authorityConfig
                            )
                            MethodBreakdownRow(
                                icon = Icons.Filled.AccountBalance,
                                label = "Bank Transfers",
                                count = todayPendingPayments.count { it.methodEnum() == PaymentMethod.BANK_TRANSFER },
                                amountCents = bankTotalCents,
                                config = authorityConfig
                            )
                            MethodBreakdownRow(
                                icon = Icons.Filled.CreditCard,
                                label = "POS External Slips",
                                count = todayPendingPayments.count { it.methodEnum() == PaymentMethod.POS_EXTERNAL },
                                amountCents = posTotalCents,
                                config = authorityConfig
                            )
                        }

                        if (pendingSyncPaymentsCount > 0) {
                            val c = CivicTheme.colors
                            Surface(
                                color = c.pendingBg,
                                shape = RectangleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Includes $pendingSyncPaymentsCount offline Pending Sync payment(s). Handover records them safely until device sync completes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.pendingFg,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // Step 2: Cash Count & Receiver Details
                item {
                    FormStepCard(
                        stepNumber = "2",
                        title = "Cash Count & Receiver Sign-Off",
                        subtitle = "Count physical cash in drawer/pouch and record recipient"
                    ) {
                        OutlinedTextField(
                            value = declaredCashText,
                            onValueChange = {
                                cashEditedManually = true
                                declaredCashText = it
                                formError = null
                            },
                            label = { Text("Declared Cash Counted (${authorityConfig.currencySymbol})") },
                            placeholder = { Text("0.00") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            isError = parsedDeclaredCashCents == null,
                            supportingText = {
                                Text("Expected physical cash: ${Formatters.formatMoney(cashExpectedCents, authorityConfig)}")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("handover_cash_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = {
                                    cashEditedManually = true
                                    declaredCashText = formatInputAmount(cashExpectedCents)
                                    formError = null
                                },
                                label = {
                                    Text("Exact Cash (${Formatters.formatMoney(cashExpectedCents, authorityConfig)})")
                                },
                                shape = RectangleShape,
                                modifier = Modifier.testTag("handover_exact_cash_chip")
                            )
                            if (parsedDeclaredCashCents != null) {
                                VariancePill(varianceCents = varianceCents, config = authorityConfig)
                            }
                        }

                        Text(
                            text = "Receiving Desk / Role",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HandoverReceiverRole.entries.forEach { role ->
                                val selected = receiverRole == role
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        receiverRole = role
                                        formError = null
                                    },
                                    label = { Text(role.displayName) },
                                    shape = RectangleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("handover_role_${role.name}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = receiverName,
                            onValueChange = {
                                receiverName = it
                                formError = null
                            },
                            label = { Text("Handover To (Cashier / Supervisor / Bank)") },
                            placeholder = { Text("e.g. Treasury Desk A") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("handover_receiver_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Treasury Desk A", "Central Safe Vault", "Shift Supervisor").forEach { preset ->
                                AssistChip(
                                    onClick = {
                                        receiverName = preset
                                        formError = null
                                    },
                                    label = { Text(preset) },
                                    shape = RectangleShape
                                )
                            }
                        }

                        OutlinedTextField(
                            value = depositReference,
                            onValueChange = {
                                depositReference = it
                                formError = null
                            },
                            label = { Text("Deposit Slip / Seal Bag Ref (Optional)") },
                            placeholder = { Text("e.g. BAG-204 / DEP-8831") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("handover_ref_input")
                        )

                        OutlinedTextField(
                            value = notes,
                            onValueChange = {
                                notes = it
                                formError = null
                            },
                            label = {
                                Text(
                                    if (varianceCents != 0L) {
                                        "Variance Explanation (Required)"
                                    } else {
                                        "Audit / Handover Notes (Optional)"
                                    }
                                )
                            },
                            placeholder = {
                                Text(
                                    if (varianceCents != 0L) {
                                        "Explain cash short or overage (min 5 characters)"
                                    } else {
                                        "Any pouch seal, check bundle, or shift notes"
                                    }
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            isError = varianceCents != 0L && notes.trim().length < 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("handover_notes_input")
                        )

                        if (formError != null) {
                            ErrorStateCard(formError!!)
                        }

                        Button(
                            onClick = {
                                val cashCents = parsedDeclaredCashCents
                                when {
                                    cashCents == null ->
                                        formError = "Enter a valid non-negative cash amount counted."
                                    receiverName.trim().length < 2 ->
                                        formError = "Enter the receiving cashier, supervisor, or bank desk name."
                                    (cashCents - cashExpectedCents) != 0L && notes.trim().length < 5 ->
                                        formError = "Cash variance detected. Add an explanation note (min 5 characters)."
                                    else -> {
                                        formError = null
                                        showConfirmDialog = true
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("handover_review_button")
                        ) {
                            Text(
                                text = "Review & Submit Handover (${Formatters.formatMoney(declaredTotalCents, authorityConfig)})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Handover History Section
            item {
                SectionHeader(
                    title = "Handover History",
                    subtitle = "Submitted daily close-out slips in ${officer.assignedZone}"
                )
            }

            when (handoversState) {
                is UiState.Loading -> {
                    item { LoadingStateBox("Loading handover records...") }
                }
                is UiState.Error -> {
                    item { ErrorStateCard(handoversState.message) }
                }
                is UiState.Success -> {
                    val handovers = handoversState.data
                    if (handovers.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Handovers Submitted Yet",
                                subtitle = "Completed end-of-day collection handovers will appear here with printable PDF slips.",
                                icon = Icons.Filled.Description
                            )
                        }
                    } else {
                        items(handovers, key = { it.id }) { handover ->
                            HandoverHistoryCard(
                                handover = handover,
                                authorityConfig = authorityConfig,
                                onPrint = {
                                    val act = context.findActivity()
                                    if (act != null) {
                                        ReceiptExporter.printHandover(act, handover, authorityConfig)
                                    } else {
                                        onFeedbackMessage("Unable to open print preview from this view.")
                                    }
                                },
                                onShare = {
                                    val res = ReceiptExporter.shareHandoverPdf(context, handover, authorityConfig)
                                    res.onFailure { err ->
                                        onFeedbackMessage(err.message ?: "Unable to share handover slip.")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MethodBreakdownRow(
    icon: ImageVector,
    label: String,
    count: Int,
    amountCents: Long,
    config: AuthorityConfig
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RectangleShape,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$label ($count)",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = Formatters.formatMoney(amountCents, config),
            fontFamily = JetBrainsMono,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun VariancePill(varianceCents: Long, config: AuthorityConfig) {
    val c = CivicTheme.colors
    val (bg, fg, label) = when {
        varianceCents == 0L -> Triple(c.confirmedBg, c.confirmedFg, "Exact Match")
        varianceCents < 0L -> Triple(
            c.overdueBg,
            c.overdueFg,
            "Short -${Formatters.formatMoney(abs(varianceCents), config)}"
        )
        else -> Triple(
            c.pendingBg,
            c.pendingFg,
            "Over +${Formatters.formatMoney(varianceCents, config)}"
        )
    }
    StatusPill(label = label, backgroundColor = bg, contentColor = fg)
}

@Composable
private fun HandoverKeyValueRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = if (emphasize) JetBrainsMono else null,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.SemiBold,
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun HandoverHistoryCard(
    handover: CollectionHandoverEntity,
    authorityConfig: AuthorityConfig,
    onPrint: () -> Unit,
    onShare: () -> Unit
) {
    OutlinedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("handover_card_${handover.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = handover.handoverNumber,
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        PaymentSyncPill(syncStatus = handover.syncEnum())
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${handover.receiverName} · ${handover.receiverRoleEnum().displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${handover.officerName} · ${Formatters.formatDateTime(handover.handedOverAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatMoney(handover.declaredTotalCents, authorityConfig),
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    VariancePill(varianceCents = handover.varianceCents, config = authorityConfig)
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HandoverKeyValueRow(
                        label = "Payments Settled",
                        value = "${handover.paymentCount} receipt(s)"
                    )
                    HandoverKeyValueRow(
                        label = "Cash (Expected / Counted)",
                        value = "${Formatters.formatMoney(handover.cashTotalCents, authorityConfig)} / ${Formatters.formatMoney(handover.declaredCashCents, authorityConfig)}"
                    )
                    val nonCashTotal = handover.checkTotalCents + handover.bankTransferTotalCents + handover.posTotalCents
                    if (nonCashTotal > 0L) {
                        HandoverKeyValueRow(
                            label = "Check / Bank / POS",
                            value = Formatters.formatMoney(nonCashTotal, authorityConfig)
                        )
                    }
                    if (handover.depositReference.isNotBlank()) {
                        HandoverKeyValueRow("Reference", handover.depositReference)
                    }
                    if (handover.notes.isNotBlank()) {
                        HandoverKeyValueRow("Notes", handover.notes)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onPrint,
                    shape = RectangleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("handover_print_${handover.id}")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print")
                }
                OutlinedButton(
                    onClick = onShare,
                    shape = RectangleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("handover_share_${handover.id}")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PDF")
                }
            }
        }
    }
}

private fun formatInputAmount(cents: Long): String =
    String.format(Locale.US, "%.2f", cents / 100.0)

private fun parseNonNegativeCurrencyInputToCents(raw: String): Long? {
    val sanitized = raw.trim().replace(",", "")
    if (sanitized.isEmpty()) return null
    val parsed = sanitized.toDoubleOrNull() ?: return null
    if (parsed < 0.0 || parsed > 10_000_000.0) return null
    return (parsed * 100.0).roundToLong()
}

private fun formatVarianceText(varianceCents: Long, config: AuthorityConfig): String = when {
    varianceCents == 0L -> "Exact Match (${Formatters.formatMoney(0L, config)})"
    varianceCents < 0L -> "Short -${Formatters.formatMoney(abs(varianceCents), config)}"
    else -> "Over +${Formatters.formatMoney(varianceCents, config)}"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
