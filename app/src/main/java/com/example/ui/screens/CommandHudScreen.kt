package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.audio.UltronSfx
import com.example.data.model.CommandLog
import com.example.data.model.DeviceTelemetry
import com.example.data.model.HudState
import com.example.data.model.TaskMode
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.ui.components.NeuralWaveformBar
import com.example.ui.components.UltronCoreVisualizer
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated
import java.util.Locale

@Composable
fun CommandHudScreen(
    hudState: HudState,
    taskMode: TaskMode,
    activeWorkspaceName: String,
    settings: UserSettings,
    telemetry: DeviceTelemetry,
    chronosSecondsLeft: Long,
    commandLogsState: UiState<List<CommandLog>>,
    streamingReply: String?,
    aiError: String?,
    isSpeaking: Boolean,
    onToggleAvatarMode: () -> Unit,
    onSendDirective: (String) -> Unit,
    onRunChronosBriefing: () -> Unit,
    onStartTimer: (Long) -> Unit,
    onStopTimer: () -> Unit,
    onSetListening: (Boolean) -> Unit,
    onPlaySfx: (UltronSfx) -> Unit,
    onPlayBootSequence: () -> Unit,
    onExecuteMacroProtocol: (String) -> Unit,
    onStopAudio: () -> Unit,
    onRequestClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var commandText by remember { mutableStateOf("") }
    var voiceActive by remember { mutableStateOf(false) }
    var voiceNote by remember { mutableStateOf<String?>(null) }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                voiceActive = true
                onSetListening(true)
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                voiceActive = false
                onSetListening(false)
            }

            override fun onError(error: Int) {
                voiceActive = false
                onSetListening(false)
                voiceNote = "Voice recognition unavailable (code $error)."
            }

            override fun onResults(results: Bundle?) {
                voiceActive = false
                onSetListening(false)
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!spoken.isNullOrEmpty()) {
                    commandText = spoken
                    onSendDirective(spoken)
                    commandText = ""
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    commandText = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer?.setRecognitionListener(listener)
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    fun startDictation() {
        val sr = speechRecognizer
        if (sr == null) {
            voiceNote = "Speech recognizer service is unavailable on this device."
            return
        }
        voiceNote = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        sr.startListening(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startDictation()
        } else {
            voiceNote = "Microphone permission is required for live voice input."
        }
    }

    fun handleMicToggle() {
        if (voiceActive) {
            speechRecognizer?.stopListening()
            voiceActive = false
            onSetListening(false)
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startDictation()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CoreVisualizerPanel(
                    hudState = hudState,
                    taskMode = taskMode,
                    activeWorkspaceName = activeWorkspaceName,
                    settings = settings,
                    telemetry = telemetry,
                    chronosSecondsLeft = chronosSecondsLeft,
                    isSpeaking = isSpeaking,
                    onToggleAvatarMode = onToggleAvatarMode,
                    onStopTimer = onStopTimer,
                    onPlaySfx = onPlaySfx,
                    onPlayBootSequence = onPlayBootSequence,
                    onStopAudio = onStopAudio,
                    modifier = Modifier
                        .width(310.dp)
                        .fillMaxHeight()
                )
                TranscriptAndCommandPanel(
                    commandLogsState = commandLogsState,
                    streamingReply = streamingReply,
                    aiError = aiError,
                    voiceNote = voiceNote,
                    voiceActive = voiceActive,
                    commandText = commandText,
                    onCommandTextChange = { commandText = it },
                    onSend = {
                        onSendDirective(commandText)
                        commandText = ""
                    },
                    onMicToggle = ::handleMicToggle,
                    onRunChronosBriefing = onRunChronosBriefing,
                    onQuickDirective = onSendDirective,
                    onExecuteMacroProtocol = onExecuteMacroProtocol,
                    onStartTimer = onStartTimer,
                    onRequestClearLogs = onRequestClearLogs,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                CoreVisualizerPanel(
                    hudState = hudState,
                    taskMode = taskMode,
                    activeWorkspaceName = activeWorkspaceName,
                    settings = settings,
                    telemetry = telemetry,
                    chronosSecondsLeft = chronosSecondsLeft,
                    isSpeaking = isSpeaking,
                    onToggleAvatarMode = onToggleAvatarMode,
                    onStopTimer = onStopTimer,
                    onPlaySfx = onPlaySfx,
                    onPlayBootSequence = onPlayBootSequence,
                    onStopAudio = onStopAudio,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TranscriptAndCommandPanel(
                    commandLogsState = commandLogsState,
                    streamingReply = streamingReply,
                    aiError = aiError,
                    voiceNote = voiceNote,
                    voiceActive = voiceActive,
                    commandText = commandText,
                    onCommandTextChange = { commandText = it },
                    onSend = {
                        onSendDirective(commandText)
                        commandText = ""
                    },
                    onMicToggle = ::handleMicToggle,
                    onRunChronosBriefing = onRunChronosBriefing,
                    onQuickDirective = onSendDirective,
                    onExecuteMacroProtocol = onExecuteMacroProtocol,
                    onStartTimer = onStartTimer,
                    onRequestClearLogs = onRequestClearLogs,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CoreVisualizerPanel(
    hudState: HudState,
    taskMode: TaskMode,
    activeWorkspaceName: String,
    settings: UserSettings,
    telemetry: DeviceTelemetry,
    chronosSecondsLeft: Long,
    isSpeaking: Boolean,
    onToggleAvatarMode: () -> Unit,
    onStopTimer: () -> Unit,
    onPlaySfx: (UltronSfx) -> Unit,
    onPlayBootSequence: () -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeWorkspaceName.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "BAT ${telemetry.batteryPercent}% • ${telemetry.networkType}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            UltronCoreVisualizer(
                hudState = hudState,
                taskMode = taskMode,
                avatarModeFace = settings.avatarModeFace,
                onToggleAvatarMode = onToggleAvatarMode
            )

            Spacer(modifier = Modifier.height(8.dp))

            NeuralWaveformBar(hudState = hudState)

            if (chronosSecondsLeft > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                val mins = chronosSecondsLeft / 60L
                val secs = chronosSecondsLeft % 60L
                AssistChip(
                    onClick = onStopTimer,
                    label = {
                        Text(
                            text = String.format(Locale.US, "CHRONOS %02d:%02d (Tap Stop)", mins, secs),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("chronos_active_chip")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onPlayBootSequence,
                    label = { Text("Boot", style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = UltronSurfaceElevated),
                    modifier = Modifier.testTag("sfx_boot_chip")
                )
                AssistChip(
                    onClick = { onPlaySfx(UltronSfx.REPULSOR) },
                    label = { Text("Repulsor", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(containerColor = UltronSurfaceElevated),
                    modifier = Modifier.testTag("sfx_repulsor_chip")
                )
                AssistChip(
                    onClick = { onPlaySfx(UltronSfx.SONAR) },
                    label = { Text("Sonar", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(containerColor = UltronSurfaceElevated),
                    modifier = Modifier.testTag("sfx_sonar_chip")
                )
                AssistChip(
                    onClick = { onPlaySfx(UltronSfx.ALARM) },
                    label = { Text("Alarm", style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = UltronSurfaceElevated),
                    modifier = Modifier.testTag("sfx_alarm_chip")
                )
                AssistChip(
                    onClick = { onPlaySfx(UltronSfx.BASS_DROP) },
                    label = { Text("Bass", style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = UltronSurfaceElevated),
                    modifier = Modifier.testTag("sfx_bass_chip")
                )
                AssistChip(
                    onClick = { onPlaySfx(UltronSfx.GLITCH) },
                    label = { Text("Glitch", style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = UltronSurfaceElevated),
                    modifier = Modifier.testTag("sfx_glitch_chip")
                )
                if (isSpeaking) {
                    AssistChip(
                        onClick = onStopAudio,
                        label = { Text("Mute Voice", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier.testTag("stop_tts_chip")
                    )
                }
            }
        }
    }
}

@Composable
private fun TranscriptAndCommandPanel(
    commandLogsState: UiState<List<CommandLog>>,
    streamingReply: String?,
    aiError: String?,
    voiceNote: String?,
    voiceActive: Boolean,
    commandText: String,
    onCommandTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicToggle: () -> Unit,
    onRunChronosBriefing: () -> Unit,
    onQuickDirective: (String) -> Unit,
    onExecuteMacroProtocol: (String) -> Unit,
    onStartTimer: (Long) -> Unit,
    onRequestClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val logs = (commandLogsState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(logs.size, streamingReply) {
        val target = logs.size + if (streamingReply != null) 1 else 0
        if (target > 0) {
            listState.animateScrollToItem((target - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier) {
        // Quick Tactical Directives & Macro Protocols
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = onRunChronosBriefing,
                label = { Text("Chronos Briefing", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("quick_briefing_chip")
            )
            AssistChip(
                onClick = { onQuickDirective("Analyze current hardware telemetry and recommend optimizations.") },
                label = { Text("System Scan", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("quick_scan_chip")
            )
            AssistChip(
                onClick = { onExecuteMacroProtocol("CODE") },
                label = { Text("Protocol Code", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("quick_protocol_code_chip")
            )
            AssistChip(
                onClick = { onExecuteMacroProtocol("AUDIT") },
                label = { Text("Protocol Audit", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("quick_protocol_audit_chip")
            )
            AssistChip(
                onClick = { onExecuteMacroProtocol("LOCKDOWN") },
                label = { Text("Lockdown", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("quick_protocol_lockdown_chip")
            )
            AssistChip(
                onClick = { onStartTimer(25L) },
                label = { Text("Focus 25m", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("quick_focus_chip")
            )
            IconButton(
                onClick = onRequestClearLogs,
                modifier = Modifier.testTag("clear_logs_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = "Purge command transcript",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Transcript Card
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceElevated),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            when (commandLogsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Initializing Neural Transcript…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = commandLogsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (logs.isEmpty() && streamingReply == null) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "ULTRON ONLINE. Neural Core, Cerebro Memory, Omni-Vision, and Drone Swarm stand ready, Boss. Issue a directive below.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        items(logs, key = { it.id }) { item ->
                            val isUltron = item.role == "ULTRON"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isUltron) Arrangement.Start else Arrangement.End
                            ) {
                                Surface(
                                    color = if (isUltron) UltronSurfaceCard else MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isUltron) MaterialTheme.colorScheme.outlineVariant
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier.fillMaxWidth(0.9f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = if (isUltron) "ULTRON • ${item.taskMode}" else "BOSS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isUltron) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = item.message,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (streamingReply != null) {
                            item(key = "streaming_active") {
                                Surface(
                                    color = UltronSurfaceCard,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(0.92f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "ULTRON • STREAMING",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = streamingReply.ifBlank { "Synthesizing response…" },
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!aiError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = aiError,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("ai_error_text")
            )
        }

        if (!voiceNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = voiceNote,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Command Input Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledIconButton(
                onClick = onMicToggle,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (voiceActive) MaterialTheme.colorScheme.primary else UltronSurfaceCard,
                    contentColor = if (voiceActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("voice_input_button")
            ) {
                Icon(
                    imageVector = if (voiceActive) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.voice_input)
                )
            }

            OutlinedTextField(
                value = commandText,
                onValueChange = onCommandTextChange,
                placeholder = { Text(stringResource(R.string.command_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = UltronSurfaceCard,
                    unfocusedContainerColor = UltronSurfaceCard
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("command_input_field")
            )

            FilledIconButton(
                onClick = onSend,
                enabled = commandText.isNotBlank(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("send_command_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.send_command)
                )
            }
        }
    }
}
