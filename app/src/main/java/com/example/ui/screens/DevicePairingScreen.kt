package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.OfficerProfile
import com.example.data.repository.TaxCollectionRepository
import kotlinx.coroutines.launch

@Composable
fun DevicePairingScreen(repo: TaxCollectionRepository, officer: OfficerProfile, onSignOut: () -> Unit) {
    val scope = rememberCoroutineScope()
    val codeFlow = remember { repo.pairingCode(officer) }
    val code by codeFlow.collectAsStateWithLifecycle(initialValue = null)
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(action: suspend () -> Result<Unit>) {
        busy = true
        scope.launch {
            message = action().exceptionOrNull()?.message.orEmpty()
            busy = false
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Pair this device", style = MaterialTheme.typography.headlineSmall)
            code?.let {
                Text(it, style = MaterialTheme.typography.displayMedium)
                Text("Ask an administrator to approve this code on the dashboard within 15 minutes.")
                Button(onClick = { run { repo.checkPairing(officer) } }, enabled = !busy) { Text("Check approval") }
            }
            Button(onClick = { run { repo.requestPairing(officer) } }, enabled = !busy) {
                Text(if (code == null) "Get pairing code" else "Get a new code")
            }
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onSignOut) { Text("Sign out") }
        }
    }
}
