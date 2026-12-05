package com.hub.dependabot.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.hub.dependabot.data.NexusMiningApi
import kotlinx.coroutines.launch

@Composable
fun NexusMiningScreen() {
    var baseUrl by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("Not connected") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runRequest(action: suspend () -> String) {
        if (busy) return
        busy = true
        result = "Connecting to NEXUS…"
        scope.launch {
            try {
                result = action()
            } catch (error: Exception) {
                result = "REQUEST FAILED\n${error.message ?: error.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("◈ NEXUS MINING CONTROL", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Authenticated Axis → Defi gateway. Use the private HTTPS URL published by Tailscale Serve.",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Private HTTPS gateway URL") },
                singleLine = true,
                placeholder = { Text("https://your-node.tailnet.ts.net") }
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("NEXUS bearer token") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
            Button(
                onClick = { runRequest { NexusMiningApi.netsecStatus(baseUrl, token) } },
                enabled = !busy && baseUrl.isNotBlank() && token.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("VERIFY SECURE GATEWAY") }
            Button(
                onClick = { runRequest { NexusMiningApi.miningProfiles(baseUrl, token) } },
                enabled = !busy && baseUrl.isNotBlank() && token.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("LOAD COMPUTATION PROFILES") }
            Button(
                onClick = { runRequest { NexusMiningApi.runArxRoundtrip(baseUrl, token) } },
                enabled = !busy && baseUrl.isNotBlank() && token.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("RUN BIDIRECTIONAL ARX VERIFICATION") }
            Button(
                onClick = { runRequest { NexusMiningApi.solveHccgnCycle(baseUrl, token) } },
                enabled = !busy && baseUrl.isNotBlank() && token.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("SOLVE + VERIFY HCCGN CYCLE") }
            if (busy) {
                CircularProgressIndicator()
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("GATEWAY RESPONSE", style = MaterialTheme.typography.titleSmall)
            Text(result, style = MaterialTheme.typography.bodySmall)
            Text(
                "ARX verifies exact reversible-state reconstruction. HCCGN returns a closed Hamiltonian cycle with independent graph validation. Neither response is represented as an external pool share.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
