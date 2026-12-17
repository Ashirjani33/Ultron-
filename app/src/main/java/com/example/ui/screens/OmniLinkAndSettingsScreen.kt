package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.ui.text.AnnotatedString
import com.example.core.audio.UltronSfx
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BridgeStatus
import com.example.data.model.UserSettings
import com.example.ui.theme.UltronAccentPresets
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated

private data class VoiceIdentityPreset(val name: String, val pitch: Float, val rate: Float)

private val VOICE_PRESETS = listOf(
    VoiceIdentityPreset("Ultron Deep", 0.78f, 0.96f),
    VoiceIdentityPreset("Ultron Hindi", 0.80f, 1.00f),
    VoiceIdentityPreset("Vision", 0.96f, 1.02f),
    VoiceIdentityPreset("Apex Bass", 0.68f, 0.92f),
    VoiceIdentityPreset("FRIDAY", 1.12f, 1.10f)
)

@Composable
fun OmniLinkAndSettingsScreen(
    userEmail: String,
    settings: UserSettings,
    bridgeStatus: BridgeStatus,
    onSaveBridge: (String, String) -> Unit,
    onPingBridge: () -> Unit,
    onWakeWorkstation: () -> Unit,
    onSendPcControl: (String, Boolean) -> Unit,
    onRelayCommand: (String) -> Unit,
    onRelayClipboard: (String) -> Unit,
    onFetchClipboard: ((String) -> Unit) -> Unit,
    onPlaySfx: (UltronSfx) -> Unit,
    onPlayBootSequence: () -> Unit,
    onApplyVoicePreset: (String, Float, Float) -> Unit,
    onSelectAccentHex: (String) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onToggleSfx: (Boolean) -> Unit,
    onChangePitch: (Float) -> Unit,
    onChangeRate: (Float) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var urlInput by remember(settings.desktopUrl) { mutableStateOf(settings.desktopUrl) }
    var sessionKeyInput by remember(settings.desktopSessionKey) { mutableStateOf(settings.desktopSessionKey) }
    var remoteCmd by remember { mutableStateOf("") }
    var pcClipboardPreview by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // OMNI-LINK DESKTOP TELEPATHY BRIDGE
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
                        Icon(Icons.Filled.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("OMNI-LINK BRIDGE", style = MaterialTheme.typography.titleLarge)
                    }
                    Surface(
                        color = if (bridgeStatus.connected) Color(0xFF00FF88).copy(alpha = 0.16f) else UltronSurfaceElevated,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (bridgeStatus.connected) "LINKED" else "STANDALONE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (bridgeStatus.connected) Color(0xFF00FF88) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Connect to your desktop Ultron server (AES-256-CBC encrypted when session key is set).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Desktop Server URL (e.g. http://192.168.1.50:8000)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_url_input")
                )

                OutlinedTextField(
                    value = sessionKeyInput,
                    onValueChange = { sessionKeyInput = it },
                    label = { Text("6-Char Session Key (optional AES encryption)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_key_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSaveBridge(urlInput, sessionKeyInput) },
                        enabled = !bridgeStatus.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_connect_bridge_button")
                    ) {
                        if (bridgeStatus.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        } else {
                            Text("Save & Connect")
                        }
                    }
                    OutlinedButton(
                        onClick = onPingBridge,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Ping")
                    }
                    OutlinedButton(
                        onClick = onWakeWorkstation,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("wake_workstation_button")
                    ) {
                        Text("Wake")
                    }
                }

                if (!bridgeStatus.error.isNullOrBlank()) {
                    Text(
                        text = bridgeStatus.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text("REMOTE PC CONTROLS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSendPcControl("prev", false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous track")
                    }
                    OutlinedButton(
                        onClick = { onSendPcControl("play_pause", false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play or pause")
                    }
                    OutlinedButton(
                        onClick = { onSendPcControl("next", false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Next track")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSendPcControl("vol_down", false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Vol -")
                    }
                    OutlinedButton(
                        onClick = { onSendPcControl("mute", false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "Mute PC")
                    }
                    OutlinedButton(
                        onClick = { onSendPcControl("vol_up", false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume Up")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clipText = clipboard.getText()?.text.orEmpty()
                            if (clipText.isNotBlank()) onRelayClipboard(clipText)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.ContentPasteGo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Push Clip")
                    }
                    OutlinedButton(
                        onClick = {
                            onFetchClipboard { text ->
                                pcClipboardPreview = text
                                if (text.isNotBlank()) clipboard.setText(AnnotatedString(text))
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("fetch_clipboard_button")
                    ) {
                        Text("Read PC Clip")
                    }
                }

                if (pcClipboardPreview.isNotBlank()) {
                    Surface(
                        color = UltronSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "PC Clip: ${pcClipboardPreview.take(180)}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = { onSendPcControl("lock", true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lock Workstation Perimeter")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = remoteCmd,
                        onValueChange = { remoteCmd = it },
                        placeholder = { Text("Relay raw command to desktop…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onRelayCommand(remoteCmd)
                            remoteCmd = ""
                        },
                        enabled = remoteCmd.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Send")
                    }
                }
            }
        }

        // HUD HUE & VOICE CALIBRATION
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("HUD & AUDIO MATRIX", style = MaterialTheme.typography.titleLarge)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    UltronAccentPresets.forEach { preset ->
                        val selected = settings.accentHex.equals(preset.hex, ignoreCase = true)
                        IconButton(
                            onClick = { onSelectAccentHex(preset.hex) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("accent_swatch_${preset.hex}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(preset.color)
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, Color.White, CircleShape)
                                        else Modifier
                                    )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ultron Voice Synthesis (TTS)", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = settings.ttsEnabled, onCheckedChange = onToggleTts)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cybernetic Sound Effects (SFX)", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = settings.sfxEnabled, onCheckedChange = onToggleSfx)
                }

                Text("Voice Pitch: ${"%.2f".format(settings.ttsPitch)}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.ttsPitch,
                    onValueChange = onChangePitch,
                    valueRange = 0.55f..1.30f
                )

                Text("Speech Rate: ${"%.2f".format(settings.ttsRate)}x", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.ttsRate,
                    onValueChange = onChangeRate,
                    valueRange = 0.70f..1.45f
                )

                Text("VOICE MATRIX PRESETS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VOICE_PRESETS.forEach { preset ->
                        AssistChip(
                            onClick = { onApplyVoicePreset(preset.name, preset.pitch, preset.rate) },
                            label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("voice_preset_${preset.name.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                Text("AUDIO MATRIX SOUNDBOARD", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = onPlayBootSequence,
                        label = { Text("Cinematic Boot", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("soundboard_boot_chip")
                    )
                    UltronSfx.entries.forEach { sfx ->
                        AssistChip(
                            onClick = { onPlaySfx(sfx) },
                            label = { Text(sfx.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("soundboard_${sfx.name.lowercase()}_chip")
                        )
                    }
                }
            }
        }

        // SESSION ACCOUNT CARD
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NEURAL IDENTITY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    text = userEmail.ifBlank { "Authenticated Google Operator" },
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.sign_out))
                }
            }
        }
    }
}
