package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.DEFAULT_NETFLIX_URL
import com.example.data.model.SyncStatus
import com.example.player.NetflixDrmWebView
import com.example.player.NetflixWebController
import com.example.rtc.FloatingVideoCallOverlay
import com.example.rtc.TabletVideoCallGrid
import com.example.ui.components.EmojiReactionBar
import com.example.ui.components.FloatingEmojiOverlay
import com.example.ui.components.LiveChatPanel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaSlate
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.OledVoid
import com.example.ui.theme.RubyPulse
import com.example.ui.theme.SyncedEmerald
import com.example.ui.theme.SyncedEmeraldContainer
import com.example.viewmodel.WatchRoomUiState
import com.example.viewmodel.WatchRoomViewModel

@Composable
fun WatchRoomScreen(
    viewModel: WatchRoomViewModel,
    currentUserId: String,
    windowSizeClass: WindowSizeClass,
    isInPipMode: Boolean,
    onEnterPipMode: () -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val engineMode by viewModel.callEngineMode.collectAsStateWithLifecycle()
    val remoteAgoraUids by viewModel.remoteAgoraUids.collectAsStateWithLifecycle()

    val webController = remember { NetflixWebController() }
    val isLargeScreen = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

    // Runtime Camera & Microphone permissions
    var hasCallPermissions by remember {
        mutableStateOf(hasCameraAndAudioPermissions(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.CAMERA] == true &&
            grants[Manifest.permission.RECORD_AUDIO] == true
        hasCallPermissions = granted
        if (granted) {
            viewModel.startVideoCallIfPermitted()
        } else {
            viewModel.showToast("Camera & mic permissions are needed for the video call")
        }
    }

    LaunchedEffect(hasCallPermissions) {
        if (hasCallPermissions) {
            viewModel.startVideoCallIfPermitted()
        }
    }

    // Apply incoming Firestore remote sync commands to the DRM Netflix WebView
    LaunchedEffect(viewModel, webController) {
        viewModel.remoteSyncCommands.collect { cmd ->
            if (cmd.mediaUrl != null) {
                webController.loadUrl(cmd.mediaUrl)
            }
            webController.applyRemoteSync(
                shouldPlay = cmd.shouldPlay,
                targetSec = cmd.positionSec,
                driftToleranceSec = cmd.driftToleranceSec
            )
        }
    }

    // Handle Android Back cleanly: close chat -> navigate WebView back -> leave room
    BackHandler {
        when {
            uiState.chatDrawerOpen -> viewModel.setChatDrawerOpen(false)
            webController.goBack() -> Unit
            else -> viewModel.leaveRoom(onDone = onLeaveRoom)
        }
    }

    val showSplitView = !isInPipMode && isLargeScreen && uiState.splitViewEnabled

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledVoid)
    ) {
        if (showSplitView) {
            // TABLET SIDE-BY-SIDE SPLIT VIEW: 70% Netflix Player + 30% Video Call Grid & Live Chat
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.70f)
                        .fillMaxHeight()
                ) {
                    PlayerAndOverlaysPane(
                        uiState = uiState,
                        webController = webController,
                        viewModel = viewModel,
                        isLargeScreen = isLargeScreen,
                        isInPipMode = false,
                        isSplitView = true,
                        onCopyCode = { copyRoomCode(context, uiState.roomCode, viewModel) },
                        onShareInvite = { shareRoomInvite(context, uiState.roomCode) },
                        onEnterPipMode = onEnterPipMode,
                        onLeave = { viewModel.leaveRoom(onDone = onLeaveRoom) }
                    )
                }

                VerticalDivider(color = CinemaBorder, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .weight(0.30f)
                        .fillMaxHeight()
                        .background(CinemaSlate)
                        .statusBarsPadding()
                ) {
                    TabletVideoCallGrid(
                        callManager = viewModel.callManager,
                        engineMode = engineMode,
                        participants = uiState.participants,
                        remoteAgoraUids = remoteAgoraUids,
                        localDisplayName = viewModel.localDisplayName,
                        micMuted = uiState.micMuted,
                        cameraEnabled = uiState.cameraEnabled,
                        useFrontCamera = uiState.useFrontCamera,
                        hasCallPermissions = hasCallPermissions,
                        onRequestPermissions = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                            )
                        },
                        onToggleMic = viewModel::toggleMic,
                        onToggleCamera = viewModel::toggleCamera,
                        onFlipCamera = viewModel::flipCamera
                    )
                    HorizontalDivider(color = CinemaBorder)
                    LiveChatPanel(
                        messages = uiState.messages,
                        currentUserId = currentUserId,
                        isTranslucentDrawer = false,
                        onSendMessage = viewModel::sendMessage,
                        onClose = null,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        } else {
            // MOBILE / FULL-SCREEN FLOATING MODE (and clean PiP mode)
            PlayerAndOverlaysPane(
                uiState = uiState,
                webController = webController,
                viewModel = viewModel,
                isLargeScreen = isLargeScreen,
                isInPipMode = isInPipMode,
                isSplitView = false,
                onCopyCode = { copyRoomCode(context, uiState.roomCode, viewModel) },
                onShareInvite = { shareRoomInvite(context, uiState.roomCode) },
                onEnterPipMode = onEnterPipMode,
                onLeave = { viewModel.leaveRoom(onDone = onLeaveRoom) }
            )

            // Draggable Floating Video Call Window (hidden in System PiP mode)
            if (!isInPipMode) {
                FloatingVideoCallOverlay(
                    callManager = viewModel.callManager,
                    engineMode = engineMode,
                    participants = uiState.participants,
                    remoteAgoraUids = remoteAgoraUids,
                    localDisplayName = viewModel.localDisplayName,
                    micMuted = uiState.micMuted,
                    cameraEnabled = uiState.cameraEnabled,
                    useFrontCamera = uiState.useFrontCamera,
                    hasCallPermissions = hasCallPermissions,
                    onRequestPermissions = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        )
                    },
                    onToggleMic = viewModel::toggleMic,
                    onToggleCamera = viewModel::toggleCamera,
                    onFlipCamera = viewModel::flipCamera
                )
            }

            // Translucent Slide-In Live Chat Drawer (works without pausing Netflix)
            AnimatedVisibility(
                visible = !isInPipMode && uiState.chatDrawerOpen,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                LiveChatPanel(
                    messages = uiState.messages,
                    currentUserId = currentUserId,
                    isTranslucentDrawer = true,
                    onSendMessage = viewModel::sendMessage,
                    onClose = { viewModel.setChatDrawerOpen(false) },
                    modifier = Modifier.width(320.dp)
                )
            }
        }

        // Transient cinema toast pill
        AnimatedVisibility(
            visible = !isInPipMode && uiState.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            uiState.toastMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ElevatedGlass.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.65f)),
                    shadowElevation = 8.dp
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = IceWhite,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerAndOverlaysPane(
    uiState: WatchRoomUiState,
    webController: NetflixWebController,
    viewModel: WatchRoomViewModel,
    isLargeScreen: Boolean,
    isInPipMode: Boolean,
    isSplitView: Boolean,
    onCopyCode: () -> Unit,
    onShareInvite: () -> Unit,
    onEnterPipMode: () -> Unit,
    onLeave: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Hardware-Accelerated Widevine DRM + Desktop-Mode Netflix WebView
        NetflixDrmWebView(
            initialUrl = uiState.room?.mediaUrl?.ifBlank { DEFAULT_NETFLIX_URL } ?: DEFAULT_NETFLIX_URL,
            controller = webController,
            onPlaybackEvent = viewModel::onLocalPlaybackEvent,
            onVideoDetected = viewModel::onVideoDetected,
            onUrlChanged = viewModel::onWebViewUrlChanged,
            modifier = Modifier.fillMaxSize()
        )

        if (isInPipMode) return

        // 2. 60fps Floating Scene Emoji Reactions Overlay (never intercepts player touches)
        FloatingEmojiOverlay(
            particles = uiState.floatingParticles,
            onParticleFinished = viewModel::removeFinishedParticle,
            modifier = Modifier.fillMaxSize()
        )

        // 3. Discreet "Show HUD" button when auto-hidden after 3s
        AnimatedVisibility(
            visible = !uiState.hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp)
        ) {
            Surface(
                onClick = { viewModel.toggleHudVisibility() },
                shape = RoundedCornerShape(50),
                color = OledVoid.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, CinemaBorder.copy(alpha = 0.8f)),
                modifier = Modifier.testTag("hud_reveal_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Show WatchMate controls",
                        tint = IceWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = uiState.roomCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = IceWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. Auto-Hiding Top Translucent Cinema HUD (auto-hides after 3 seconds)
        AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(OledVoid.copy(alpha = 0.88f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Leave + Room Code Copy/Share + Sync Status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onLeave,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ElevatedGlass.copy(alpha = 0.82f))
                            .testTag("leave_room_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.room_leave),
                            tint = IceWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Room Code Pill (Tap to copy)
                    Surface(
                        onClick = {
                            viewModel.onUserHudInteraction()
                            onCopyCode()
                        },
                        shape = RoundedCornerShape(50),
                        color = ElevatedGlass.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("room_code_copy_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = uiState.roomCode,
                                style = MaterialTheme.typography.labelMedium,
                                color = IceWhite,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.room_copy_code),
                                tint = RubyPulse,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            viewModel.onUserHudInteraction()
                            onShareInvite()
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ElevatedGlass.copy(alpha = 0.8f))
                            .testTag("share_invite_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.room_share_invite),
                            tint = IceWhite,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Sync Status Badge (tap to force resync)
                    SyncStatusPill(
                        syncStatus = uiState.syncStatus,
                        onClick = {
                            viewModel.onUserHudInteraction()
                            viewModel.forceManualResync()
                        }
                    )
                }

                // Right: Host Control Toggle, Browser Nav, Split-View (Tablet), PiP
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val room = uiState.room
                    if (room != null) {
                        val isHost = viewModel.isHost()
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (room.allowAllControl) SyncedEmeraldContainer else ElevatedGlass.copy(alpha = 0.85f),
                            border = BorderStroke(
                                1.dp,
                                if (room.allowAllControl) SyncedEmerald.copy(alpha = 0.7f) else CinemaBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .then(
                                    if (isHost) Modifier.clickable {
                                        viewModel.onUserHudInteraction()
                                        viewModel.toggleAllowAllControl()
                                    } else Modifier
                                )
                                .testTag("host_control_toggle_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (room.allowAllControl) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (room.allowAllControl) SyncedEmerald else RubyPulse,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (room.allowAllControl) {
                                        stringResource(R.string.room_everyone_control)
                                    } else {
                                        stringResource(R.string.room_host_control_only)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IceWhite
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            viewModel.onUserHudInteraction()
                            webController.goHome()
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ElevatedGlass.copy(alpha = 0.8f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = stringResource(R.string.cd_home),
                            tint = IceWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            viewModel.onUserHudInteraction()
                            webController.reload()
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ElevatedGlass.copy(alpha = 0.8f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_reload),
                            tint = IceWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (isLargeScreen) {
                        IconButton(
                            onClick = { viewModel.toggleSplitView() },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSplitView) CinemaCrimson else ElevatedGlass.copy(alpha = 0.8f)
                                )
                                .testTag("tablet_split_view_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ViewSidebar,
                                contentDescription = stringResource(R.string.room_split_view),
                                tint = IceWhite,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onEnterPipMode,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ElevatedGlass.copy(alpha = 0.8f))
                            .testTag("enter_pip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.room_pip_mode),
                            tint = IceWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 5. Auto-Hiding Bottom Translucent Emoji Reaction Bar + Live Chat Toggle
        AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, OledVoid.copy(alpha = 0.85f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EmojiReactionBar(
                    onEmojiTap = viewModel::sendEmojiReaction
                )

                if (!isSplitView) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        onClick = { viewModel.toggleChatDrawer() },
                        shape = CircleShape,
                        color = if (uiState.chatDrawerOpen) CinemaCrimson else ElevatedGlass.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, CinemaBorder),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("open_chat_drawer_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            BadgedBox(
                                badge = {
                                    if (uiState.unreadMessageCount > 0) {
                                        Badge(containerColor = CinemaCrimson) {
                                            Text(
                                                text = uiState.unreadMessageCount.coerceAtMost(99).toString(),
                                                color = IceWhite
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = stringResource(R.string.cd_open_chat),
                                    tint = IceWhite,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStatusPill(
    syncStatus: SyncStatus,
    onClick: () -> Unit
) {
    val (label, dotColor, bgColor) = when (syncStatus) {
        SyncStatus.SYNCED -> Triple(stringResource(R.string.room_sync_synced), SyncedEmerald, SyncedEmeraldContainer)
        SyncStatus.SYNCING -> Triple(stringResource(R.string.room_sync_syncing), AmberWarning, ElevatedGlass)
        SyncStatus.HOST_ONLY -> Triple("Host Sync", RubyPulse, CrimsonContainer)
        SyncStatus.READY -> Triple(stringResource(R.string.room_sync_ready), MutedSilver, ElevatedGlass)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f)),
        modifier = Modifier.testTag("sync_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Sync,
                contentDescription = null,
                tint = dotColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = IceWhite
            )
        }
    }
}

private fun hasCameraAndAudioPermissions(context: Context): Boolean {
    val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    return cam && mic
}

private fun copyRoomCode(context: Context, roomCode: String, viewModel: WatchRoomViewModel) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("WatchMate Room Code", roomCode))
    viewModel.showToast("Room code $roomCode copied")
}

private fun shareRoomInvite(context: Context, roomCode: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT,
            "Join my Netflix watch party on WatchMate! Room code: $roomCode\nwatchmate://join/$roomCode"
        )
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share WatchMate Invite"))
}
