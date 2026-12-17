package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.authStateFlow
import com.example.core.audio.AudioSfxEngine
import com.example.core.audio.MeetingRecorder
import com.example.core.configureAppCheck
import com.example.data.repository.DeviceTelemetryRepository
import com.example.data.repository.FirebaseAiRepository
import com.example.data.repository.NetworkAuditorRepository
import com.example.data.repository.OmniLinkBridgeRepository
import com.example.data.repository.UltronFirestoreRepository
import com.example.data.repository.UserPreferencesRepository
import com.example.ui.AuthScreen
import com.example.ui.UltronAppShell
import com.example.ui.UltronViewModel
import com.example.ui.theme.UltronCrimson
import com.example.ui.theme.UltronTheme
import com.example.ui.theme.parseAccentColor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            UltronRoot()
        }
    }
}

@Composable
private fun UltronRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val prefsRepo = remember(context) { UserPreferencesRepository(context.applicationContext) }
    val settings by prefsRepo.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.model.UserSettings()
    )
    val accentColor = remember(settings.accentHex) { parseAccentColor(settings.accentHex) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    UltronTheme(accentColor = if (currentUser == null) UltronCrimson else accentColor) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                onAuthSuccess = { /* AuthStateListener drives navigation cleanly */ }
            )
        } else {
            val uid = user.uid
            key(uid) {
                val vm: UltronViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            UltronViewModel(
                                currentUserId = uid,
                                firestoreRepo = UltronFirestoreRepository(db, auth),
                                aiRepo = FirebaseAiRepository(),
                                prefsRepo = UserPreferencesRepository(app),
                                telemetryRepo = DeviceTelemetryRepository(app),
                                audioEngine = AudioSfxEngine(app),
                                bridgeRepo = OmniLinkBridgeRepository(),
                                networkAuditor = NetworkAuditorRepository(),
                                meetingRecorder = MeetingRecorder(app)
                            )
                        }
                    }
                )
                UltronAppShell(
                    viewModel = vm,
                    userEmail = user.email.orEmpty()
                )
            }
        }
    }
}
