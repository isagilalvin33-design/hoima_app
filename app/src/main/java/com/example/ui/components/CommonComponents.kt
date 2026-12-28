package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.InvoiceStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSyncStatus
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MainText
import com.example.util.QrCodeHelper

@Composable
fun StatusPill(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = backgroundColor,
        shape = RectangleShape,
        modifier = modifier
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun InvoiceStatusPill(status: InvoiceStatus, modifier: Modifier = Modifier) {
    val c = CivicTheme.colors
    val (bg, fg, label) = when (status) {
        InvoiceStatus.PAID -> Triple(c.confirmedBg, c.confirmedFg, "PAID")
        InvoiceStatus.PARTIAL -> Triple(c.partialBg, c.partialFg, "PARTIAL")
        InvoiceStatus.UNPAID -> Triple(c.pendingBg, c.pendingFg, "UNPAID")
        InvoiceStatus.OVERDUE -> Triple(c.overdueBg, c.overdueFg, "OVERDUE")
    }
    StatusPill(label = label, backgroundColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun invoiceStatusAccentColor(status: InvoiceStatus): Color = when (status) {
    InvoiceStatus.PAID -> CivicTheme.colors.confirmedFg
    InvoiceStatus.PARTIAL -> CivicTheme.colors.partialFg
    InvoiceStatus.UNPAID -> CivicTheme.colors.pendingFg
    InvoiceStatus.OVERDUE -> CivicTheme.colors.overdueFg
}

@Composable
fun PaymentSyncPill(syncStatus: PaymentSyncStatus, modifier: Modifier = Modifier) {
    val c = CivicTheme.colors
    val (bg, fg, label) = when (syncStatus) {
        PaymentSyncStatus.CONFIRMED -> Triple(c.confirmedBg, c.confirmedFg, "CONFIRMED")
        PaymentSyncStatus.PENDING_SYNC -> Triple(c.pendingBg, c.pendingFg, "PENDING SYNC")
    }
    StatusPill(label = label, backgroundColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun MonogramAvatar(
    name: String,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val initials = remember(name) {
        name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "CT" }
    }
    Surface(
        color = containerColor,
        shape = RectangleShape,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
fun DemoManualModeNotice(
    modifier: Modifier = Modifier,
    text: String = "Manual / Demo Payment Flow — No live payment provider configured."
) {
    val c = CivicTheme.colors
    Surface(
        color = c.pendingBg.copy(alpha = if (c.isDark) 0.92f else 0.72f),
        shape = RectangleShape,
        border = BorderStroke(1.dp, c.pendingFg.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Demo manual mode notice",
                tint = c.pendingFg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = c.pendingFg,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun OfflinePendingBanner(
    isOfflineMode: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isOfflineMode && pendingSyncCount == 0 && !com.example.data.remote.ApiClient.isConfigured) return

    val c = CivicTheme.colors
    val bg = if (isOfflineMode) c.pendingBg else c.partialBg
    val fg = if (isOfflineMode) c.pendingFg else c.partialFg

    Surface(
        color = bg,
        shape = RectangleShape,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = fg.copy(alpha = 0.12f),
                shape = RectangleShape,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isOfflineMode) Icons.Filled.CloudOff else Icons.Filled.Sync,
                        contentDescription = if (isOfflineMode) "Offline mode active" else "Pending sync",
                        tint = fg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isOfflineMode) {
                        "Offline Field Mode"
                    } else {
                        "$pendingSyncCount Payment(s) Ready to Sync"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = fg
                )
                Text(
                    text = if (isOfflineMode) {
                        "Saved locally as Pending Sync ($pendingSyncCount queued)."
                    } else {
                        "Tap Sync Now to send records and get dashboard updates."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = fg
                )
            }
            if (!isOfflineMode && (pendingSyncCount > 0 || com.example.data.remote.ApiClient.isConfigured)) {
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onSyncNow,
                    enabled = !isSyncing,
                    shape = RectangleShape,
                    border = BorderStroke(1.dp, fg),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = fg),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sync_pending_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Sync Now")
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                modifier = Modifier.height(48.dp)
            ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun FormStepCard(
    stepNumber: String,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RectangleShape,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stepNumber,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun PaymentMethodSelectorGrid(
    selectedMethod: PaymentMethod,
    onSelectMethod: (PaymentMethod) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PaymentMethod.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { method ->
                    val selected = selectedMethod == method
                    val icon = when (method) {
                        PaymentMethod.CASH -> Icons.Filled.Payments
                        PaymentMethod.MOBILE_MONEY -> Icons.Filled.Payments
                        PaymentMethod.CHECK -> Icons.Filled.Description
                        PaymentMethod.BANK_TRANSFER -> Icons.Filled.AccountBalance
                        PaymentMethod.POS_EXTERNAL -> Icons.Filled.CreditCard
                    }
                    Surface(
                        onClick = { onSelectMethod(method) },
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("${tagPrefix}_${method.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = method.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingStateBox(
    message: String = "Loading field records...",
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Filled.Inbox,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(CivicTheme.colors.neutralBg, RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CivicTheme.colors.neutralFg,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    modifier: Modifier = Modifier
) {
    val c = CivicTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = c.overdueBg),
        border = BorderStroke(1.dp, c.overdueFg.copy(alpha = 0.3f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = "Error",
                tint = c.overdueFg
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = c.overdueFg
            )
        }
    }
}

@Composable
fun QrCodeImage(
    payload: String,
    size: Dp = 140.dp,
    contentDescription: String = "QR verification code",
    modifier: Modifier = Modifier
) {
    val bitmap = remember(payload) { QrCodeHelper.generateQrBitmap(payload, 360) }
    Surface(
        color = Color.White,
        shape = RectangleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    modifier = Modifier.size(size)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = payload,
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.labelSmall,
                color = MainText,
                textAlign = TextAlign.Center
            )
        }
    }
}
