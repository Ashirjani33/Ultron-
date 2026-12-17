package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.core.content.ContextCompat
import com.example.core.audio.RecordedMeeting
import com.example.data.model.UiState
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated
import java.io.File
import java.util.Locale

@Composable
fun ScribeAndFilePanel(
    isRecordingMeeting: Boolean,
    recordingSeconds: Long,
    savedMeetings: List<RecordedMeeting>,
    scribeAnalysisState: UiState<String>?,
    fileAnalysisState: UiState<String>?,
    onStartMeetingRecording: (String) -> Unit,
    onStopMeetingRecording: () -> Unit,
    onAnalyzeMeetingFile: (File) -> Unit,
    onDeleteMeetingFile: (File) -> Unit,
    onAnalyzePickedDocument: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    var meetingTitle by remember { mutableStateOf("") }
    var docAction by remember { mutableStateOf("SUMMARIZE") }
    var audioPermissionNote by remember { mutableStateOf<String?>(null) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            audioPermissionNote = null
            onStartMeetingRecording(meetingTitle)
        } else {
            audioPermissionNote = "Microphone permission is required for Black Box Scribe."
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onAnalyzePickedDocument(uri, docAction)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // BLACK BOX MEETING SCRIBE
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("BLACK BOX MEETING SCRIBE", style = MaterialTheme.typography.titleLarge)
                }

                OutlinedTextField(
                    value = meetingTitle,
                    onValueChange = { meetingTitle = it },
                    label = { Text("Briefing Title (e.g. Architecture Sync)") },
                    singleLine = true,
                    enabled = !isRecordingMeeting,
                    modifier = Modifier.fillMaxWidth().testTag("scribe_title_input")
                )

                if (isRecordingMeeting) {
                    val mins = recordingSeconds / 60L
                    val secs = recordingSeconds % 60L
                    Button(
                        onClick = onStopMeetingRecording,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("stop_scribe_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(String.format(Locale.US, "RECORDING %02d:%02d — STOP & SAVE", mins, secs))
                    }
                } else {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onStartMeetingRecording(meetingTitle)
                            else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("start_scribe_button")
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start Audio Capture")
                    }
                }

                if (!audioPermissionNote.isNullOrBlank()) {
                    Text(audioPermissionNote.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }

                savedMeetings.take(4).forEach { rec ->
                    Surface(
                        color = UltronSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${rec.timestampLabel} • ${rec.sizeKb} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AssistChip(
                                onClick = { onAnalyzeMeetingFile(rec.file) },
                                label = { Text("Debrief", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("analyze_meeting_${rec.file.name}")
                            )
                            IconButton(onClick = { onDeleteMeetingFile(rec.file) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete recording", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                AnalysisOutputBlock(state = scribeAnalysisState, loadingLabel = "Transcribing & extracting action items…")
            }
        }

        // UNIVERSAL FILE & CODE PROCESSOR
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("FILE & CODE PROCESSOR", style = MaterialTheme.typography.titleLarge)
                }

                Text(
                    text = "Select a PDF, source code (.py, .kt, .json, .js), or text dossier via Android Document Picker.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "SUMMARIZE" to "Summarize",
                        "CODE_REVIEW" to "Security Audit",
                        "EXPLAIN" to "Explain",
                        "OPTIMIZE" to "Optimize"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = docAction == key,
                            onClick = { docAction = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        documentPickerLauncher.launch(
                            arrayOf("application/pdf", "text/*", "application/json")
                        )
                    },
                    enabled = fileAnalysisState !is UiState.Loading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_document_button")
                ) {
                    Text("Pick File & Run Analysis")
                }

                AnalysisOutputBlock(state = fileAnalysisState, loadingLabel = "Inspecting document payload…")
            }
        }
    }
}

@Composable
private fun AnalysisOutputBlock(state: UiState<String>?, loadingLabel: String) {
    when (state) {
        is UiState.Loading -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(loadingLabel, style = MaterialTheme.typography.bodyMedium)
            }
        }
        is UiState.Error -> {
            Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        is UiState.Success -> {
            Surface(
                color = UltronSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(state.data, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
        }
        null -> Unit
    }
}
