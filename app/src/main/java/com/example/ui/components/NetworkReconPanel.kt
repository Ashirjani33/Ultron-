package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.EndpointHealthResult
import com.example.data.repository.PortProbeResult
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkReconPanel(
    endpointHealth: EndpointHealthResult?,
    sslReport: String?,
    portScanResults: List<PortProbeResult>,
    githubReport: String?,
    netBusy: Boolean,
    netError: String?,
    onCheckEndpointHealth: (String) -> Unit,
    onInspectSsl: (String) -> Unit,
    onScanPorts: (String) -> Unit,
    onInspectGitHub: (String) -> Unit
) {
    var targetInput by remember { mutableStateOf("github.com") }
    var repoSlug by remember { mutableStateOf("kotlin/kotlinx.coroutines") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // NETWORK AUDITOR & PORT SCANNER
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("NETWORK RECON", style = MaterialTheme.typography.titleLarge)
                    }
                    if (netBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }

                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it },
                    label = { Text("Host or URL (e.g. github.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("recon_target_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCheckEndpointHealth(targetInput) },
                        enabled = !netBusy && targetInput.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("recon_http_ping_button")
                    ) {
                        Text("HTTP")
                    }
                    OutlinedButton(
                        onClick = { onInspectSsl(targetInput) },
                        enabled = !netBusy && targetInput.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("recon_ssl_audit_button")
                    ) {
                        Text("SSL/TLS")
                    }
                    OutlinedButton(
                        onClick = { onScanPorts(targetInput) },
                        enabled = !netBusy && targetInput.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("recon_port_scan_button")
                    ) {
                        Text("Ports")
                    }
                }

                if (!netError.isNullOrBlank()) {
                    Text(netError, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }

                endpointHealth?.let { res ->
                    Surface(
                        color = UltronSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (res.ok) Color(0xFF00FF88).copy(alpha = 0.45f) else MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("HTTP ${res.statusCode} • ${res.latencyMs} ms", style = MaterialTheme.typography.titleSmall)
                            Text("Server: ${res.serverHeader} • ${res.payloadBytes} bytes", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                sslReport?.let { report ->
                    Surface(
                        color = UltronSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(report, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }

                if (portScanResults.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        portScanResults.forEach { p ->
                            Surface(
                                color = if (p.open) Color(0xFF00FF88).copy(alpha = 0.18f) else UltronSurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (p.open) Color(0xFF00FF88) else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = "${p.port} ${p.service}: ${if (p.open) "OPEN" else "CLOSED"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p.open) Color(0xFF00FF88) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // CLOUD WATCHTOWER (GITHUB)
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("CLOUD WATCHTOWER", style = MaterialTheme.typography.titleLarge)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = repoSlug,
                        onValueChange = { repoSlug = it },
                        label = { Text("GitHub owner/repo") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("watchtower_repo_input")
                    )
                    Button(
                        onClick = { onInspectGitHub(repoSlug) },
                        enabled = !netBusy && repoSlug.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("watchtower_query_button")
                    ) {
                        Text("Inspect")
                    }
                }

                githubReport?.let { rep ->
                    Surface(
                        color = UltronSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(rep, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }
    }
}
