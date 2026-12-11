package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.OfficerProfile
import com.example.data.model.TaxpayerEntity
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FormStepCard
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.launch

@Composable
fun CreateTaxpayerScreen(
    officer: OfficerProfile,
    onSubmitTaxpayer: suspend (
        name: String,
        businessOrProperty: String,
        phone: String,
        email: String,
        address: String,
        customAccountNumber: String
    ) -> Result<TaxpayerEntity>,
    onTaxpayerCreated: (TaxpayerEntity) -> Unit
) {
    val scope = rememberCoroutineScope()

    var nameInput by rememberSaveable { mutableStateOf("") }
    var businessInput by rememberSaveable { mutableStateOf("") }
    var accountInput by rememberSaveable { mutableStateOf("") }
    var phoneInput by rememberSaveable { mutableStateOf("") }
    var emailInput by rememberSaveable { mutableStateOf("") }
    var addressInput by rememberSaveable { mutableStateOf("") }

    var validationError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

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
            // Step 1: Identity & Business/Property
            FormStepCard(
                stepNumber = "1",
                title = "Taxpayer & Account Identity",
                subtitle = "Registers a zone-scoped taxpayer profile & QR tag"
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        validationError = null
                    },
                    label = { Text("Full Name / Legal Entity *") },
                    placeholder = { Text("e.g., Samuel Mensah") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = RectangleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_taxpayer_name_input")
                )

                OutlinedTextField(
                    value = businessInput,
                    onValueChange = {
                        businessInput = it
                        validationError = null
                    },
                    label = { Text("Business, Market Stall, or Property *") },
                    placeholder = { Text("e.g., Mensah Hardware & Tools (Stall B-19)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = RectangleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_taxpayer_business_input")
                )

                OutlinedTextField(
                    value = accountInput,
                    onValueChange = {
                        accountInput = it
                        validationError = null
                    },
                    label = { Text("Account / TIN # (Optional)") },
                    placeholder = { Text("Leave blank to auto-generate TIN") },
                    supportingText = {
                        Text("If blank, a unique TIN & QR code will be generated automatically.")
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    shape = RectangleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_taxpayer_account_input")
                )

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RectangleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        val previewAcct = accountInput.trim().uppercase().ifEmpty { "AUTO-TIN" }
                        Text(
                            text = "QR Tag Preview: CIVICTAX:TP:$previewAcct",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Step 2: Contact & Jurisdiction
            FormStepCard(
                stepNumber = "2",
                title = "Contact & Location",
                subtitle = "Required for official receipts & notices"
            ) {
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = {
                        phoneInput = it
                        validationError = null
                    },
                    label = { Text("Phone Number *") },
                    placeholder = { Text("e.g., +1-555-0194") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RectangleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_taxpayer_phone_input")
                )

                OutlinedTextField(
                    value = emailInput,
                    onValueChange = {
                        emailInput = it
                        validationError = null
                    },
                    label = { Text("Email Address (Optional)") },
                    placeholder = { Text("e.g., samuel@example.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    shape = RectangleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_taxpayer_email_input")
                )

                OutlinedTextField(
                    value = addressInput,
                    onValueChange = {
                        addressInput = it
                        validationError = null
                    },
                    label = { Text("Physical Address / Stall Location *") },
                    placeholder = { Text("e.g., 42 Central Market Arcade") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    minLines = 2,
                    maxLines = 3,
                    shape = RectangleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_taxpayer_address_input")
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RectangleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Jurisdiction Zone: ${officer.assignedZone} (assigned to ${officer.badgeNumber})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (validationError != null) {
                ErrorStateCard(validationError!!)
            }

            Button(
                onClick = {
                    val trimmedName = nameInput.trim()
                    val trimmedBiz = businessInput.trim()
                    val trimmedPhone = phoneInput.trim()
                    val trimmedEmail = emailInput.trim()
                    val trimmedAddress = addressInput.trim()

                    when {
                        trimmedName.length < 2 ->
                            validationError = "Enter the taxpayer's full name or legal entity name."
                        trimmedBiz.length < 2 ->
                            validationError = "Enter the business name, stall, or property description."
                        trimmedPhone.length < 6 ->
                            validationError = "Enter a valid contact phone number."
                        trimmedEmail.isNotEmpty() && (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) ->
                            validationError = "Enter a valid email address or leave email blank."
                        trimmedAddress.length < 3 ->
                            validationError = "Enter the physical address or stall location."
                        else -> {
                            scope.launch {
                                isSubmitting = true
                                validationError = null
                                val res = onSubmitTaxpayer(
                                    nameInput,
                                    businessInput,
                                    phoneInput,
                                    emailInput,
                                    addressInput,
                                    accountInput
                                )
                                isSubmitting = false
                                res.fold(
                                    onSuccess = { created -> onTaxpayerCreated(created) },
                                    onFailure = { err ->
                                        validationError = err.message ?: "Unable to register taxpayer."
                                    }
                                )
                            }
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = RectangleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_create_taxpayer_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Register Taxpayer in ${officer.assignedZone.substringBefore(" —")}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
