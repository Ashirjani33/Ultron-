package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.UiState
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConciergeAndProtocolsPanel(
    conciergeState: UiState<String>?,
    onExecuteMacroProtocol: (String) -> Unit,
    onRunWebConcierge: (String, String) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("PRICE_HUNT") }
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // VIBRANIUM MACRO PROTOCOLS
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("MACRO PROTOCOLS", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    text = "Chain HUD hue, SFX cue, Chronos timer, Sentry defense, and workstation relay in one tap.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "CODE" to "Protocol Code",
                        "AUDIT" to "Cyber Audit",
                        "CHILL" to "Chill Matrix",
                        "LOCKDOWN" to "Red Lockdown"
                    ).forEach { (key, label) ->
                        Button(
                            onClick = { onExecuteMacroProtocol(key) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("macro_${key.lowercase()}_button")
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }

        // BOUNTY PRICE HUNTER & FLIGHT INTEL CONCIERGE
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (mode == "FLIGHT_INTEL") Icons.Filled.FlightTakeoff else Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("WEB CONCIERGE", style = MaterialTheme.typography.titleLarge)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == "PRICE_HUNT",
                        onClick = { mode = "PRICE_HUNT" },
                        label = { Text("Price Hunter") }
                    )
                    FilterChip(
                        selected = mode == "FLIGHT_INTEL",
                        onClick = { mode = "FLIGHT_INTEL" },
                        label = { Text("Flight Finder") }
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            if (mode == "FLIGHT_INTEL") "e.g. DEL to DXB next month"
                            else "e.g. RTX 4070 laptop or Sony WH-1000XM5"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("concierge_query_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRunWebConcierge(mode, query) },
                        enabled = query.isNotBlank() && conciergeState !is UiState.Loading,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("concierge_analyze_button")
                    ) {
                        Text("Run Briefing")
                    }
                    OutlinedButton(
                        onClick = {
                            val encoded = Uri.encode(query.ifBlank { "weather" })
                            val targetUrl = if (mode == "FLIGHT_INTEL") {
                                "https://www.google.com/travel/flights?q=$encoded"
                            } else {
                                "https://www.google.com/search?tbm=shop&q=$encoded"
                            }
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))) }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("concierge_launch_web_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                }

                when (conciergeState) {
                    is UiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Compiling tactical market brief…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is UiState.Error -> {
                        Text(conciergeState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                    is UiState.Success -> {
                        Surface(
                            color = UltronSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(conciergeState.data, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                    }
                    null -> Unit
                }
            }
        }
    }
}
