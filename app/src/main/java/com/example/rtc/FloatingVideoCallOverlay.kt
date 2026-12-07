package com.example.rtc

import android.util.Log
import android.util.Size
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.CallEngineMode
import com.example.data.model.RoomParticipant
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaSlate
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OledVoid
import com.example.ui.theme.SyncedEmerald
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Draggable, resizable floating WebRTC video call overlay with Snap-to-Corner spring physics
 * and Minimize-to-Pill mode so subtitles and movie action stay unobstructed.
 */
@Composable
fun FloatingVideoCallOverlay(
    callManager: AgoraCallManager,
    engineMode: CallEngineMode,
    participants: List<RoomParticipant>,
    remoteAgoraUids: List<Int>,
    localDisplayName: String,
    micMuted: Boolean,
    cameraEnabled: Boolean,
    useFrontCamera: Boolean,
    hasCallPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    var minimizedToPill by remember { mutableStateOf(false) }
    var expandedSize by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = constraints.maxWidth.toFloat()
        val containerHeightPx = constraints.maxHeight.toFloat()

        val bubbleWidthDp = when {
            minimizedToPill -> 132.dp
            expandedSize -> 228.dp
            else -> 152.dp
        }
        val bubbleHeightDp = when {
            minimizedToPill -> 48.dp
            expandedSize -> 196.dp
            else -> 208.dp
        }

        val bubbleWidthPx = with(density) { bubbleWidthDp.toPx() }
        val bubbleHeightPx = with(density) { bubbleHeightDp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }
        val topSafePx = with(density) { (safePadding.calculateTopPadding() + 56.dp).toPx() }
        val bottomSafePx = with(density) { (safePadding.calculateBottomPadding() + 72.dp).toPx() }

        val minX = marginPx
        val maxX = (containerWidthPx - bubbleWidthPx - marginPx).coerceAtLeast(minX)
        val minY = topSafePx.coerceAtMost((containerHeightPx - bubbleHeightPx - marginPx).coerceAtLeast(marginPx))
        val maxY = (containerHeightPx - bubbleHeightPx - bottomSafePx).coerceAtLeast(minY)

        val offsetX = remember { Animatable(maxX) }
        val offsetY = remember { Animatable(minY) }
        var initialized by remember { mutableStateOf(false) }

        LaunchedEffect(maxX, maxY, minX, minY) {
            if (!initialized && containerWidthPx > 0f) {
                offsetX.snapTo(maxX)
                offsetY.snapTo(minY)
                initialized = true
            } else {
                offsetX.animateTo(offsetX.value.coerceIn(minX, maxX))
                offsetY.animateTo(offsetY.value.coerceIn(minY, maxY))
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .size(width = bubbleWidthDp, height = bubbleHeightDp)
                .pointerInput(minX, maxX, minY, maxY) {
                    detectDragGestures(
                        onDragEnd = {
                            // Snap to nearest corner with spring physics
                            val targetX = if (offsetX.value + bubbleWidthPx / 2f < containerWidthPx / 2f) minX else maxX
                            val targetY = if (offsetY.value + bubbleHeightPx / 2f < containerHeightPx / 2f) minY else maxY
                            val spec = spring<Float>(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                            scope.launch { offsetX.animateTo(targetX, spec) }
                            scope.launch { offsetY.animateTo(targetY, spec) }
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(minX, maxX))
                            offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(minY, maxY))
                        }
                    }
                }
                .testTag("floating_video_call_window")
        ) {
            AnimatedContent(
                targetState = minimizedToPill,
                label = "floating_call_mode"
            ) { isPill ->
                if (isPill) {
                    MinimizedCallPill(
                        participantCount = maxOf(participants.size, remoteAgoraUids.size + 1),
                        micMuted = micMuted,
                        onExpand = { minimizedToPill = false }
                    )
                } else {
                    ExpandedCallBubble(
                        callManager = callManager,
                        engineMode = engineMode,
                        remoteAgoraUids = remoteAgoraUids,
                        participants = participants,
                        localDisplayName = localDisplayName,
                        micMuted = micMuted,
                        cameraEnabled = cameraEnabled,
                        useFrontCamera = useFrontCamera,
                        hasCallPermissions = hasCallPermissions,
                        expandedSize = expandedSize,
                        onRequestPermissions = onRequestPermissions,
                        onToggleMic = onToggleMic,
                        onToggleCamera = onToggleCamera,
                        onFlipCamera = onFlipCamera,
                        onToggleResize = { expandedSize = !expandedSize },
                        onMinimize = { minimizedToPill = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimizedCallPill(
    participantCount: Int,
    micMuted: Boolean,
    onExpand: () -> Unit
) {
    Surface(
        onClick = onExpand,
        shape = RoundedCornerShape(50),
        color = ElevatedGlass.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.65f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxSize()
            .testTag("call_minimized_pill")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(SyncedEmerald)
            )
            Icon(
                imageVector = if (micMuted) Icons.Filled.MicOff else Icons.Filled.Call,
                contentDescription = stringResource(R.string.cd_expand_call),
                tint = if (micMuted) CinemaCrimson else IceWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "$participantCount live",
                style = MaterialTheme.typography.labelMedium,
                color = IceWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpandedCallBubble(
    callManager: AgoraCallManager,
    engineMode: CallEngineMode,
    remoteAgoraUids: List<Int>,
    participants: List<RoomParticipant>,
    localDisplayName: String,
    micMuted: Boolean,
    cameraEnabled: Boolean,
    useFrontCamera: Boolean,
    hasCallPermissions: Boolean,
    expandedSize: Boolean,
    onRequestPermissions: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleResize: () -> Unit,
    onMinimize: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CinemaSlate.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, CinemaBorder.copy(alpha = 0.9f)),
        shadowElevation = 14.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Video feed layer
            if (!hasCallPermissions) {
                PermissionPromptTile(onRequestPermissions = onRequestPermissions)
            } else if (engineMode == CallEngineMode.AGORA_LIVE && remoteAgoraUids.isNotEmpty() && expandedSize) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AgoraRemoteVideoView(
                        callManager = callManager,
                        uid = remoteAgoraUids.first(),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    )
                    LocalVideoFeedTile(
                        callManager = callManager,
                        engineMode = engineMode,
                        cameraEnabled = cameraEnabled,
                        useFrontCamera = useFrontCamera,
                        displayName = localDisplayName,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    )
                }
            } else {
                LocalVideoFeedTile(
                    callManager = callManager,
                    engineMode = engineMode,
                    cameraEnabled = cameraEnabled,
                    useFrontCamera = useFrontCamera,
                    displayName = localDisplayName,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Top status & window controls bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(OledVoid.copy(alpha = 0.78f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (engineMode == CallEngineMode.AGORA_LIVE) SyncedEmerald else CinemaCrimson)
                    )
                    Text(
                        text = if (engineMode == CallEngineMode.AGORA_LIVE) {
                            stringResource(R.string.call_live_badge)
                        } else {
                            stringResource(R.string.call_local_preview_badge)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = IceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(OledVoid.copy(alpha = 0.55f))
                            .clickable(onClick = onToggleResize)
                            .testTag("call_resize_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (expandedSize) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                            contentDescription = stringResource(R.string.cd_resize_call),
                            tint = IceWhite,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(OledVoid.copy(alpha = 0.55f))
                            .clickable(onClick = onMinimize)
                            .testTag("call_minimize_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = stringResource(R.string.cd_minimize_call),
                            tint = IceWhite,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Bottom quick-controls bar (Mic, Camera, Flip)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, OledVoid.copy(alpha = 0.88f))
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BubbleControlButton(
                    icon = if (micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.cd_mic_toggle),
                    isAlert = micMuted,
                    testTag = "call_mic_button",
                    onClick = onToggleMic
                )
                BubbleControlButton(
                    icon = if (cameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                    contentDescription = stringResource(R.string.cd_camera_toggle),
                    isAlert = !cameraEnabled,
                    testTag = "call_camera_button",
                    onClick = onToggleCamera
                )
                BubbleControlButton(
                    icon = Icons.Filled.Cameraswitch,
                    contentDescription = stringResource(R.string.cd_flip_camera),
                    isAlert = false,
                    testTag = "call_flip_camera_button",
                    onClick = onFlipCamera
                )
            }
        }
    }
}

@Composable
private fun BubbleControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isAlert: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (isAlert) CinemaCrimson else ElevatedGlass.copy(alpha = 0.88f))
            .border(1.dp, if (isAlert) CinemaCrimson else CinemaBorder, CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = IceWhite,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun PermissionPromptTile(onRequestPermissions: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaSlate)
            .padding(10.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Videocam,
            contentDescription = null,
            tint = CinemaCrimson,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.call_grant_permissions),
            style = MaterialTheme.typography.labelSmall,
            color = IceWhite,
            maxLines = 2
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = onRequestPermissions,
            colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .height(34.dp)
                .testTag("grant_call_permissions_button")
        ) {
            Text("Allow", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun LocalVideoFeedTile(
    callManager: AgoraCallManager,
    engineMode: CallEngineMode,
    cameraEnabled: Boolean,
    useFrontCamera: Boolean,
    displayName: String,
    modifier: Modifier = Modifier
) {
    if (!cameraEnabled) {
        AvatarPlaceholderTile(displayName = displayName, modifier = modifier)
        return
    }

    if (engineMode == CallEngineMode.AGORA_LIVE) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    callManager.setupLocalVideo(this)
                }
            }
        )
    } else {
        CameraXLocalPreview(
            useFrontCamera = useFrontCamera,
            modifier = modifier
        )
    }
}

@Composable
fun AgoraRemoteVideoView(
    callManager: AgoraCallManager,
    uid: Int,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                callManager.setupRemoteVideo(uid, this)
            }
        }
    )
}

@Suppress("DEPRECATION")
@Composable
fun CameraXLocalPreview(
    useFrontCamera: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                boundProvider = provider
                val preview = Preview.Builder()
                    // Cap camera preview to 360p for low thermal load alongside DRM playback
                    .setTargetResolution(Size(640, 360))
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val selector = if (useFrontCamera && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }

                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (e: Exception) {
                Log.w("CameraXLocalPreview", "Camera preview unavailable: ${e.message}")
            }
        }, executor)

        onDispose {
            try {
                boundProvider?.unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
fun AvatarPlaceholderTile(
    displayName: String,
    modifier: Modifier = Modifier
) {
    val initials = displayName.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "WM" }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(listOf(CinemaSlate, ElevatedGlass))
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CinemaCrimson.copy(alpha = 0.25f))
                    .border(1.5.dp, CinemaCrimson, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelSmall,
                color = IceWhite.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/**
 * Tablet Side-by-Side Split View (30% pane) Video Call Grid + Controls.
 */
@Composable
fun TabletVideoCallGrid(
    callManager: AgoraCallManager,
    engineMode: CallEngineMode,
    participants: List<RoomParticipant>,
    remoteAgoraUids: List<Int>,
    localDisplayName: String,
    micMuted: Boolean,
    cameraEnabled: Boolean,
    useFrontCamera: Boolean,
    hasCallPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CinemaSlate)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(SyncedEmerald)
                )
                Text(
                    text = "Video Call (${maxOf(participants.size, remoteAgoraUids.size + 1)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onToggleMic, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.cd_mic_toggle),
                        tint = if (micMuted) CinemaCrimson else IceWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onToggleCamera, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (cameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                        contentDescription = stringResource(R.string.cd_camera_toggle),
                        tint = if (!cameraEnabled) CinemaCrimson else IceWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onFlipCamera, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_flip_camera),
                        tint = IceWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (!hasCallPermissions) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ElevatedGlass,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                PermissionPromptTile(onRequestPermissions = onRequestPermissions)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (remoteAgoraUids.isEmpty() && participants.size <= 1) 1 else 2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                item(key = "local_tile") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, CinemaCrimson.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    ) {
                        LocalVideoFeedTile(
                            callManager = callManager,
                            engineMode = engineMode,
                            cameraEnabled = cameraEnabled,
                            useFrontCamera = useFrontCamera,
                            displayName = "$localDisplayName (You)",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                if (engineMode == CallEngineMode.AGORA_LIVE) {
                    items(remoteAgoraUids, key = { "agora_$it" }) { remoteUid ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, CinemaBorder, RoundedCornerShape(12.dp))
                        ) {
                            AgoraRemoteVideoView(
                                callManager = callManager,
                                uid = remoteUid,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    val otherParticipants = participants.filter { it.displayName != localDisplayName }
                    items(otherParticipants, key = { "p_${it.uid}" }) { participant ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, CinemaBorder, RoundedCornerShape(12.dp))
                        ) {
                            AvatarPlaceholderTile(
                                displayName = participant.displayName,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}
