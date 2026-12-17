package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.audio.RecordedMeeting
import com.example.data.model.BridgeStatus
import com.example.data.model.UiState
import com.example.ui.components.ScribeAndFilePanel
import com.example.ui.theme.UltronSurfaceCard
import com.example.ui.theme.UltronSurfaceElevated
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

private const val TAG = "VisionSentry"

@Composable
fun VisionAndSentryScreen(
    visionAnalysis: UiState<String>?,
    sentryArmed: Boolean,
    sentryAlertActive: Boolean,
    bridgeStatus: BridgeStatus,
    isRecordingMeeting: Boolean,
    recordingSeconds: Long,
    savedMeetings: List<RecordedMeeting>,
    scribeAnalysisState: UiState<String>?,
    fileAnalysisState: UiState<String>?,
    onAnalyzeVision: (Bitmap, String) -> Unit,
    onRelayVisionToBridge: (Bitmap, String) -> Unit,
    onToggleSentry: (Boolean) -> Unit,
    onTriggerSentryAlert: () -> Unit,
    onDismissSentryAlert: () -> Unit,
    onStartMeetingRecording: (String) -> Unit,
    onStopMeetingRecording: () -> Unit,
    onAnalyzeMeetingFile: (File) -> Unit,
    onDeleteMeetingFile: (File) -> Unit,
    onAnalyzePickedDocument: (Uri, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var visionPrompt by remember { mutableStateOf("") }
    var cameraPreviewOpen by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember { ImageCapture.Builder().build() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.onSuccess { bmp ->
                if (bmp != null) {
                    selectedBitmap = bmp
                    cameraPreviewOpen = false
                }
            }.onFailure {
                permissionMessage = "Unable to decode selected image."
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPreviewOpen = true
            permissionMessage = null
        } else {
            permissionMessage = "Camera permission is required for live optical capture."
        }
    }

    // Physical Sentry accelerometer watch when armed
    DisposableEffect(sentryArmed) {
        if (!sentryArmed) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            var lastMagnitude = 9.81f
            var initialized = false
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val v = event?.values ?: return
                    val mag = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                    if (!initialized) {
                        lastMagnitude = mag
                        initialized = true
                        return
                    }
                    val delta = abs(mag - lastMagnitude)
                    lastMagnitude = mag
                    if (delta > 3.2f) {
                        onTriggerSentryAlert()
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            if (accel != null) {
                sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_NORMAL)
            }
            onDispose {
                sensorManager?.unregisterListener(listener)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().testTag("vision_scribe_toggle")
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp)) }
            ) {
                Text("Vision & Sentry")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp)) }
            ) {
                Text("Scribe & Files")
            }
        }

        if (selectedTab == 1) {
            ScribeAndFilePanel(
                isRecordingMeeting = isRecordingMeeting,
                recordingSeconds = recordingSeconds,
                savedMeetings = savedMeetings,
                scribeAnalysisState = scribeAnalysisState,
                fileAnalysisState = fileAnalysisState,
                onStartMeetingRecording = onStartMeetingRecording,
                onStopMeetingRecording = onStopMeetingRecording,
                onAnalyzeMeetingFile = onAnalyzeMeetingFile,
                onDeleteMeetingFile = onDeleteMeetingFile,
                onAnalyzePickedDocument = onAnalyzePickedDocument
            )
        } else {
            // SENTRY PROTOCOL CARD
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (sentryAlertActive) Color(0xFF3A0914) else UltronSurfaceCard
            ),
            border = BorderStroke(
                width = if (sentryAlertActive) 2.dp else 1.dp,
                color = if (sentryAlertActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (sentryAlertActive) Icons.Filled.Warning else Icons.Filled.Security,
                            contentDescription = null,
                            tint = if (sentryAlertActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("SENTRY PERIMETER", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (sentryArmed) "Armed • Accelerometer Guard Active" else "Disarmed • Tap switch to arm",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = sentryArmed,
                        onCheckedChange = onToggleSentry,
                        modifier = Modifier.testTag("sentry_arm_switch")
                    )
                }

                if (sentryAlertActive) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onDismissSentryAlert,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dismiss_sentry_alert_button")
                    ) {
                        Text("RED ALERT TRIGGERED — ACKNOWLEDGE")
                    }
                }
            }
        }

        // OMNI-VISION MULTIMODAL CARD
        Card(
            colors = CardDefaults.cardColors(containerColor = UltronSurfaceCard),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("OMNI-VISION OPTICAL CORE", style = MaterialTheme.typography.titleLarge)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("vision_pick_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Photo Picker")
                    }

                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                cameraPreviewOpen = !cameraPreviewOpen
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("vision_camera_toggle_button")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (cameraPreviewOpen) "Hide Cam" else "Live Camera")
                    }
                }

                if (!permissionMessage.isNullOrBlank()) {
                    Text(
                        text = permissionMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                if (cameraPreviewOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    runCatching {
                                        cameraProvider.unbindAll()
                                        cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            imageCapture
                                        )
                                    }.onFailure {
                                        Log.e(TAG, "CameraX bind failed", it)
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Button(
                        onClick = {
                            imageCapture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val raw = image.toBitmap()
                                        val deg = image.imageInfo.rotationDegrees.toFloat()
                                        val rotated = if (deg != 0f) {
                                            val m = Matrix().apply { postRotate(deg) }
                                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                                        } else {
                                            raw
                                        }
                                        image.close()
                                        selectedBitmap = rotated
                                        cameraPreviewOpen = false
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        permissionMessage = exception.localizedMessage ?: "Capture failed."
                                    }
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("vision_capture_frame_button")
                    ) {
                        Text("Capture Optical Frame")
                    }
                }

                selectedBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured optical frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                OutlinedTextField(
                    value = visionPrompt,
                    onValueChange = { visionPrompt = it },
                    placeholder = { Text("Ask Ultron about this visual frame…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vision_prompt_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { selectedBitmap?.let { onAnalyzeVision(it, visionPrompt) } },
                        enabled = selectedBitmap != null && visionAnalysis !is UiState.Loading,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("analyze_vision_button")
                    ) {
                        Text("Analyze Frame")
                    }

                    if (bridgeStatus.connected) {
                        OutlinedButton(
                            onClick = { selectedBitmap?.let { onRelayVisionToBridge(it, visionPrompt) } },
                            enabled = selectedBitmap != null,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("relay_vision_bridge_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Relay PC")
                        }
                    }
                }

                when (visionAnalysis) {
                    is UiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Scanning visual telemetry…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is UiState.Error -> {
                        Text(
                            text = visionAnalysis.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is UiState.Success -> {
                        Surface(
                            color = UltronSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = visionAnalysis.data,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    null -> Unit
                }
            }
        }
        }
    }
}
