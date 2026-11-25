package com.hub.dependabot.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hub.dependabot.data.DependabotRepository

@Composable
fun ConfigBuilderScreen() {
    val context = LocalContext.current
    val groups by DependabotRepository.groups.collectAsState()
    val updates by DependabotRepository.updates.collectAsState()

    // Generate live YAML configuration text
    val yamlContent = remember(groups, updates) {
        val sb = StringBuilder()
        sb.append("version: 2\n\n")
        sb.append("multi-ecosystem-groups:\n")
        groups.forEach { g ->
            sb.append("  ${g.id}:\n")
            sb.append("    schedule:\n")
            sb.append("      interval: \"${g.scheduleInterval}\"\n")
            if (g.assignees.isNotEmpty()) {
                sb.append("    assignees: ${g.assignees}\n")
            }
            if (g.labels.isNotEmpty()) {
                sb.append("    labels: ${g.labels}\n")
            }
            if (g.milestone != null) {
                sb.append("    milestone: ${g.milestone}\n")
            }
            sb.append("\n")
        }

        sb.append("updates:\n")
        updates.forEach { u ->
            sb.append("  - package-ecosystem: \"${u.packageEcosystem}\"\n")
            sb.append("    directory: \"${u.directory}\"\n")
            sb.append("    patterns: ${u.patterns}\n")
            if (u.additionalAssignees.isNotEmpty()) {
                sb.append("    assignees: ${u.additionalAssignees}\n")
            }
            if (u.additionalLabels.isNotEmpty()) {
                sb.append("    labels: ${u.additionalLabels}\n")
            }
            sb.append("    multi-ecosystem-group: \"${u.multiEcosystemGroup}\"\n\n")
        }
        sb.toString()
    }

    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "dependabot.yml Generator",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Live configuration generator for multi-ecosystem updates",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("dependabot.yml", yamlContent)
                    clipboard.setPrimaryClip(clip)
                    copied = true
                    Toast.makeText(context, "Copied to clipboard!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.testTag("copy_yaml_button")
            ) {
                Icon(
                    imageVector = if (copied) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (copied) "Copied" else "Copy YAML")
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Configuration Rules Reference:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "• Additive options: assignees & labels combine across group and ecosystem levels.\n• Group-only options: milestone, commit-message, target-branch can only be set at the group level.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }

        // YAML Code Display Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = yamlContent,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
