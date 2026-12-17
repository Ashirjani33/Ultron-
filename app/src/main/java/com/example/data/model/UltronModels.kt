package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class HudState(val label: String) {
    ONLINE("ONLINE"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    SPEAKING("SPEAKING"),
    SLEEPING("SLEEPING"),
    MUTED("MUTED")
}

enum class TaskMode(val badge: String) {
    GENERAL("NEURAL CORE"),
    CODE("CODE ENGINE"),
    SEARCH("RECON SCAN"),
    PURGE("PURGE PROTOCOL"),
    SENTRY("SENTRY WATCH"),
    MATRIX("WORKSPACE MATRIX"),
    VISION("OMNI-VISION"),
    SWARM("DRONE SWARM"),
    CHRONOS("CHRONOS BRIEF")
}

@Keep
@IgnoreExtraProperties
data class MemoryNode(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val category: String = "Fact",
    val details: String = "",
    val tags: List<String> = emptyList(),
    val importance: Long = 5L,
    val linkedNodeIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkspacePreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val modeKey: String = "CUSTOM",
    val accentHex: String = "#FF1F43",
    val description: String = "",
    val sfxPreset: String = "acknowledge",
    val focusMinutes: Long = 25L,
    val quickUrls: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DroneDossier(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetQuery: String = "",
    val reconSummary: String = "",
    val economicSummary: String = "",
    val architectureSummary: String = "",
    val executiveVerdict: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommandLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val message: String = "",
    val taskMode: String = "GENERAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 28.0f,
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val storageFreeGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val networkType: String = "Offline",
    val ipAddress: String = "127.0.0.1",
    val linkSpeedMbps: Int = 0,
    val uptimeFormatted: String = "00:00:00"
)

data class UserSettings(
    val accentHex: String = "#FF1F43",
    val ttsPitch: Float = 0.78f,
    val ttsRate: Float = 1.02f,
    val ttsEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val avatarModeFace: Boolean = true,
    val desktopUrl: String = "",
    val desktopSessionKey: String = ""
)

data class ConfirmationRequest(
    val title: String,
    val description: String,
    val actionLabel: String,
    val onConfirmAction: () -> Unit
)

data class BridgeStatus(
    val connected: Boolean = false,
    val lastSyncLabel: String = "Standalone Neural Mode",
    val isBusy: Boolean = false,
    val error: String? = null
)
