package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuthorityConfig
import com.example.data.model.OfficerProfile
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.OfflinePendingBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PaleGreen
import com.example.ui.viewmodel.DashboardSummary
import com.example.ui.viewmodel.UiState
import com.example.util.Formatters

@Composable
fun DashboardScreen(
    officer: OfficerProfile,
    authorityConfig: AuthorityConfig,
    dashboardState: UiState<DashboardSummary>,
    isOfflineMode: Boolean,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onFindTaxpayer: () -> Unit,
    onAddTaxpayer: () -> Unit,
    onScanQr: () -> Unit,
    onDirectPay: () -> Unit,
    onCreateInvoice: () -> Unit,
    onViewTaxRates: () -> Unit,
    onOpenInvoicesTab: () -> Unit,
    onHandOverCollection: () -> Unit
) {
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
            when (dashboardState) {
                is UiState.Loading -> {
                    item { LoadingStateBox("Loading today's field ledger...") }
                }

                is UiState.Error -> {
                    item { ErrorStateCard(dashboardState.message) }
                }

                is UiState.Success -> {
                    val summary = dashboardState.data

                    item {
                        OfflinePendingBanner(
                            isOfflineMode = isOfflineMode,
                            pendingSyncCount = summary.pendingSyncCount,
                            isSyncing = isSyncing,
                            onSyncNow = onSyncNow
                        )
                    }

                    // Today's Collections Hero Card
                    item {
                        val c = CivicTheme.colors
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.extraLarge)
                                .background(
                                    brush = Brush.linearGradient(
                                        colors = listOf(c.heroStart, c.heroEnd)
                                    )
                                )
                                .drawBehind {
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.06f),
                                        radius = size.height * 0.85f,
                                        center = Offset(size.width * 0.92f, size.height * 0.15f)
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.04f),
                                        radius = size.height * 0.55f,
                                        center = Offset(size.width * 0.72f, size.height * 0.95f)
                                    )
                                }
                                .padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "TODAY'S COLLECTIONS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PaleGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (summary.pendingSyncCount > 0) {
                                            Surface(
                                                color = c.pendingBg,
                                                shape = RectangleShape
                                            ) {
                                                Text(
                                                    text = "${summary.pendingSyncCount} Pending",
                                                    color = c.pendingFg,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            color = Color.White.copy(alpha = 0.15f),
                                            shape = RectangleShape
                                        ) {
                                            Text(
                                                text = "Manual/Demo",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = Formatters.formatMoney(summary.todayCollectedCents, authorityConfig),
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = "${summary.todayPaymentsCount} payment(s) today · ${officer.assignedZone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PaleGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // KPI Pair: Outstanding & Overdue
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                onClick = onOpenInvoicesTab,
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("kpi_outstanding_card")
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Outstanding",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = Formatters.formatMoney(summary.outstandingBalanceCents, authorityConfig),
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${summary.outstandingInvoicesCount} open invoice(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            val hasOverdue = summary.overdueInvoicesCount > 0
                            val c = CivicTheme.colors
                            Card(
                                onClick = onOpenInvoicesTab,
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (hasOverdue) c.overdueBg else c.confirmedBg.copy(alpha = 0.8f)
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (hasOverdue) c.overdueFg.copy(alpha = 0.25f) else c.confirmedFg.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("kpi_overdue_card")
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Overdue",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (hasOverdue) c.overdueFg else c.confirmedFg
                                        )
                                        Icon(
                                            imageVector = if (hasOverdue) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = if (hasOverdue) c.overdueFg else c.confirmedFg,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "${summary.overdueInvoicesCount}",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hasOverdue) c.overdueFg else c.confirmedFg
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (hasOverdue) "Follow-up needed" else "All current",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasOverdue) c.overdueFg else c.confirmedFg
                                    )
                                }
                            }
                        }
                    }

                    // Icon-First Quick Field Action Tiles
                    item {
                        SectionHeader(
                            title = "Quick Actions",
                            actionLabel = "Tax Rates",
                            onActionClick = onViewTaxRates
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickActionTile(
                                    title = "Find Taxpayer",
                                    subtitle = "Name, TIN or phone",
                                    icon = Icons.Filled.Search,
                                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    onClick = onFindTaxpayer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dash_find_taxpayer_button")
                                )
                                QuickActionTile(
                                    title = "Scan QR",
                                    subtitle = "Instant tag lookup",
                                    icon = Icons.Filled.QrCodeScanner,
                                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                    onClick = onScanQr,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dash_scan_qr_button")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickActionTile(
                                    title = "Hotel & Lodge Tax",
                                    subtitle = "Simplified collection",
                                    icon = Icons.Filled.Payments,
                                    iconBg = MaterialTheme.colorScheme.primary,
                                    iconTint = MaterialTheme.colorScheme.onPrimary,
                                    onClick = onDirectPay,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dash_direct_pay_button")
                                )
                                QuickActionTile(
                                    title = "New Invoice",
                                    subtitle = "Issue itemized bill",
                                    icon = Icons.Filled.AddCircle,
                                    iconBg = CivicTheme.colors.pendingBg,
                                    iconTint = CivicTheme.colors.pendingFg,
                                    onClick = onCreateInvoice,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dash_create_invoice_button")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickActionTile(
                                    title = "Add Taxpayer",
                                    subtitle = "Register & issue TIN",
                                    icon = Icons.Filled.PersonAdd,
                                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = onAddTaxpayer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dash_add_taxpayer_button")
                                )
                                QuickActionTile(
                                    title = "Tax Rates",
                                    subtitle = "View fee schedule",
                                    icon = Icons.Filled.Lock,
                                    iconBg = MaterialTheme.colorScheme.surfaceVariant,
                                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    onClick = onViewTaxRates,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dash_tax_rates_button")
                                )
                            }
                        }
                    }

                    // End-of-Day Collection Handover Card
                    item {
                        val hasPendingHandover = summary.todayPendingHandoverCount > 0
                        OutlinedCard(
                            onClick = onHandOverCollection,
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (hasPendingHandover) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (hasPendingHandover) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dash_handover_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (hasPendingHandover) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                                    shape = RectangleShape,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = if (hasPendingHandover) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "End-of-Day Handover",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hasPendingHandover) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (hasPendingHandover) {
                                            "${summary.todayPendingHandoverCount} payment(s) · ${Formatters.formatMoney(summary.todayPendingHandoverCents, authorityConfig)} ready"
                                        } else {
                                            "All today's collections handed over"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasPendingHandover) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (hasPendingHandover) {
                                    Button(
                                        onClick = onHandOverCollection,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dash_handover_button")
                                    ) {
                                        Text("Hand Over")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = onHandOverCollection,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dash_handover_button")
                                    ) {
                                        Text("History")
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

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 76.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = iconBg,
                shape = RectangleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
