package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DroneDossier
import com.example.data.model.UiState
import com.example.data.model.WorkspacePreset
import com.example.ui.components.ConciergeAndProtocolsPanel
import com.example.ui.theme.UltronAccentPresets
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated
import com.example.ui.theme.parseAccentColor

@Composable
fun MatrixAndSwarmScreen(
    activeWorkspaceName: String,
    workspacePresetsState: UiState<List<WorkspacePreset>>,
    droneDossiersState: UiState<List<DroneDossier>>,
    swarmBusy: Boolean,
    swarmError: String?,
    conciergeState: UiState<String>?,
    onActivatePreset: (WorkspacePreset) -> Unit,
    onCreatePreset: (String, String, String, Long, String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onLaunchSwarm: (String) -> Unit,
    onDeleteDossier: (String) -> Unit,
    onExecuteMacroProtocol: (String) -> Unit,
    onRunWebConcierge: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var showCreatePresetDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("matrix_swarm_toggle")
        ) {
            SegmentedButton(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                icon = { Icon(Icons.Filled.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("Matrix")
            }
            SegmentedButton(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                icon = { Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("Swarm")
            }
            SegmentedButton(
                selected = selectedSection == 2,
                onClick = { selectedSection = 2 },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                icon = { Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("Concierge")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (selectedSection) {
            0 -> WorkspaceMatrixSection(
                activeWorkspaceName = activeWorkspaceName,
                workspacePresetsState = workspacePresetsState,
                onActivatePreset = onActivatePreset,
                onOpenCreateDialog = { showCreatePresetDialog = true },
                onDeletePreset = onDeletePreset
            )
            1 -> DroneSwarmSection(
                droneDossiersState = droneDossiersState,
                swarmBusy = swarmBusy,
                swarmError = swarmError,
                onLaunchSwarm = onLaunchSwarm,
                onDeleteDossier = onDeleteDossier
            )
            else -> ConciergeAndProtocolsPanel(
                conciergeState = conciergeState,
                onExecuteMacroProtocol = onExecuteMacroProtocol,
                onRunWebConcierge = onRunWebConcierge
            )
        }
    }

    if (showCreatePresetDialog) {
        CreatePresetDialog(
            onDismiss = { showCreatePresetDialog = false },
            onSave = { name, hex, desc, mins, url ->
                onCreatePreset(name, hex, desc, mins, url)
                showCreatePresetDialog = false
            }
        )
    }
}

@Composable
private fun WorkspaceMatrixSection(
    activeWorkspaceName: String,
    workspacePresetsState: UiState<List<WorkspacePreset>>,
    onActivatePreset: (WorkspacePreset) -> Unit,
    onOpenCreateDialog: () -> Unit,
    onDeletePreset: (String) -> Unit
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "WORKSPACE ORCHESTRATOR",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Active: $activeWorkspaceName",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedButton(
                onClick = onOpenCreateDialog,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_workspace_preset_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Preset")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (workspacePresetsState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Text(
                    text = workspacePresetsState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            is UiState.Success -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(workspacePresetsState.data, key = { it.id }) { preset ->
                        val isActive = preset.name == activeWorkspaceName
                        val dotColor = parseAccentColor(preset.accentHex)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) dotColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${preset.modeKey} • ${preset.focusMinutes}m Chronos",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeletePreset(preset.id) },
                                        modifier = Modifier.testTag("delete_preset_${preset.id}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete preset",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (preset.description.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = preset.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onActivatePreset(preset) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("activate_preset_${preset.id}")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isActive) "Re-Engage" else "Engage")
                                    }

                                    preset.quickUrls.firstOrNull()?.let { url ->
                                        OutlinedButton(
                                            onClick = {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                runCatching { context.startActivity(intent) }
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Launch Link")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DroneSwarmSection(
    droneDossiersState: UiState<List<DroneDossier>>,
    swarmBusy: Boolean,
    swarmError: String?,
    onLaunchSwarm: (String) -> Unit,
    onDeleteDossier: (String) -> Unit
) {
    var targetQuery by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Text("SUB-ULTRON DRONE SWARM", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Parallel 3-unit reconnaissance: DRN-01 Tech, DRN-02 Strategy, DRN-03 Risk.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = targetQuery,
                onValueChange = { targetQuery = it },
                placeholder = { Text("Target topic or system to investigate…") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("swarm_target_input")
            )
            Button(
                onClick = {
                    onLaunchSwarm(targetQuery)
                    targetQuery = ""
                },
                enabled = !swarmBusy && targetQuery.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("launch_swarm_button")
            ) {
                if (swarmBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Deploy")
                }
            }
        }

        if (swarmBusy) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "DRN-01 • DRN-02 • DRN-03 executing parallel Gemini synthesis…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (!swarmError.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(swarmError, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(12.dp))

        when (droneDossiersState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Text(droneDossiersState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                if (droneDossiersState.data.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No Drone Swarm dossiers compiled yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(droneDossiersState.data, key = { it.id }) { dossier ->
                            DossierCard(
                                dossier = dossier,
                                onDelete = { onDeleteDossier(dossier.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DossierCard(
    dossier: DroneDossier,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dossier.targetQuery,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete dossier",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = UltronSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = dossier.executiveVerdict,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(10.dp)
                )
            }

            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Text("DRN-01 RECON", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(dossier.reconSummary, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text("DRN-02 STRATEGY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(dossier.economicSummary, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text("DRN-03 RISK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(dossier.architectureSummary, style = MaterialTheme.typography.bodyMedium)
            }

            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (expanded) "Collapse Drone Units" else "Inspect All 3 Drone Units")
            }
        }
    }
}

@Composable
private fun CreatePresetDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("30") }
    var quickUrl by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(UltronAccentPresets.first().hex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Workspace Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter { c -> c.isDigit() } },
                    label = { Text("Chronos Focus Minutes (5-240)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quickUrl,
                    onValueChange = { quickUrl = it },
                    label = { Text("Quick Launch URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Accent Hue", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UltronAccentPresets.forEach { opt ->
                        IconButton(
                            onClick = { selectedHex = opt.hex },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(opt.color)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = minutesText.toLongOrNull()?.coerceIn(5L, 240L) ?: 30L
                    onSave(name, selectedHex, description, mins, quickUrl)
                },
                enabled = name.isNotBlank()
            ) {
                Text("Save Preset")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
