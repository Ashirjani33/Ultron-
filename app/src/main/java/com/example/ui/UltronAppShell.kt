package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.signOut
import com.example.ui.screens.CerebroAndTelemetryScreen
import com.example.ui.screens.CommandHudScreen
import com.example.ui.screens.MatrixAndSwarmScreen
import com.example.ui.screens.OmniLinkAndSettingsScreen
import com.example.ui.screens.VisionAndSentryScreen
import com.example.ui.theme.UltronSurface
import com.example.ui.theme.UltronVoid

sealed class UltronRoute(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
) {
    data object Core : UltronRoute("core", R.string.nav_core, Icons.Filled.Memory, "nav_core")
    data object Matrix : UltronRoute("matrix", R.string.nav_matrix, Icons.Filled.Hub, "nav_matrix")
    data object Vision : UltronRoute("vision", R.string.nav_vision, Icons.Filled.Visibility, "nav_vision")
    data object Cerebro : UltronRoute("cerebro", R.string.nav_cerebro, Icons.Filled.Psychology, "nav_cerebro")
    data object Link : UltronRoute("link", R.string.nav_link, Icons.Filled.SettingsEthernet, "nav_link")
}

private val UltronTabs = listOf(
    UltronRoute.Core,
    UltronRoute.Matrix,
    UltronRoute.Vision,
    UltronRoute.Cerebro,
    UltronRoute.Link
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UltronAppShell(
    viewModel: UltronViewModel,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }

    val hudState by viewModel.hudState.collectAsStateWithLifecycle()
    val taskMode by viewModel.taskMode.collectAsStateWithLifecycle()
    val activeWorkspaceName by viewModel.activeWorkspaceName.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val chronosSecondsLeft by viewModel.chronosSecondsLeft.collectAsStateWithLifecycle()
    val commandLogsState by viewModel.commandLogsState.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val workspacePresetsState by viewModel.workspacePresetsState.collectAsStateWithLifecycle()
    val droneDossiersState by viewModel.droneDossiersState.collectAsStateWithLifecycle()
    val swarmBusy by viewModel.swarmBusy.collectAsStateWithLifecycle()
    val swarmError by viewModel.swarmError.collectAsStateWithLifecycle()
    val visionAnalysis by viewModel.visionAnalysis.collectAsStateWithLifecycle()
    val sentryArmed by viewModel.sentryArmed.collectAsStateWithLifecycle()
    val sentryAlertActive by viewModel.sentryAlertActive.collectAsStateWithLifecycle()
    val memoryNodesState by viewModel.memoryNodesState.collectAsStateWithLifecycle()
    val bridgeStatus by viewModel.bridgeStatus.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val endpointHealth by viewModel.endpointHealth.collectAsStateWithLifecycle()
    val sslReport by viewModel.sslReport.collectAsStateWithLifecycle()
    val portScanResults by viewModel.portScanResults.collectAsStateWithLifecycle()
    val githubReport by viewModel.githubReport.collectAsStateWithLifecycle()
    val netBusy by viewModel.netBusy.collectAsStateWithLifecycle()
    val netError by viewModel.netError.collectAsStateWithLifecycle()
    val isRecordingMeeting by viewModel.isRecordingMeeting.collectAsStateWithLifecycle()
    val recordingSeconds by viewModel.recordingSeconds.collectAsStateWithLifecycle()
    val savedMeetings by viewModel.savedMeetings.collectAsStateWithLifecycle()
    val scribeAnalysisState by viewModel.scribeAnalysisState.collectAsStateWithLifecycle()
    val fileAnalysisState by viewModel.fileAnalysisState.collectAsStateWithLifecycle()
    val conciergeState by viewModel.conciergeState.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
            containerColor = UltronVoid,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = UltronSurface),
                    title = {
                        Text(
                            text = "ULTRON AI",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    actions = {
                        Text(
                            text = if (bridgeStatus.connected) "BRIDGE: LIVE" else "NEURAL: CLOUD",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 14.dp)
                        )
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = UltronSurface) {
                        UltronTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = UltronSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        UltronTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = UltronRoute.Core.route
                    ) {
                        composable(UltronRoute.Core.route) {
                            CommandHudScreen(
                                hudState = hudState,
                                taskMode = taskMode,
                                activeWorkspaceName = activeWorkspaceName,
                                settings = settings,
                                telemetry = telemetry,
                                chronosSecondsLeft = chronosSecondsLeft,
                                commandLogsState = commandLogsState,
                                streamingReply = streamingReply,
                                aiError = aiError,
                                isSpeaking = isSpeaking,
                                onToggleAvatarMode = viewModel::toggleAvatarFace,
                                onSendDirective = viewModel::sendDirective,
                                onRunChronosBriefing = viewModel::runChronosBriefing,
                                onStartTimer = viewModel::startFocusTimer,
                                onStopTimer = viewModel::stopFocusTimer,
                                onSetListening = viewModel::setListening,
                                onPlaySfx = viewModel::playSfx,
                                onPlayBootSequence = viewModel::playBootSequence,
                                onExecuteMacroProtocol = viewModel::executeMacroProtocol,
                                onStopAudio = viewModel::stopAudioOutput,
                                onRequestClearLogs = viewModel::requestClearTranscriptConfirmation
                            )
                        }
                        composable(UltronRoute.Matrix.route) {
                            MatrixAndSwarmScreen(
                                activeWorkspaceName = activeWorkspaceName,
                                workspacePresetsState = workspacePresetsState,
                                droneDossiersState = droneDossiersState,
                                swarmBusy = swarmBusy,
                                swarmError = swarmError,
                                conciergeState = conciergeState,
                                onActivatePreset = viewModel::activateWorkspacePreset,
                                onCreatePreset = viewModel::createWorkspacePreset,
                                onDeletePreset = viewModel::deleteWorkspacePreset,
                                onLaunchSwarm = viewModel::launchDroneSwarm,
                                onDeleteDossier = viewModel::deleteDroneDossier,
                                onExecuteMacroProtocol = viewModel::executeMacroProtocol,
                                onRunWebConcierge = viewModel::runWebConcierge
                            )
                        }
                        composable(UltronRoute.Vision.route) {
                            VisionAndSentryScreen(
                                visionAnalysis = visionAnalysis,
                                sentryArmed = sentryArmed,
                                sentryAlertActive = sentryAlertActive,
                                bridgeStatus = bridgeStatus,
                                isRecordingMeeting = isRecordingMeeting,
                                recordingSeconds = recordingSeconds,
                                savedMeetings = savedMeetings,
                                scribeAnalysisState = scribeAnalysisState,
                                fileAnalysisState = fileAnalysisState,
                                onAnalyzeVision = viewModel::analyzeVision,
                                onRelayVisionToBridge = viewModel::relayVisionToBridge,
                                onToggleSentry = viewModel::toggleSentry,
                                onTriggerSentryAlert = viewModel::triggerSentryAlert,
                                onDismissSentryAlert = viewModel::dismissSentryAlert,
                                onStartMeetingRecording = { title ->
                                    viewModel.startMeetingRecording(context, title)
                                },
                                onStopMeetingRecording = viewModel::stopMeetingRecording,
                                onAnalyzeMeetingFile = viewModel::analyzeMeetingFile,
                                onDeleteMeetingFile = viewModel::deleteMeetingFile,
                                onAnalyzePickedDocument = { uri, action ->
                                    viewModel.analyzePickedDocument(context, uri, action)
                                }
                            )
                        }
                        composable(UltronRoute.Cerebro.route) {
                            CerebroAndTelemetryScreen(
                                memoryNodesState = memoryNodesState,
                                telemetry = telemetry,
                                endpointHealth = endpointHealth,
                                sslReport = sslReport,
                                portScanResults = portScanResults,
                                githubReport = githubReport,
                                netBusy = netBusy,
                                netError = netError,
                                onAddMemoryNode = viewModel::addMemoryNode,
                                onDeleteMemoryNode = viewModel::deleteMemoryNode,
                                onLinkMemoryNodes = viewModel::linkCerebroNodes,
                                onCheckEndpointHealth = viewModel::checkEndpointHealth,
                                onInspectSsl = viewModel::inspectSsl,
                                onScanPorts = viewModel::scanPorts,
                                onInspectGitHub = viewModel::inspectGitHub,
                                onRunChronosBriefing = {
                                    viewModel.runChronosBriefing()
                                    navigateTo(UltronRoute.Core.route)
                                }
                            )
                        }
                        composable(UltronRoute.Link.route) {
                            OmniLinkAndSettingsScreen(
                                userEmail = userEmail,
                                settings = settings,
                                bridgeStatus = bridgeStatus,
                                onSaveBridge = viewModel::saveBridgeConfig,
                                onPingBridge = { viewModel.pingBridge() },
                                onWakeWorkstation = viewModel::wakeWorkstation,
                                onSendPcControl = viewModel::sendBridgePcControl,
                                onRelayCommand = viewModel::relayCommandToBridge,
                                onRelayClipboard = viewModel::relayClipboardToBridge,
                                onFetchClipboard = viewModel::fetchBridgeClipboard,
                                onPlaySfx = viewModel::playSfx,
                                onPlayBootSequence = viewModel::playBootSequence,
                                onApplyVoicePreset = viewModel::applyVoicePreset,
                                onSelectAccentHex = viewModel::updateAccentHex,
                                onToggleTts = viewModel::updateTtsEnabled,
                                onToggleSfx = viewModel::updateSfxEnabled,
                                onChangePitch = viewModel::updateTtsPitch,
                                onChangeRate = viewModel::updateTtsRate,
                                onSignOut = {
                                    viewModel.stopAudioOutput()
                                    signOut(credentialManager = credentialManager, scope = scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingConfirmation?.let { req ->
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirmation,
            title = { Text(req.title) },
            text = { Text(req.description) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissConfirmation()
                        req.onConfirmAction()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(req.actionLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConfirmation) {
                    Text(stringResource(R.string.confirm_cancel))
                }
            }
        )
    }
}
