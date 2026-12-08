package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.runtime.LaunchedEffect
import com.example.data.firebase.ALLOWED_ADMIN_EMAIL
import com.example.data.firebase.BaristamaRepository
import com.example.data.firebase.OnlineMemberSession
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.isAllowedAdminEmail
import com.example.data.firebase.signOut
import com.example.data.local.LocalPortalCache
import com.example.data.model.BaristamaAppConfig
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.theme.BaristamaTheme
import com.example.ui.viewmodel.BaristamaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighRefreshRate()
        setContent {
            AppContent()
        }
    }

    override fun onResume() {
        super.onResume()
        enableHighRefreshRate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        enableHighRefreshRate()
        window.decorView.post { enableHighRefreshRate() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableHighRefreshRate()
        }
    }

    private fun enableHighRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.decorView.display ?: display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val currentMode = activeDisplay.mode
            val sameResModes = activeDisplay.supportedModes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            val target120Mode = sameResModes
                .filter { it.refreshRate in 119f..125f }
                .maxByOrNull { it.refreshRate }
            val bestMode = target120Mode
                ?: sameResModes.maxByOrNull { it.refreshRate }
                ?: activeDisplay.supportedModes.maxByOrNull { it.refreshRate }
                ?: return

            val attrs = window.attributes
            if (attrs.preferredDisplayModeId != bestMode.modeId ||
                attrs.preferredRefreshRate != bestMode.refreshRate
            ) {
                attrs.preferredDisplayModeId = bestMode.modeId
                @Suppress("DEPRECATION")
                attrs.preferredRefreshRate = bestMode.refreshRate
                window.attributes = attrs
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val portalCache = remember(context) { LocalPortalCache(context) }

    val firebaseUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    // Allows Admin to lock the UI to the Login Screen for Scout Members without clearing Admin's synced cache,
    // and tracks active Username+PIN Member sessions cleanly without requiring Google Sign-In.
    var lockedToAuthScreen by remember { mutableStateOf(false) }
    var openAdminPortal by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }
    var activePinSession by remember {
        mutableStateOf(
            portalCache.restoreSavedPinSession()?.let { (acc, hostUid) ->
                OnlineMemberSession(account = acc, hostUserId = hostUid)
            }
        )
    }
    var authScreenConfig by remember { mutableStateOf(portalCache.load().appConfig) }

    LaunchedEffect(firebaseUser?.uid, firebaseUser?.email) {
        val current = firebaseUser
        if (current != null && !isAllowedAdminEmail(current.email)) {
            val rejectedEmail = current.email.orEmpty()
            authErrorMessage = "Akses ditolak ($rejectedEmail). Hanya akun resmi $ALLOWED_ADMIN_EMAIL yang dapat mengakses Portal Admin."
            openAdminPortal = true
            lockedToAuthScreen = true
            signOut(credentialManager, scope)
        }
    }

    when {
        activePinSession != null -> {
            val pinSession = activePinSession!!
            val pinAcc = pinSession.account
            val hostUid = pinSession.hostUserId.ifBlank {
                pinAcc.userId.ifBlank { firebaseUser?.uid.orEmpty() }
            }
            val sessionKey = "pin_${pinAcc.id}_${pinAcc.username}_${hostUid}"
            key(sessionKey) {
                val viewModel: BaristamaViewModel = viewModel(
                    key = sessionKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            BaristamaViewModel(
                                repository = BaristamaRepository(app),
                                portalCache = LocalPortalCache(app),
                                currentUserId = hostUid,
                                userEmail = "",
                                userDisplayName = pinAcc.fullName,
                                initialPinAccount = pinAcc
                            )
                        }
                    }
                )
                val invalidatedReason by viewModel.sessionInvalidatedMessage.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(invalidatedReason) {
                    val reason = invalidatedReason
                    if (!reason.isNullOrBlank()) {
                        viewModel.markSessionOffline()
                        authErrorMessage = reason
                        authScreenConfig = portalCache.load().appConfig
                        activePinSession = null
                        lockedToAuthScreen = true
                        openAdminPortal = false
                    }
                }
                val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
                BaristamaTheme(appConfig = appConfig) {
                    MainAppShell(
                        viewModel = viewModel,
                        onSignOut = {
                            viewModel.markSessionOffline()
                            portalCache.setAutoRestoreSession(false)
                            authErrorMessage = null
                            authScreenConfig = portalCache.load().appConfig
                            activePinSession = null
                            lockedToAuthScreen = true
                            openAdminPortal = false
                        },
                        onLockForMemberLogin = {
                            viewModel.markSessionOffline()
                            portalCache.setAutoRestoreSession(false)
                            authErrorMessage = null
                            authScreenConfig = portalCache.load().appConfig
                            activePinSession = null
                            lockedToAuthScreen = true
                            openAdminPortal = false
                        }
                    )
                }
            }
        }

        firebaseUser != null && isAllowedAdminEmail(firebaseUser?.email) && !lockedToAuthScreen -> {
            val currentUser = firebaseUser!!
            key("google_${currentUser.uid}") {
                val viewModel: BaristamaViewModel = viewModel(
                    key = "google_${currentUser.uid}",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            BaristamaViewModel(
                                repository = BaristamaRepository(app),
                                portalCache = LocalPortalCache(app),
                                currentUserId = currentUser.uid,
                                userEmail = currentUser.email.orEmpty(),
                                userDisplayName = currentUser.displayName.orEmpty(),
                                initialPinAccount = null
                            )
                        }
                    }
                )
                val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
                BaristamaTheme(appConfig = appConfig) {
                    MainAppShell(
                        viewModel = viewModel,
                        onSignOut = {
                            authErrorMessage = null
                            authScreenConfig = portalCache.load().appConfig
                            activePinSession = null
                            lockedToAuthScreen = true
                            openAdminPortal = false
                            signOut(credentialManager, scope)
                        },
                        onLockForMemberLogin = {
                            authErrorMessage = null
                            authScreenConfig = portalCache.load().appConfig
                            activePinSession = null
                            lockedToAuthScreen = true
                            openAdminPortal = false
                        }
                    )
                }
            }
        }

        else -> {
            BaristamaTheme(appConfig = authScreenConfig) {
                AuthScreen(
                    initialAdminMode = openAdminPortal,
                    allowAutoGoogleSignIn = !lockedToAuthScreen && firebaseUser == null,
                    initialErrorMessage = authErrorMessage,
                    onConfigImported = { imported: BaristamaAppConfig ->
                        authScreenConfig = imported
                    },
                    onAdminGoogleSuccess = {
                        authErrorMessage = null
                        activePinSession = null
                        lockedToAuthScreen = false
                        openAdminPortal = false
                    },
                    onMemberPinSuccess = { memberSession ->
                        authErrorMessage = null
                        activePinSession = memberSession
                        lockedToAuthScreen = false
                        openAdminPortal = false
                    }
                )
            }
        }
    }
}
