package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkWifi
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceTelemetry
import com.example.data.model.MemoryNode
import com.example.data.model.UiState
import com.example.data.repository.EndpointHealthResult
import com.example.data.repository.PortProbeResult
import com.example.data.repository.UltronFirestoreRepository
import com.example.ui.components.NetworkReconPanel
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CerebroAndTelemetryScreen(
    memoryNodesState: UiState<List<MemoryNode>>,
    telemetry: DeviceTelemetry,
    endpointHealth: EndpointHealthResult?,
    sslReport: String?,
    portScanResults: List<PortProbeResult>,
    githubReport: String?,
    netBusy: Boolean,
    netError: String?,
    onAddMemoryNode: (String, String, String, String, Long) -> Unit,
    onDeleteMemoryNode: (String) -> Unit,
    onLinkMemoryNodes: (String, String) -> Unit,
    onCheckEndpointHealth: (String) -> Unit,
    onInspectSsl: (String) -> Unit,
    onScanPorts: (String) -> Unit,
    onInspectGitHub: (String) -> Unit,
    onRunChronosBriefing: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var linkSourceNode by remember { mutableStateOf<MemoryNode?>(null) }

    val nodes = (memoryNodesState as? UiState.Success)?.data.orEmpty()
    val filteredNodes = remember(nodes, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) nodes
        else nodes.filter { n ->
            n.label.lowercase().contains(q) ||
                n.category.lowercase().contains(q) ||
                n.details.lowercase().contains(q) ||
                n.tags.any { it.lowercase().contains(q) }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().testTag("cerebro_recon_toggle")
            ) {
                SegmentedButton(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Cerebro Graph")
                }
                SegmentedButton(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Telemetry & Recon")
                }
            }
        }

        if (selectedSection == 1) {
            item {
                TelemetryDiagnosticCard(
                    telemetry = telemetry,
                    onRunChronosBriefing = onRunChronosBriefing
                )
            }
            item {
                NetworkReconPanel(
                    endpointHealth = endpointHealth,
                    sslReport = sslReport,
                    portScanResults = portScanResults,
                    githubReport = githubReport,
                    netBusy = netBusy,
                    netError = netError,
                    onCheckEndpointHealth = onCheckEndpointHealth,
                    onInspectSsl = onInspectSsl,
                    onScanPorts = onScanPorts,
                    onInspectGitHub = onInspectGitHub
                )
            }
        } else {
            // CEREBRO KNOWLEDGE GRAPH VISUALIZATION
            item {
            Card(
                colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("PROJECT CEREBRO", style = MaterialTheme.typography.titleLarge)
                        }
                        OutlinedButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_memory_node_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Node")
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    val explicitEdges = nodes.sumOf { it.linkedNodeIds.size }
                    Text(
                        text = "${nodes.size} Nodes • $explicitEdges Explicit Edges • Active Synapse Mesh",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    CerebroGraphCanvas(nodes = nodes.take(12))

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Semantic search across memory nodes…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cerebro_search_input")
                    )
                }
            }
        }

        when (memoryNodesState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(memoryNodesState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                if (filteredNodes.isEmpty()) {
                    item {
                        Surface(
                            color = UltronSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No Cerebro nodes match. Ultron also auto-indexes key facts during conversations.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredNodes, key = { it.id }) { node ->
                        MemoryNodeCard(
                            node = node,
                            allNodes = nodes,
                            onLinkClick = { linkSourceNode = node },
                            onDelete = { onDeleteMemoryNode(node.id) }
                        )
                    }
                }
            }
        }
        }
    }

    if (showAddDialog) {
        AddMemoryNodeDialog(
            onDismiss = { showAddDialog = false },
            onSave = { label, cat, details, tags, imp ->
                onAddMemoryNode(label, cat, details, tags, imp)
                showAddDialog = false
            }
        )
    }

    linkSourceNode?.let { source ->
        val candidates = nodes.filter { it.id != source.id && it.id !in source.linkedNodeIds }
        AlertDialog(
            onDismissRequest = { linkSourceNode = null },
            title = { Text("Link \"${source.label}\" To…") },
            text = {
                if (candidates.isEmpty()) {
                    Text("Add another memory node first, or all existing nodes are already linked.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        candidates.take(6).forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    onLinkMemoryNodes(source.id, target.id)
                                    linkSourceNode = null
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("${target.label} (${target.category})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { linkSourceNode = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun TelemetryDiagnosticCard(
    telemetry: DeviceTelemetry,
    onRunChronosBriefing: () -> Unit
) {
    val ramRatio = if (telemetry.ramTotalMb > 0) {
        (telemetry.ramUsedMb.toFloat() / telemetry.ramTotalMb.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val storageUsed = (telemetry.storageTotalGb - telemetry.storageFreeGb).coerceAtLeast(0f)
    val storageRatio = if (telemetry.storageTotalGb > 0f) {
        (storageUsed / telemetry.storageTotalGb).coerceIn(0f, 1f)
    } else 0f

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
                Text("DEVICE TELEMETRY", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "UP ${telemetry.uptimeFormatted}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    icon = Icons.Filled.BatteryChargingFull,
                    title = "POWER",
                    value = "${telemetry.batteryPercent}%",
                    sub = "${"%.1f".format(telemetry.batteryTempC)}°C • ${if (telemetry.isCharging) "CHG" else "BAT"}",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    icon = Icons.Filled.NetworkWifi,
                    title = "UPLINK",
                    value = telemetry.networkType,
                    sub = "${telemetry.ipAddress} (${telemetry.linkSpeedMbps} Mbps)",
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("RAM", style = MaterialTheme.typography.labelMedium)
                    }
                    Text("${telemetry.ramUsedMb} / ${telemetry.ramTotalMb} MB", style = MaterialTheme.typography.labelSmall)
                }
                LinearProgressIndicator(progress = { ramRatio }, modifier = Modifier.fillMaxWidth())
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("STORAGE FREE", style = MaterialTheme.typography.labelMedium)
                    }
                    Text("${"%.1f".format(telemetry.storageFreeGb)} / ${"%.1f".format(telemetry.storageTotalGb)} GB", style = MaterialTheme.typography.labelSmall)
                }
                LinearProgressIndicator(progress = { storageRatio }, modifier = Modifier.fillMaxWidth())
            }

            Button(
                onClick = onRunChronosBriefing,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("chronos_briefing_button")
            ) {
                Text("Generate Chronos Predictive Briefing")
            }
        }
    }
}

@Composable
private fun MetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = UltronSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CerebroGraphCanvas(nodes: List<MemoryNode>) {
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Surface(
        color = UltronSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
    ) {
        if (nodes.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Knowledge Graph Empty • Add nodes to map neural links",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = minOf(size.width, size.height) * 0.36f
                val positions = nodes.indices.map { i ->
                    val angle = (2.0 * PI * i) / nodes.size
                    Offset(cx + (radius * cos(angle)).toFloat(), cy + (radius * sin(angle)).toFloat())
                }
                // Connect central hub + matching tags
                positions.forEach { pos ->
                    drawLine(
                        color = accent.copy(alpha = 0.32f),
                        start = Offset(cx, cy),
                        end = pos,
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
                for (i in nodes.indices) {
                    for (j in i + 1 until nodes.size) {
                        val explicitLink = nodes[j].id in nodes[i].linkedNodeIds || nodes[i].id in nodes[j].linkedNodeIds
                        val shared = nodes[i].tags.intersect(nodes[j].tags.toSet()).isNotEmpty() ||
                            nodes[i].category == nodes[j].category
                        if (explicitLink) {
                            drawLine(
                                color = accent.copy(alpha = 0.85f),
                                start = positions[i],
                                end = positions[j],
                                strokeWidth = 2.2.dp.toPx()
                            )
                        } else if (shared) {
                            drawLine(
                                color = secondary.copy(alpha = 0.25f),
                                start = positions[i],
                                end = positions[j],
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                }
                drawCircle(color = accent, radius = 9.dp.toPx(), center = Offset(cx, cy))
                positions.forEachIndexed { idx, pos ->
                    val imp = nodes[idx].importance.coerceIn(1L, 10L)
                    drawCircle(
                        color = if (imp >= 7) accent else secondary,
                        radius = (5f + imp * 0.6f).dp.toPx(),
                        center = pos
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryNodeCard(
    node: MemoryNode,
    allNodes: List<MemoryNode>,
    onLinkClick: () -> Unit,
    onDelete: () -> Unit
) {
    val linkedLabels = remember(node.linkedNodeIds, allNodes) {
        val byId = allNodes.associateBy { it.id }
        node.linkedNodeIds.mapNotNull { byId[it]?.label }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${node.category.uppercase()} • PRIORITY ${node.importance}/10",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(node.label, style = MaterialTheme.typography.titleMedium)
                }
                IconButton(onClick = onLinkClick, modifier = Modifier.testTag("link_node_${node.id}")) {
                    Icon(
                        Icons.Filled.Link,
                        contentDescription = "Link memory node",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete memory node",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (node.details.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = node.details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (linkedLabels.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Linked: ${linkedLabels.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (node.tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = node.tags.joinToString("  •  ") { "#$it" },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF00D4FF)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddMemoryNodeDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Long) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Fact") }
    var details by remember { mutableStateOf("") }
    var tagsCsv by remember { mutableStateOf("") }
    var importance by remember { mutableFloatStateOf(6f) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Cerebro Memory Node") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        UltronFirestoreRepository.ALLOWED_CATEGORIES.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    category = cat
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Details") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tagsCsv,
                    onValueChange = { tagsCsv = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Priority: ${importance.toInt()}/10", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = importance,
                    onValueChange = { importance = it },
                    valueRange = 1f..10f,
                    steps = 8
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, category, details, tagsCsv, importance.toLong()) },
                enabled = label.isNotBlank()
            ) {
                Text("Store Node")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
