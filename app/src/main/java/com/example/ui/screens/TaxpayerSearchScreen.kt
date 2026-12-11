package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.model.TaxpayerEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.UiState
import com.example.util.Formatters

@Composable
fun TaxpayerSearchScreen(
    officer: OfficerProfile,
    authorityConfig: AuthorityConfig,
    searchQuery: String,
    taxpayersState: UiState<List<TaxpayerEntity>>,
    invoicesState: UiState<List<InvoiceEntity>>,
    onSearchQueryChange: (String) -> Unit,
    onOpenQrScanner: () -> Unit,
    onAddTaxpayer: () -> Unit,
    onSelectTaxpayer: (String) -> Unit
) {
    val allInvoices = (invoicesState as? UiState.Success)?.data.orEmpty()
    var balanceFilter by rememberSaveable { mutableStateOf("ALL") }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Name, TIN/Account #, or phone") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("taxpayer_search_input")
                )

                FilledTonalButton(
                    onClick = onOpenQrScanner,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .height(56.dp)
                        .testTag("taxpayer_scan_qr_button")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan taxpayer QR code")
                    Spacer(Modifier.width(6.dp))
                    Text("QR")
                }
            }

            when (taxpayersState) {
                is UiState.Loading -> LoadingStateBox("Searching taxpayer directory...")
                is UiState.Error -> ErrorStateCard(taxpayersState.message)
                is UiState.Success -> {
                    val balancesById = taxpayersState.data.associate { tp ->
                        val due = allInvoices
                            .filter { it.taxpayerId == tp.id && it.statusEnum() != InvoiceStatus.PAID }
                            .sumOf { it.remainingCents }
                        tp.id to due
                    }
                    val dueCount = balancesById.values.count { it > 0L }
                    val clearCount = balancesById.values.count { it == 0L }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "All (${taxpayersState.data.size})",
                            "DUE" to "Balance Due ($dueCount)",
                            "CLEAR" to "Clear ($clearCount)"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = balanceFilter == key,
                                onClick = { balanceFilter = key },
                                label = { Text(label) },
                                shape = RectangleShape,
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    val displayed = taxpayersState.data.filter { tp ->
                        val due = balancesById[tp.id] ?: 0L
                        when (balanceFilter) {
                            "DUE" -> due > 0L
                            "CLEAR" -> due == 0L
                            else -> true
                        }
                    }

                    if (displayed.isEmpty()) {
                        EmptyStateCard(
                            title = "No Matching Taxpayers",
                            subtitle = if (searchQuery.isBlank()) {
                                "No taxpayer accounts match this filter in ${officer.assignedZone}."
                            } else {
                                "No taxpayer in your zone matched \"$searchQuery\". Try name, TIN, phone, or register a new taxpayer."
                            },
                            icon = Icons.Filled.PersonSearch,
                            action = {
                                Button(
                                    onClick = onAddTaxpayer,
                                    shape = RectangleShape,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("empty_add_taxpayer_button")
                                ) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Add Taxpayer")
                                }
                            }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(displayed, key = { it.id }) { taxpayer ->
                                val balanceCents = balancesById[taxpayer.id] ?: 0L

                                OutlinedCard(
                                    onClick = { onSelectTaxpayer(taxpayer.id) },
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.outlinedCardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("taxpayer_card_${taxpayer.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val c = CivicTheme.colors
                                        MonogramAvatar(
                                            name = taxpayer.name,
                                            size = 46.dp,
                                            containerColor = if (balanceCents > 0L) c.overdueBg else MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = if (balanceCents > 0L) c.overdueFg else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = taxpayer.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = taxpayer.businessOrProperty,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = taxpayer.accountNumber,
                                                    fontFamily = JetBrainsMono,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Phone,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text(
                                                        text = taxpayer.phone,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            if (balanceCents > 0L) {
                                                StatusPill(
                                                    label = "Due: ${Formatters.formatMoney(balanceCents, authorityConfig)}",
                                                    backgroundColor = c.overdueBg,
                                                    contentColor = c.overdueFg
                                                )
                                            } else {
                                                StatusPill(
                                                    label = "Balance Clear",
                                                    backgroundColor = c.confirmedBg,
                                                    contentColor = c.confirmedFg
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Open taxpayer details",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onAddTaxpayer,
            shape = RectangleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("fab_add_taxpayer")
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = "Add new taxpayer")
        }
    }
}
