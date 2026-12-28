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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.model.TaxRateBasis
import com.example.data.model.TaxTypeEntity
import com.example.data.model.TaxpayerEntity
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FormStepCard
import com.example.ui.theme.CivicTheme
import com.example.ui.theme.JetBrainsMono
import com.example.util.Formatters
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInvoiceScreen(
    preselectedTaxpayerId: String?,
    taxpayers: List<TaxpayerEntity>,
    taxTypes: List<TaxTypeEntity>,
    authorityConfig: AuthorityConfig,
    onSubmitInvoice: suspend (
        taxpayerId: String,
        taxTypeId: String,
        enteredBaseCents: Long,
        dueDateMillis: Long,
        notes: String
    ) -> Result<InvoiceEntity>,
    onInvoiceCreated: (InvoiceEntity) -> Unit
) {
    val scope = rememberCoroutineScope()
    val nowAnchor = remember { System.currentTimeMillis() }

    var selectedTaxpayerId by rememberSaveable { mutableStateOf(preselectedTaxpayerId ?: "") }
    var selectedTaxTypeId by rememberSaveable { mutableStateOf("") }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var dueDateMillis by rememberSaveable { mutableLongStateOf(nowAnchor + 14 * 86_400_000L) }
    var selectedDuePresetDays by rememberSaveable { mutableStateOf<Int?>(14) }
    var notesInput by rememberSaveable { mutableStateOf("") }

    var taxpayerExpanded by remember { mutableStateOf(false) }
    var taxTypeExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    var validationError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var createdInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }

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

    LaunchedEffect(selectedTaxType?.id) {
        val tt = selectedTaxType ?: return@LaunchedEffect
        if (tt.basisEnum() == TaxRateBasis.FLAT) {
            amountInput = Formatters.formatInputAmount(tt.flatFeeCents, authorityConfig)
        } else if (amountInput.isBlank()) {
            amountInput = "1000"
        }
    }

    val enteredBaseCents = Formatters.parseCurrencyInputToCents(amountInput)
    val breakdown = remember(selectedTaxType, enteredBaseCents) {
        val tt = selectedTaxType ?: return@remember null
        when (tt.basisEnum()) {
            TaxRateBasis.FLAT -> Formatters.calculateInvoiceBreakdown(tt.flatFeeCents, tt)
            TaxRateBasis.PERCENTAGE -> {
                val base = enteredBaseCents ?: return@remember null
                Formatters.calculateInvoiceBreakdown(base, tt)
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        dueDateMillis = it
                        selectedDuePresetDays = null
                    }
                    showDatePicker = false
                }) {
                    Text("Set Due Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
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
            if (createdInvoice != null) {
                val inv = createdInvoice!!
                val c = CivicTheme.colors
                Card(
                    colors = CardDefaults.cardColors(containerColor = c.confirmedBg),
                    border = BorderStroke(1.dp, c.confirmedFg.copy(alpha = 0.3f)),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = c.confirmedFg)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Invoice Issued: ${inv.invoiceNumber}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.confirmedFg
                            )
                        }
                        Text(
                            text = "${inv.taxpayerName} · ${inv.taxTypeName} · ${Formatters.formatMoney(inv.totalAmountCents, authorityConfig)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.confirmedFg
                        )
                        Button(
                            onClick = { onInvoiceCreated(inv) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_created_invoice_taxpayer")
                        ) {
                            Text("View Taxpayer & Record Payment")
                        }
                    }
                }
            }

            // Step 1: Taxpayer & Authorized Fee
            FormStepCard(
                stepNumber = "1",
                title = "Taxpayer & Authorized Tax Type"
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
                            .testTag("create_invoice_taxpayer_dropdown")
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
                            .testTag("create_invoice_taxtype_dropdown")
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
                                        val rateText = if (tt.basisEnum() == TaxRateBasis.FLAT) {
                                            "Fixed ${Formatters.formatMoney(tt.flatFeeCents, authorityConfig)}"
                                        } else {
                                            "${tt.ratePercent}% assessment"
                                        }
                                        Text(
                                            rateText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                onClick = {
                                    selectedTaxTypeId = tt.id
                                    taxTypeExpanded = false
                                    validationError = null
                                }
                            )
                        }
                    }
                }

                if (selectedTaxType != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            val ruleSummary = if (selectedTaxType.basisEnum() == TaxRateBasis.FLAT) {
                                "Fixed statutory fee (${Formatters.formatMoney(selectedTaxType.flatFeeCents, authorityConfig)}) — rate locked by Authority."
                            } else {
                                "Configured rate: ${selectedTaxType.ratePercent}% of declared taxable base — rate locked by Authority."
                            }
                            Text(text = ruleSummary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Step 2: Assessment & Due Date
            FormStepCard(
                stepNumber = "2",
                title = "Assessment & Due Date"
            ) {
                val isFlatFee = selectedTaxType?.basisEnum() == TaxRateBasis.FLAT
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        if (!isFlatFee) {
                            amountInput = it
                            validationError = null
                        }
                    },
                    readOnly = isFlatFee,
                    label = {
                        Text(
                            if (isFlatFee) {
                                "Configured Fee Amount (${authorityConfig.currencyCode})"
                            } else {
                                "Taxable Base Amount (${authorityConfig.currencyCode})"
                            }
                        )
                    },
                    supportingText = {
                        Text(
                            if (isFlatFee) {
                                "Pre-filled from read-only Authority fee schedule."
                            } else {
                                "Enter the taxpayer's declared taxable base to compute the levy."
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_invoice_amount_input")
                )

                Text("Due Date Presets", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0 to "Today",
                        7 to "+7 Days",
                        14 to "+14 Days",
                        30 to "+30 Days"
                    ).forEach { (days, label) ->
                        FilterChip(
                            selected = selectedDuePresetDays == days,
                            onClick = {
                                selectedDuePresetDays = days
                                dueDateMillis = nowAnchor + days * 86_400_000L
                            },
                            label = { Text(label) },
                            shape = RectangleShape,
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("create_invoice_due_date_button")
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Due Date: ${Formatters.formatDate(dueDateMillis)}")
                }

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("Field Assessment Notes (Optional)") },
                    shape = MaterialTheme.shapes.medium,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Step 3: Itemized Total Review
            FormStepCard(
                stepNumber = "3",
                title = "Itemized Invoice Review"
            ) {
                HorizontalDivider()
                if (breakdown == null || selectedTaxType == null) {
                    Text(
                        text = "Enter a valid positive amount to preview the itemized total.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (selectedTaxType.basisEnum() == TaxRateBasis.PERCENTAGE) {
                        ItemizedRow(
                            label = "Declared Base",
                            value = Formatters.formatMoney(breakdown.baseAmountCents, authorityConfig)
                        )
                        ItemizedRow(
                            label = "Calculated Tax (${selectedTaxType.ratePercent}%)",
                            value = Formatters.formatMoney(breakdown.calculatedTaxCents, authorityConfig)
                        )
                    } else {
                        ItemizedRow(
                            label = "Authorized Flat Fee (${selectedTaxType.code})",
                            value = Formatters.formatMoney(breakdown.calculatedTaxCents, authorityConfig)
                        )
                    }
                    ItemizedRow(
                        label = "Administrative Processing Fee",
                        value = Formatters.formatMoney(breakdown.adminFeeCents, authorityConfig)
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total Invoice Due", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = Formatters.formatMoney(breakdown.totalAmountCents, authorityConfig),
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (validationError != null) {
                ErrorStateCard(validationError!!)
            }

            Button(
                onClick = {
                    val tp = selectedTaxpayer
                    val tt = selectedTaxType
                    if (tp == null) {
                        validationError = "Please select a taxpayer account."
                        return@Button
                    }
                    if (tt == null) {
                        validationError = "Please select an authorized tax or fee type."
                        return@Button
                    }
                    val baseCents = if (tt.basisEnum() == TaxRateBasis.FLAT) {
                        tt.flatFeeCents
                    } else {
                        Formatters.parseCurrencyInputToCents(amountInput)
                    }
                    if (baseCents == null || baseCents <= 0L) {
                        validationError = "Enter a valid positive amount."
                        return@Button
                    }
                    scope.launch {
                        isSubmitting = true
                        validationError = null
                        val result = onSubmitInvoice(tp.id, tt.id, baseCents, dueDateMillis, notesInput)
                        result.fold(
                            onSuccess = { inv -> createdInvoice = inv },
                            onFailure = { err -> validationError = err.message ?: "Failed to create invoice." }
                        )
                        isSubmitting = false
                    }
                },
                enabled = !isSubmitting,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_create_invoice_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Confirm & Issue Invoice", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ItemizedRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
