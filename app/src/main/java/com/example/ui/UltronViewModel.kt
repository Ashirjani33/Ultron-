package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.AudioSfxEngine
import com.example.core.audio.MeetingRecorder
import com.example.core.audio.RecordedMeeting
import com.example.core.audio.UltronSfx
import com.example.data.model.BridgeStatus
import com.example.data.model.CommandLog
import com.example.data.model.ConfirmationRequest
import com.example.data.model.DeviceTelemetry
import com.example.data.model.DroneDossier
import com.example.data.model.HudState
import com.example.data.model.MemoryNode
import com.example.data.model.TaskMode
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.model.WorkspacePreset
import com.example.data.repository.DeviceTelemetryRepository
import com.example.data.repository.EndpointHealthResult
import com.example.data.repository.NetworkAuditorRepository
import com.example.data.repository.OmniLinkBridgeRepository
import com.example.data.repository.PortProbeResult
import com.example.data.repository.UltronAiEngine
import com.example.data.repository.UltronFirestoreRepository
import com.example.data.repository.UserPreferencesRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "UltronViewModel"

class UltronViewModel(
    private val currentUserId: String,
    private val firestoreRepo: UltronFirestoreRepository,
    private val aiRepo: UltronAiEngine,
    private val prefsRepo: UserPreferencesRepository,
    private val telemetryRepo: DeviceTelemetryRepository,
    private val audioEngine: AudioSfxEngine,
    private val bridgeRepo: OmniLinkBridgeRepository,
    private val networkAuditor: NetworkAuditorRepository,
    private val meetingRecorder: MeetingRecorder
) : ViewModel() {

    private fun <T> Flow<List<T>>.toUiStateFlow(label: String): StateFlow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val memoryNodesState: StateFlow<UiState<List<MemoryNode>>> =
        firestoreRepo.observeMemoryNodes(currentUserId).toUiStateFlow("memory nodes")

    val workspacePresetsState: StateFlow<UiState<List<WorkspacePreset>>> =
        firestoreRepo.observeWorkspacePresets(currentUserId).toUiStateFlow("workspace presets")

    val droneDossiersState: StateFlow<UiState<List<DroneDossier>>> =
        firestoreRepo.observeDroneDossiers(currentUserId).toUiStateFlow("drone dossiers")

    val commandLogsState: StateFlow<UiState<List<CommandLog>>> =
        firestoreRepo.observeCommandLogs(currentUserId).toUiStateFlow("command logs")

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UserSettings()
    )

    private val _hudState = MutableStateFlow(HudState.ONLINE)
    val hudState: StateFlow<HudState> = _hudState.asStateFlow()

    private val _taskMode = MutableStateFlow(TaskMode.GENERAL)
    val taskMode: StateFlow<TaskMode> = _taskMode.asStateFlow()

    private val _activeWorkspaceName = MutableStateFlow("Crimson Core")
    val activeWorkspaceName: StateFlow<String> = _activeWorkspaceName.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _telemetry = MutableStateFlow(telemetryRepo.snapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _visionAnalysis = MutableStateFlow<UiState<String>?>(null)
    val visionAnalysis: StateFlow<UiState<String>?> = _visionAnalysis.asStateFlow()

    private val _swarmBusy = MutableStateFlow(false)
    val swarmBusy: StateFlow<Boolean> = _swarmBusy.asStateFlow()

    private val _swarmError = MutableStateFlow<String?>(null)
    val swarmError: StateFlow<String?> = _swarmError.asStateFlow()

    private val _chronosSecondsLeft = MutableStateFlow(0L)
    val chronosSecondsLeft: StateFlow<Long> = _chronosSecondsLeft.asStateFlow()

    private val _sentryArmed = MutableStateFlow(false)
    val sentryArmed: StateFlow<Boolean> = _sentryArmed.asStateFlow()

    private val _sentryAlertActive = MutableStateFlow(false)
    val sentryAlertActive: StateFlow<Boolean> = _sentryAlertActive.asStateFlow()

    private val _bridgeStatus = MutableStateFlow(BridgeStatus())
    val bridgeStatus: StateFlow<BridgeStatus> = _bridgeStatus.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    // Network Recon & Watchtower
    private val _endpointHealth = MutableStateFlow<EndpointHealthResult?>(null)
    val endpointHealth: StateFlow<EndpointHealthResult?> = _endpointHealth.asStateFlow()

    private val _sslReport = MutableStateFlow<String?>(null)
    val sslReport: StateFlow<String?> = _sslReport.asStateFlow()

    private val _portScanResults = MutableStateFlow<List<PortProbeResult>>(emptyList())
    val portScanResults: StateFlow<List<PortProbeResult>> = _portScanResults.asStateFlow()

    private val _githubReport = MutableStateFlow<String?>(null)
    val githubReport: StateFlow<String?> = _githubReport.asStateFlow()

    private val _netBusy = MutableStateFlow(false)
    val netBusy: StateFlow<Boolean> = _netBusy.asStateFlow()

    private val _netError = MutableStateFlow<String?>(null)
    val netError: StateFlow<String?> = _netError.asStateFlow()

    // Black Box Meeting Scribe & File Processor
    private val _isRecordingMeeting = MutableStateFlow(false)
    val isRecordingMeeting: StateFlow<Boolean> = _isRecordingMeeting.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0L)
    val recordingSeconds: StateFlow<Long> = _recordingSeconds.asStateFlow()

    private val _savedMeetings = MutableStateFlow(meetingRecorder.listRecordings())
    val savedMeetings: StateFlow<List<RecordedMeeting>> = _savedMeetings.asStateFlow()

    private val _scribeAnalysisState = MutableStateFlow<UiState<String>?>(null)
    val scribeAnalysisState: StateFlow<UiState<String>?> = _scribeAnalysisState.asStateFlow()

    private val _fileAnalysisState = MutableStateFlow<UiState<String>?>(null)
    val fileAnalysisState: StateFlow<UiState<String>?> = _fileAnalysisState.asStateFlow()

    // Web Concierge
    private val _conciergeState = MutableStateFlow<UiState<String>?>(null)
    val conciergeState: StateFlow<UiState<String>?> = _conciergeState.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = audioEngine.isSpeaking

    private var timerJob: Job? = null
    private var commandJob: Job? = null
    private var recorderTimerJob: Job? = null

    init {
        viewModelScope.launch {
            firestoreRepo.seedDefaultWorkspacePresets()
        }
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = telemetryRepo.snapshot()
                delay(5000L)
            }
        }
        viewModelScope.launch {
            audioEngine.isSpeaking.collect { speaking ->
                if (speaking) {
                    _hudState.value = HudState.SPEAKING
                } else if (_hudState.value == HudState.SPEAKING) {
                    _hudState.value = HudState.ONLINE
                }
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun setListening(listening: Boolean) {
        if (listening) {
            audioEngine.stopSpeaking()
            _hudState.value = HudState.LISTENING
        } else if (_hudState.value == HudState.LISTENING) {
            _hudState.value = HudState.ONLINE
        }
    }

    fun toggleAvatarFace() {
        viewModelScope.launch {
            val next = !settings.value.avatarModeFace
            prefsRepo.setAvatarModeFace(next)
            audioEngine.playSfx(UltronSfx.SERVO, settings.value.sfxEnabled)
        }
    }

    fun playSfx(sfx: UltronSfx) {
        audioEngine.playSfx(sfx, settings.value.sfxEnabled)
    }

    fun stopAudioOutput() {
        audioEngine.stopSpeaking()
        _hudState.value = HudState.ONLINE
    }

    fun sendDirective(rawInput: String) {
        val prompt = rawInput.trim()
        if (prompt.isEmpty()) return

        commandJob?.cancel()
        commandJob = viewModelScope.launch {
            _aiError.value = null
            _hudState.value = HudState.THINKING
            _taskMode.value = detectTaskMode(prompt)
            audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)

            firestoreRepo.appendCommandLog("USER", prompt, _taskMode.value.name)

            val currentMemories = (memoryNodesState.value as? UiState.Success)?.data.orEmpty()
            val relevantMemories = firestoreRepo.searchRelevantMemories(currentMemories, prompt, limit = 5)
            val history = (commandLogsState.value as? UiState.Success)?.data.orEmpty()
            val currentTelemetry = telemetryRepo.snapshot()
            _telemetry.value = currentTelemetry

            try {
                val finalBuffer = StringBuilder()
                _streamingReply.value = ""
                aiRepo.streamCommand(
                    prompt = prompt,
                    history = history,
                    relevantMemories = relevantMemories,
                    telemetry = currentTelemetry,
                    activeWorkspaceName = _activeWorkspaceName.value
                ).collect { partial ->
                    finalBuffer.clear()
                    finalBuffer.append(partial)
                    _streamingReply.value = partial
                }

                val finalText = finalBuffer.toString().trim()
                _streamingReply.value = null
                if (finalText.isNotEmpty()) {
                    firestoreRepo.appendCommandLog("ULTRON", finalText, _taskMode.value.name)
                    val s = settings.value
                    if (s.ttsEnabled) {
                        audioEngine.speak(finalText, s.ttsPitch, s.ttsRate, enabled = true)
                    } else {
                        _hudState.value = HudState.ONLINE
                    }
                    launch {
                        val extracted = aiRepo.extractMemoryFact(prompt, finalText)
                        if (extracted != null && extracted.details.isNotBlank()) {
                            firestoreRepo.addMemoryNode(
                                label = extracted.label,
                                category = extracted.category,
                                details = extracted.details,
                                tags = extracted.tags,
                                importance = extracted.importance
                            )
                            _statusBanner.value = "Cerebro indexed: ${extracted.label}"
                        }
                    }
                } else {
                    _hudState.value = HudState.ONLINE
                }
            } catch (e: TimeoutCancellationException) {
                _streamingReply.value = null
                _hudState.value = HudState.ONLINE
                _aiError.value = "Neural link timed out. Please retry."
            } catch (e: CancellationException) {
                _streamingReply.value = null
                _hudState.value = HudState.ONLINE
                throw e
            } catch (e: Exception) {
                _streamingReply.value = null
                _hudState.value = HudState.ONLINE
                Log.e(TAG, "Neural directive failed", e)
                _aiError.value = e.localizedMessage ?: "Neural execution failed."
            }
        }
    }

    fun runChronosBriefing() {
        viewModelScope.launch {
            _aiError.value = null
            _hudState.value = HudState.THINKING
            _taskMode.value = TaskMode.CHRONOS
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            try {
                val snap = telemetryRepo.snapshot()
                _telemetry.value = snap
                val memories = (memoryNodesState.value as? UiState.Success)?.data.orEmpty()
                val brief = aiRepo.generateChronosBriefing(snap, memories, _activeWorkspaceName.value)
                firestoreRepo.appendCommandLog("ULTRON", brief, TaskMode.CHRONOS.name)
                val s = settings.value
                if (s.ttsEnabled) {
                    audioEngine.speak(brief, s.ttsPitch, s.ttsRate, true)
                } else {
                    _hudState.value = HudState.ONLINE
                }
            } catch (e: CancellationException) {
                _hudState.value = HudState.ONLINE
                throw e
            } catch (e: Exception) {
                _hudState.value = HudState.ONLINE
                _aiError.value = e.localizedMessage ?: "Chronos briefing failed."
            }
        }
    }

    fun analyzeVision(bitmap: Bitmap, prompt: String) {
        viewModelScope.launch {
            _taskMode.value = TaskMode.VISION
            _hudState.value = HudState.THINKING
            _visionAnalysis.value = UiState.Loading
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            try {
                val buffer = StringBuilder()
                aiRepo.streamVisionAnalysis(bitmap, prompt).collect { partial ->
                    buffer.clear()
                    buffer.append(partial)
                    _visionAnalysis.value = UiState.Success(partial)
                }
                val finalOut = buffer.toString()
                if (finalOut.isNotBlank()) {
                    _visionAnalysis.value = UiState.Success(finalOut)
                    val s = settings.value
                    if (s.ttsEnabled) audioEngine.speak(finalOut, s.ttsPitch, s.ttsRate, true)
                    else _hudState.value = HudState.ONLINE
                } else {
                    _hudState.value = HudState.ONLINE
                    _visionAnalysis.value = UiState.Error("No visual analysis returned.")
                }
            } catch (e: TimeoutCancellationException) {
                _hudState.value = HudState.ONLINE
                _visionAnalysis.value = UiState.Error("Omni-Vision timed out. Retry with a clearer frame.")
            } catch (e: CancellationException) {
                _hudState.value = HudState.ONLINE
                throw e
            } catch (e: Exception) {
                _hudState.value = HudState.ONLINE
                Log.e(TAG, "Omni-Vision failed", e)
                _visionAnalysis.value = UiState.Error(e.localizedMessage ?: "Omni-Vision failed.")
            }
        }
    }

    fun launchDroneSwarm(targetQuery: String) {
        val clean = targetQuery.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _swarmBusy.value = true
            _swarmError.value = null
            _taskMode.value = TaskMode.SWARM
            _hudState.value = HudState.THINKING
            audioEngine.playSfx(UltronSfx.REPULSOR, settings.value.sfxEnabled)
            try {
                val dossier = aiRepo.runDroneSwarm(clean)
                val saved = firestoreRepo.saveDroneDossier(
                    targetQuery = dossier.targetQuery,
                    reconSummary = dossier.reconSummary,
                    economicSummary = dossier.economicSummary,
                    architectureSummary = dossier.architectureSummary,
                    executiveVerdict = dossier.executiveVerdict
                )
                if (saved.isFailure) {
                    _swarmError.value = saved.exceptionOrNull()?.localizedMessage ?: "Failed to save dossier."
                } else {
                    _statusBanner.value = "Drone Swarm dossier compiled for \"$clean\""
                }
            } catch (e: TimeoutCancellationException) {
                _swarmError.value = "Drone Swarm timed out. Try a more focused target."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Drone Swarm failed", e)
                _swarmError.value = e.localizedMessage ?: "Drone Swarm deployment failed."
            } finally {
                _swarmBusy.value = false
                _hudState.value = HudState.ONLINE
            }
        }
    }

    fun deleteDroneDossier(dossierId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.deleteDroneDossier(dossierId)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete dossier."
            }
        }
    }

    fun activateWorkspacePreset(preset: WorkspacePreset) {
        viewModelScope.launch {
            _activeWorkspaceName.value = preset.name
            _taskMode.value = TaskMode.MATRIX
            prefsRepo.setAccentHex(preset.accentHex)
            audioEngine.playByName(preset.sfxPreset, settings.value.sfxEnabled)
            startFocusTimer(preset.focusMinutes)
            _statusBanner.value = "Matrix active: ${preset.name} (${preset.focusMinutes}m Chronos)"
        }
    }

    fun createWorkspacePreset(
        name: String,
        accentHex: String,
        description: String,
        focusMinutes: Long,
        quickUrl: String
    ) {
        viewModelScope.launch {
            val res = firestoreRepo.addWorkspacePreset(
                name = name,
                modeKey = "CUSTOM",
                accentHex = accentHex,
                description = description,
                sfxPreset = "servo",
                focusMinutes = focusMinutes,
                quickUrls = if (quickUrl.isNotBlank()) listOf(quickUrl.trim()) else emptyList()
            )
            if (res.isSuccess) {
                _statusBanner.value = "Workspace preset saved: $name"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save preset."
            }
        }
    }

    fun deleteWorkspacePreset(presetId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteWorkspacePreset(presetId)
        }
    }

    fun addMemoryNode(label: String, category: String, details: String, tagsCsv: String, importance: Long) {
        viewModelScope.launch {
            val tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val res = firestoreRepo.addMemoryNode(label, category, details, tags, importance)
            if (res.isSuccess) {
                audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)
                _statusBanner.value = "Cerebro node stored: $label"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add node."
            }
        }
    }

    fun deleteMemoryNode(nodeId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteMemoryNode(nodeId)
        }
    }

    fun startFocusTimer(minutes: Long) {
        timerJob?.cancel()
        val totalSec = (minutes * 60L).coerceAtLeast(60L)
        _chronosSecondsLeft.value = totalSec
        timerJob = viewModelScope.launch {
            while (_chronosSecondsLeft.value > 0L && isActive) {
                delay(1000L)
                _chronosSecondsLeft.value = (_chronosSecondsLeft.value - 1L).coerceAtLeast(0L)
            }
            if (_chronosSecondsLeft.value == 0L) {
                audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
                _statusBanner.value = "Chronos cycle complete, Boss."
            }
        }
    }

    fun stopFocusTimer() {
        timerJob?.cancel()
        _chronosSecondsLeft.value = 0L
    }

    fun toggleSentry(armed: Boolean) {
        _sentryArmed.value = armed
        _sentryAlertActive.value = false
        if (armed) {
            _taskMode.value = TaskMode.SENTRY
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            _statusBanner.value = "Sentry perimeter armed. Motion triggers Red Alert."
        } else {
            _taskMode.value = TaskMode.GENERAL
            audioEngine.stopSpeaking()
        }
    }

    fun triggerSentryAlert() {
        if (!_sentryArmed.value || _sentryAlertActive.value) return
        _sentryAlertActive.value = true
        _taskMode.value = TaskMode.SENTRY
        audioEngine.playSfx(UltronSfx.ALARM, settings.value.sfxEnabled)
        val s = settings.value
        if (s.ttsEnabled) {
            audioEngine.speak("Warning, Boss. Physical disturbance detected on Sentry perimeter.", s.ttsPitch, s.ttsRate, true)
        }
    }

    fun dismissSentryAlert() {
        _sentryAlertActive.value = false
    }

    fun requestClearTranscriptConfirmation() {
        _pendingConfirmation.value = ConfirmationRequest(
            title = "Purge Command Transcript?",
            description = "This permanently deletes your Ultron command history from Firestore.",
            actionLabel = "Purge Logs",
            onConfirmAction = {
                viewModelScope.launch {
                    audioEngine.playSfx(UltronSfx.GLITCH, settings.value.sfxEnabled)
                    firestoreRepo.clearCommandLogs()
                    _statusBanner.value = "Command transcript purged."
                }
            }
        )
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun updateAccentHex(hex: String) {
        viewModelScope.launch { prefsRepo.setAccentHex(hex) }
    }

    fun updateTtsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setTtsEnabled(enabled)
            if (!enabled) audioEngine.stopSpeaking()
        }
    }

    fun updateSfxEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSfxEnabled(enabled) }
    }

    fun updateTtsPitch(pitch: Float) {
        viewModelScope.launch { prefsRepo.setTtsPitch(pitch) }
    }

    fun updateTtsRate(rate: Float) {
        viewModelScope.launch { prefsRepo.setTtsRate(rate) }
    }

    fun saveBridgeConfig(url: String, sessionKey: String) {
        viewModelScope.launch {
            prefsRepo.setDesktopBridge(url, sessionKey)
            pingBridge(url)
        }
    }

    fun pingBridge(urlOverride: String? = null) {
        val url = (urlOverride ?: settings.value.desktopUrl).trim()
        if (url.isEmpty()) {
            _bridgeStatus.value = BridgeStatus(connected = false, lastSyncLabel = "Standalone Neural Mode")
            return
        }
        viewModelScope.launch {
            _bridgeStatus.value = _bridgeStatus.value.copy(isBusy = true, error = null)
            val res = bridgeRepo.pingHealth(url)
            _bridgeStatus.value = if (res.isSuccess) {
                audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)
                BridgeStatus(connected = true, lastSyncLabel = "Linked: $url", isBusy = false)
            } else {
                BridgeStatus(
                    connected = false,
                    lastSyncLabel = "Unreachable",
                    isBusy = false,
                    error = res.exceptionOrNull()?.localizedMessage ?: "Connection failed"
                )
            }
        }
    }

    fun sendBridgePcControl(action: String, requireConfirm: Boolean = false) {
        val url = settings.value.desktopUrl
        val key = settings.value.desktopSessionKey
        if (url.isBlank()) {
            _statusBanner.value = "Configure Desktop Omni-Link URL first."
            return
        }
        val execute: () -> Unit = {
            viewModelScope.launch {
                val res = bridgeRepo.sendPcControl(url, key, action)
                _statusBanner.value = res.getOrElse { it.localizedMessage ?: "Bridge error" }
            }
        }
        if (requireConfirm) {
            _pendingConfirmation.value = ConfirmationRequest(
                title = "Authorize Remote PC Action?",
                description = "Execute \"$action\" on linked desktop workstation ($url)?",
                actionLabel = "Execute $action",
                onConfirmAction = execute
            )
        } else {
            execute()
        }
    }

    fun relayCommandToBridge(command: String) {
        val url = settings.value.desktopUrl
        val key = settings.value.desktopSessionKey
        if (url.isBlank() || command.isBlank()) {
            _statusBanner.value = "Enter command and configure Desktop URL."
            return
        }
        viewModelScope.launch {
            val res = bridgeRepo.sendCommand(url, key, command)
            _statusBanner.value = res.getOrElse { it.localizedMessage ?: "Relay failed" }
        }
    }

    fun relayClipboardToBridge(text: String) {
        val url = settings.value.desktopUrl
        val key = settings.value.desktopSessionKey
        if (url.isBlank() || text.isBlank()) return
        viewModelScope.launch {
            val res = bridgeRepo.syncClipboard(url, key, text)
            _statusBanner.value = res.getOrElse { it.localizedMessage ?: "Clipboard sync failed" }
        }
    }

    fun relayVisionToBridge(bitmap: Bitmap, prompt: String) {
        val url = settings.value.desktopUrl
        val key = settings.value.desktopSessionKey
        if (url.isBlank()) {
            _statusBanner.value = "Configure Desktop Omni-Link URL to relay frames."
            return
        }
        viewModelScope.launch {
            val res = bridgeRepo.uploadPhoneVision(url, key, bitmap, prompt)
            _statusBanner.value = res.getOrElse { it.localizedMessage ?: "Frame relay failed" }
        }
    }

    fun wakeWorkstation() {
        val url = settings.value.desktopUrl
        val key = settings.value.desktopSessionKey
        if (url.isBlank()) {
            _statusBanner.value = "Configure Desktop Omni-Link URL first."
            return
        }
        viewModelScope.launch {
            audioEngine.playSfx(UltronSfx.REPULSOR, settings.value.sfxEnabled)
            val res = bridgeRepo.wakeWorkstation(url, key)
            _statusBanner.value = res.getOrElse { it.localizedMessage ?: "Wake failed" }
        }
    }

    fun fetchBridgeClipboard(onLoaded: (String) -> Unit) {
        val url = settings.value.desktopUrl
        val key = settings.value.desktopSessionKey
        if (url.isBlank()) {
            _statusBanner.value = "Configure Desktop Omni-Link URL first."
            return
        }
        viewModelScope.launch {
            val res = bridgeRepo.fetchClipboard(url, key)
            if (res.isSuccess) {
                val clip = res.getOrDefault("")
                onLoaded(clip)
                _statusBanner.value = if (clip.isBlank()) "PC clipboard is empty." else "PC clipboard fetched."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Clipboard fetch failed"
            }
        }
    }

    // ── Audio Matrix & Voice Presets ─────────────────────────────────────────
    fun playBootSequence() {
        audioEngine.playBootSequence(settings.value.sfxEnabled)
        _statusBanner.value = "Ultron Prime MK-XL Boot Sequence engaged."
    }

    fun applyVoicePreset(name: String, pitch: Float, rate: Float) {
        viewModelScope.launch {
            prefsRepo.setTtsPitch(pitch)
            prefsRepo.setTtsRate(rate)
            audioEngine.playSfx(UltronSfx.SERVO, settings.value.sfxEnabled)
            _statusBanner.value = "Voice Matrix calibrated: $name"
        }
    }

    // ── Vibranium Macro Protocols ────────────────────────────────────────────
    fun executeMacroProtocol(protocolKey: String) {
        viewModelScope.launch {
            val (label, hex, sfx, minutes, armSentry, bridgeCmd) = when (protocolKey.uppercase()) {
                "CODE" -> MacroSpec("Protocol Code", "#00D4FF", UltronSfx.SERVO, 50L, false, "Ultron, coding mode on karo")
                "AUDIT" -> MacroSpec("Protocol Cyber Audit", "#FF1F43", UltronSfx.SONAR, 30L, true, "Ultron, cyber security audit mode")
                "CHILL" -> MacroSpec("Protocol Chill", "#00FF88", UltronSfx.BASS_DROP, 25L, false, "Ultron, chill mode")
                "LOCKDOWN" -> MacroSpec("Protocol Lockdown", "#FFAA22", UltronSfx.ALARM, 15L, true, "lock")
                else -> MacroSpec("Protocol Prime", "#FF1F43", UltronSfx.ACKNOWLEDGE, 25L, false, "")
            }
            _activeWorkspaceName.value = label
            _taskMode.value = if (armSentry) TaskMode.SENTRY else TaskMode.MATRIX
            prefsRepo.setAccentHex(hex)
            audioEngine.playSfx(sfx, settings.value.sfxEnabled)
            startFocusTimer(minutes)
            if (armSentry) {
                _sentryArmed.value = true
                _sentryAlertActive.value = false
            }
            val bridgeUrl = settings.value.desktopUrl
            val bridgeKey = settings.value.desktopSessionKey
            if (bridgeUrl.isNotBlank() && bridgeCmd.isNotBlank()) {
                if (bridgeCmd == "lock") {
                    bridgeRepo.sendPcControl(bridgeUrl, bridgeKey, "lock")
                } else {
                    bridgeRepo.sendCommand(bridgeUrl, bridgeKey, bridgeCmd)
                }
            }
            _statusBanner.value = "$label engaged (${minutes}m Chronos${if (armSentry) " • Sentry Armed" else ""})."
        }
    }

    // ── Cerebro Graph Node Linking ───────────────────────────────────────────
    fun linkCerebroNodes(sourceId: String, targetId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.linkMemoryNodes(sourceId, targetId)
            if (res.isSuccess) {
                audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)
                _statusBanner.value = "Neural edge linked in Cerebro Graph."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to link memory nodes."
            }
        }
    }

    // ── Network Recon & Cloud Watchtower ─────────────────────────────────────
    fun checkEndpointHealth(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _netBusy.value = true
            _netError.value = null
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            val result = networkAuditor.checkEndpointHealth(url)
            _endpointHealth.value = result
            if (!result.ok && result.error != null) _netError.value = result.error
            _netBusy.value = false
        }
    }

    fun inspectSsl(host: String) {
        if (host.isBlank()) return
        viewModelScope.launch {
            _netBusy.value = true
            _netError.value = null
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            val res = networkAuditor.inspectSslCertificate(host)
            res.onSuccess { _sslReport.value = it }
                .onFailure { _netError.value = it.localizedMessage ?: "SSL audit failed." }
            _netBusy.value = false
        }
    }

    fun scanPorts(host: String) {
        if (host.isBlank()) return
        viewModelScope.launch {
            _netBusy.value = true
            _netError.value = null
            audioEngine.playSfx(UltronSfx.REPULSOR, settings.value.sfxEnabled)
            val res = networkAuditor.scanTargetPorts(host)
            res.onSuccess { _portScanResults.value = it }
                .onFailure { _netError.value = it.localizedMessage ?: "Port scan failed." }
            _netBusy.value = false
        }
    }

    fun inspectGitHub(slug: String) {
        if (slug.isBlank()) return
        viewModelScope.launch {
            _netBusy.value = true
            _netError.value = null
            audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)
            val res = networkAuditor.inspectGitHubRepo(slug)
            res.onSuccess { _githubReport.value = it }
                .onFailure { _netError.value = it.localizedMessage ?: "GitHub watchtower query failed." }
            _netBusy.value = false
        }
    }

    // ── Black Box Meeting Scribe & File Processor ────────────────────────────
    fun startMeetingRecording(context: Context, title: String) {
        val res = meetingRecorder.startRecording(context, title)
        if (res.isSuccess) {
            _isRecordingMeeting.value = true
            _recordingSeconds.value = 0L
            audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)
            recorderTimerJob?.cancel()
            recorderTimerJob = viewModelScope.launch {
                while (isActive && _isRecordingMeeting.value) {
                    delay(1000L)
                    _recordingSeconds.value += 1L
                }
            }
            _statusBanner.value = "Black Box Scribe recording active."
        } else {
            _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Unable to start recorder."
        }
    }

    fun stopMeetingRecording() {
        recorderTimerJob?.cancel()
        val outFile = meetingRecorder.stopRecording()
        _isRecordingMeeting.value = false
        _recordingSeconds.value = 0L
        _savedMeetings.value = meetingRecorder.listRecordings()
        if (outFile != null) {
            audioEngine.playSfx(UltronSfx.SERVO, settings.value.sfxEnabled)
            _statusBanner.value = "Saved recording: ${outFile.name}"
        }
    }

    fun deleteMeetingFile(file: File) {
        meetingRecorder.deleteRecording(file)
        _savedMeetings.value = meetingRecorder.listRecordings()
    }

    fun analyzeMeetingFile(file: File) {
        viewModelScope.launch {
            _scribeAnalysisState.value = UiState.Loading
            _hudState.value = HudState.THINKING
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                val buffer = StringBuilder()
                aiRepo.streamAudioMeetingDebrief(bytes, "audio/mp4", file.nameWithoutExtension)
                    .collect { partial ->
                        buffer.clear()
                        buffer.append(partial)
                        _scribeAnalysisState.value = UiState.Success(partial)
                    }
                val finalOut = buffer.toString()
                if (finalOut.isNotBlank()) {
                    _scribeAnalysisState.value = UiState.Success(finalOut)
                    val s = settings.value
                    if (s.ttsEnabled) audioEngine.speak(finalOut, s.ttsPitch, s.ttsRate, true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scribeAnalysisState.value = UiState.Error(e.localizedMessage ?: "Audio debrief failed.")
            } finally {
                if (!audioEngine.isSpeaking.value) _hudState.value = HudState.ONLINE
            }
        }
    }

    fun analyzePickedDocument(context: Context, uri: Uri, action: String) {
        viewModelScope.launch {
            _fileAnalysisState.value = UiState.Loading
            _hudState.value = HudState.THINKING
            audioEngine.playSfx(UltronSfx.ACKNOWLEDGE, settings.value.sfxEnabled)
            try {
                val (fileName, mimeType, bytes) = withContext(Dispatchers.IO) {
                    val cr = context.contentResolver
                    val mime = cr.getType(uri) ?: "text/plain"
                    var resolvedName = "document"
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) resolvedName = cursor.getString(idx) ?: "document"
                        }
                    }
                    val data = cr.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Unable to read selected file.")
                    Triple(resolvedName, mime, data)
                }
                val buffer = StringBuilder()
                aiRepo.streamDocumentAnalysis(fileName, bytes, mimeType, action).collect { partial ->
                    buffer.clear()
                    buffer.append(partial)
                    _fileAnalysisState.value = UiState.Success(partial)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _fileAnalysisState.value = UiState.Error(e.localizedMessage ?: "File analysis failed.")
            } finally {
                _hudState.value = HudState.ONLINE
            }
        }
    }

    // ── Web Concierge (Price Hunter / Flight Intel) ──────────────────────────
    fun runWebConcierge(mode: String, query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _conciergeState.value = UiState.Loading
            _hudState.value = HudState.THINKING
            audioEngine.playSfx(UltronSfx.SONAR, settings.value.sfxEnabled)
            try {
                val buffer = StringBuilder()
                aiRepo.streamWebConcierge(mode, query).collect { partial ->
                    buffer.clear()
                    buffer.append(partial)
                    _conciergeState.value = UiState.Success(partial)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _conciergeState.value = UiState.Error(e.localizedMessage ?: "Web Concierge query failed.")
            } finally {
                _hudState.value = HudState.ONLINE
            }
        }
    }

    private fun detectTaskMode(prompt: String): TaskMode {
        val lower = prompt.lowercase()
        return when {
            listOf("code", "kotlin", "python", "debug", "refactor", "bug").any { it in lower } -> TaskMode.CODE
            listOf("search", "research", "analyze", "compare", "find").any { it in lower } -> TaskMode.SEARCH
            listOf("sentry", "security", "audit", "threat").any { it in lower } -> TaskMode.SENTRY
            listOf("workspace", "mode", "focus", "matrix").any { it in lower } -> TaskMode.MATRIX
            listOf("brief", "schedule", "timer", "chronos").any { it in lower } -> TaskMode.CHRONOS
            else -> TaskMode.GENERAL
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.stopSpeaking()
        meetingRecorder.stopRecording()
    }
}

private data class MacroSpec(
    val label: String,
    val hex: String,
    val sfx: UltronSfx,
    val minutes: Long,
    val armSentry: Boolean,
    val bridgeCommand: String
)
