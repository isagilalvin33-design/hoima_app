package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuthorityConfig
import com.example.data.model.InvoiceEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.OfficerProfile
import com.example.data.model.TaxRateBasis
import com.example.data.model.TaxTypeEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.InvoiceStatusPill
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.invoiceStatusAccentColor
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.UiState
import com.example.util.Formatters

@Composable
fun InvoicesScreen(
    authorityConfig: AuthorityConfig,
    invoicesState: UiState<List<InvoiceEntity>>,
    onCreateInvoice: () -> Unit,
    onDirectPay: () -> Unit,
    onViewTaxRates: () -> Unit,
    onOpenTaxpayer: (String) -> Unit,
    onRecordPayment: (InvoiceEntity) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Visible Quick Action Strip (Direct Pay + Read-Only Tax Rates)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onDirectPay,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("invoices_direct_pay_button")
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Direct Pay", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onViewTaxRates,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tax Rates", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            when (invoicesState) {
                is UiState.Loading -> LoadingStateBox("Loading district invoices...")
                is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(invoicesState.message) }
                is UiState.Success -> {
                    val counts = mapOf(
                        "ALL" to invoicesState.data.size,
                        "UNPAID" to invoicesState.data.count { it.status == "UNPAID" },
                        "PARTIAL" to invoicesState.data.count { it.status == "PARTIAL" },
                        "OVERDUE" to invoicesState.data.count { it.status == "OVERDUE" },
                        "PAID" to invoicesState.data.count { it.status == "PAID" }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            "ALL" to "All (${counts["ALL"] ?: 0})",
                            "OVERDUE" to "Overdue (${counts["OVERDUE"] ?: 0})",
                            "UNPAID" to "Unpaid (${counts["UNPAID"] ?: 0})",
                            "PARTIAL" to "Partial (${counts["PARTIAL"] ?: 0})",
                            "PAID" to "Paid (${counts["PAID"] ?: 0})"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedFilter == key,
                                onClick = { selectedFilter = key },
                                label = { Text(label) },
                                shape = RectangleShape,
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    val filtered = if (selectedFilter == "ALL") {
                        invoicesState.data
                    } else {
                        invoicesState.data.filter { it.status == selectedFilter }
                    }

                    if (filtered.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                title = "No Invoices in View",
                                subtitle = "Create a new invoice or record a Direct Pay collection.",
                                icon = Icons.Filled.ReceiptLong,
                                action = {
                                    Button(
                                        onClick = onCreateInvoice,
                                        shape = RectangleShape,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Create Invoice")
                                    }
                                }
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { invoice ->
                                val accent = invoiceStatusAccentColor(invoice.statusEnum())
                                OutlinedCard(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.outlinedCardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invoice_card_${invoice.id}")
                                ) {
                                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .fillMaxHeight()
                                                .background(accent)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    MonogramAvatar(name = invoice.taxpayerName, size = 38.dp)
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = invoice.invoiceNumber,
                                                            fontFamily = JetBrainsMono,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        Text(
                                                            text = invoice.taxpayerName,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${invoice.taxTypeCode} · ${invoice.taxTypeName}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                InvoiceStatusPill(status = invoice.statusEnum())
                                            }

                                            HorizontalDivider()

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column {
                                                    Text(
                                                        text = "Total: ${Formatters.formatMoney(invoice.totalAmountCents, authorityConfig)}",
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    Text(
                                                        text = "Due ${Formatters.formatDate(invoice.dueDateMillis)}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        text = "Remaining",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = Formatters.formatMoney(invoice.remainingCents, authorityConfig),
                                                        fontFamily = JetBrainsMono,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onOpenTaxpayer(invoice.taxpayerId) },
                                                    shape = MaterialTheme.shapes.medium,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                ) {
                                                    Text("Taxpayer")
                                                }
                                                if (invoice.statusEnum() != InvoiceStatus.PAID && invoice.remainingCents > 0L) {
                                                    Button(
                                                        onClick = { onRecordPayment(invoice) },
                                                        shape = MaterialTheme.shapes.medium,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("invoice_pay_${invoice.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Collect")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onCreateInvoice,
            shape = RectangleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("fab_new_invoice")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Create new invoice")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxScheduleBottomSheet(
    officer: OfficerProfile,
    authorityConfig: AuthorityConfig,
    taxTypes: List<TaxTypeEntity>,
    onAttemptRestrictedAction: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RectangleShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Authorized Tax & Fee Schedule", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${authorityConfig.ruleSetVersion} · ${authorityConfig.currencyCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = "READ-ONLY",
                    backgroundColor = CivicTheme.colors.neutralBg,
                    contentColor = CivicTheme.colors.neutralFg
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Officer ${officer.badgeNumber} permissions: Can issue invoices and record payments within ${officer.assignedZone}. Cannot edit tax rates or grant roles.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            taxTypes.forEach { tax ->
                OutlinedCard(
                    onClick = onAttemptRestrictedAction,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tax.code,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (tax.basisEnum() == TaxRateBasis.FLAT) {
                                    "Flat ${Formatters.formatMoney(tax.flatFeeCents, authorityConfig)}"
                                } else {
                                    "${tax.ratePercent}% of declared base"
                                },
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(text = tax.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = tax.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tax.adminFeeCents > 0L) {
                            Text(
                                text = "+ Admin Fee: ${Formatters.formatMoney(tax.adminFeeCents, authorityConfig)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
