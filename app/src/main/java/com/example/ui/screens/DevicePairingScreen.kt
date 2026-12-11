package com.example.ui.screens

import android.os.Build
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SecureSessionPreferences
import com.example.data.remote.ApiClient
import com.example.data.remote.PairRequestPayload
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DevicePairingScreen(
    onPairingApproved: (deviceId: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionPrefs = remember { SecureSessionPreferences(context) }
    val apiService = remember { ApiClient.getApiService(context) }

    var pairingCode by remember { mutableStateOf<String?>(null) }
    var pairingStatus by remember { mutableStateOf("Initializing...") }
    var isPolling by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun requestNewPairingCode() {
        scope.launch {
            try {
                pairingStatus = "Requesting 6-digit pairing code..."
                errorMessage = null
                val payload = PairRequestPayload(
                    device_type = "android_pos",
                    imei = "358921090123456",
                    model = Build.MODEL,
                    manufacturer = Build.MANUFACTURER,
                    android_version = Build.VERSION.RELEASE
                )
                val resp = apiService.requestPairing(payload)
                if (resp.isSuccessful && resp.body() != null) {
                    val body = resp.body()!!
                    pairingCode = body.code
                    pairingStatus = "Pairing code active. Waiting for revenue admin approval..."
                    isPolling = true
                } else {
                    errorMessage = "Failed to request pairing code (${resp.code()})."
                }
            } catch (e: Exception) {
                errorMessage = e.message ?: "Unable to reach revenue office backend."
            }
        }
    }

    LaunchedEffect(Unit) {
        val existingDeviceId = sessionPrefs.getDeviceId()
        if (!existingDeviceId.isNullOrBlank()) {
            onPairingApproved(existingDeviceId)
        } else {
            requestNewPairingCode()
        }
    }

    // Polling effect
    LaunchedEffect(pairingCode, isPolling) {
        val code = pairingCode
        if (code != null && isPolling) {
            while (isPolling) {
                delay(4000L)
                try {
                    val statusResp = apiService.checkPairingStatus(code)
                    if (statusResp.isSuccessful && statusResp.body() != null) {
                        val body = statusResp.body()!!
                        when (body.status.lowercase()) {
                            "approved", "active" -> {
                                val devId = body.device_id ?: "dev_${code}"
                                sessionPrefs.setDeviceId(devId)
                                isPolling = false
                                pairingStatus = "Device approved and paired!"
                                onPairingApproved(devId)
                            }
                            "expired" -> {
                                isPolling = false
                                pairingStatus = "Pairing code expired. Please request a new code."
                            }
                            "rejected" -> {
                                isPolling = false
                                pairingStatus = "Pairing request rejected by administrator."
                            }
                            else -> {
                                pairingStatus = "Code $code: Waiting for admin approval in dashboard..."
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Ignore transient network polling failures
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )

                Text(
                    text = "Device Pairing Required",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "This POS handset must be approved by the Hoima City Council revenue administrator before processing field payments.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (pairingCode != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = pairingCode!!,
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            letterSpacing = 6.sp,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isPolling) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                    Text(
                        text = pairingStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = { requestNewPairingCode() },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Request New Pairing Code")
                }
            }
        }
    }
}
