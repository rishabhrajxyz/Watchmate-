package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.signOutGoogle
import com.example.data.repository.WatchPartyRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.WatchRoomScreen
import com.example.ui.theme.WatchMateTheme
import com.example.viewmodel.LobbyViewModel
import com.example.viewmodel.WatchRoomViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow

const val ROUTE_LOBBY = "lobby"
const val ROUTE_WATCH_ROOM = "watch_room/{roomCode}"

class MainActivity : ComponentActivity() {

    private val isInPipModeFlow = MutableStateFlow(false)
    private val pendingDeepLinkCodeFlow = MutableStateFlow<String?>(null)
    private var isInWatchRoom: Boolean = false

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLinkRoomCode(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isInPipMode by isInPipModeFlow.collectAsStateWithLifecycle()
            val pendingDeepLinkCode by pendingDeepLinkCodeFlow.collectAsStateWithLifecycle()

            WatchMateTheme {
                WatchMateAppContent(
                    windowSizeClass = windowSizeClass,
                    isInPipMode = isInPipMode,
                    pendingDeepLinkCode = pendingDeepLinkCode,
                    onDeepLinkConsumed = { pendingDeepLinkCodeFlow.value = null },
                    onWatchRoomActiveChanged = { active ->
                        isInWatchRoom = active
                        updateAutoPipParams(active)
                    },
                    onEnterPipRequested = { enterWatchPartyPip() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkRoomCode(intent)
    }

    private fun extractDeepLinkRoomCode(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "watchmate" && data.host == "join") {
            val candidate = data.lastPathSegment?.filter { it.isDigit() }
            if (candidate != null && candidate.length == 6) {
                pendingDeepLinkCodeFlow.value = candidate
            }
        }
    }

    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updateAutoPipParams(active: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            buildPipParams(autoEnter = active)?.let { params ->
                try {
                    setPictureInPictureParams(params)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun enterWatchPartyPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            buildPipParams(autoEnter = isInWatchRoom)?.let { params ->
                try {
                    enterPictureInPictureMode(params)
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isInWatchRoom && Build.VERSION.SDK_INT in Build.VERSION_CODES.O..Build.VERSION_CODES.R) {
            enterWatchPartyPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeFlow.value = isInPictureInPictureMode
    }
}

@Composable
fun WatchMateAppContent(
    windowSizeClass: WindowSizeClass,
    isInPipMode: Boolean,
    pendingDeepLinkCode: String?,
    onDeepLinkConsumed: () -> Unit,
    onWatchRoomActiveChanged: (Boolean) -> Unit,
    onEnterPipRequested: () -> Unit
) {
    val context = LocalContext.current
    val firebaseAuth = remember(context) {
        runCatching {
            val app = FirebaseApp.getApps(context).firstOrNull()
                ?: FirebaseApp.initializeApp(context)
            if (app != null) Firebase.auth else null
        }.getOrNull()
    }

    if (firebaseAuth == null) {
        LaunchedEffect(Unit) { onWatchRoomActiveChanged(false) }
        AuthScreen(
            onAuthSuccess = {},
            initialErrorMessage = "Firebase config (google-services.json) is missing in this build. Add the GOOGLE_SERVICES_JSON GitHub Secret and rebuild to enable Google Sign-In.",
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth.currentUser) }

    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        LaunchedEffect(Unit) { onWatchRoomActiveChanged(false) }
        AuthScreen(
            onAuthSuccess = { currentUser = firebaseAuth.currentUser },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        val uid = currentUser!!.uid
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }

        key(uid) {
            val repository = remember(uid) { WatchPartyRepository(context.applicationContext) }
            val navController = rememberNavController()

            NavHost(
                navController = navController,
                startDestination = ROUTE_LOBBY,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(route = ROUTE_LOBBY) {
                    LaunchedEffect(Unit) { onWatchRoomActiveChanged(false) }
                    val lobbyViewModel: LobbyViewModel = viewModel(
                        key = "lobby_$uid",
                        factory = viewModelFactory {
                            initializer { LobbyViewModel(repository) }
                        }
                    )
                    LobbyScreen(
                        viewModel = lobbyViewModel,
                        currentUserId = uid,
                        pendingDeepLinkCode = pendingDeepLinkCode,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        onEnterRoom = { roomCode ->
                            navController.navigate("watch_room/$roomCode") {
                                launchSingleTop = true
                            }
                        },
                        onSignOut = {
                            signOutGoogle(
                                credentialManager = credentialManager,
                                scope = scope
                            )
                        }
                    )
                }

                composable(
                    route = ROUTE_WATCH_ROOM,
                    arguments = listOf(navArgument("roomCode") { type = NavType.StringType })
                ) { backStackEntry ->
                    val roomCode = backStackEntry.arguments?.getString("roomCode").orEmpty()
                    DisposableEffect(roomCode) {
                        onWatchRoomActiveChanged(true)
                        onDispose { onWatchRoomActiveChanged(false) }
                    }

                    val roomViewModel: WatchRoomViewModel = viewModel(
                        key = "watch_room_${uid}_$roomCode",
                        factory = viewModelFactory {
                            initializer {
                                WatchRoomViewModel(
                                    roomCode = roomCode,
                                    currentUserId = uid,
                                    repository = repository,
                                    appContext = context.applicationContext
                                )
                            }
                        }
                    )

                    WatchRoomScreen(
                        viewModel = roomViewModel,
                        currentUserId = uid,
                        windowSizeClass = windowSizeClass,
                        isInPipMode = isInPipMode,
                        onEnterPipMode = onEnterPipRequested,
                        onLeaveRoom = {
                            navController.popBackStack(ROUTE_LOBBY, inclusive = false)
                        }
                    )
                }
            }
        }
    }
}
