package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CallEngineMode
import com.example.data.model.ChatMessage
import com.example.data.model.DEFAULT_NETFLIX_URL
import com.example.data.model.DRIFT_TOLERANCE_SECONDS
import com.example.data.model.EmojiReaction
import com.example.data.model.FloatingEmojiParticle
import com.example.data.model.RoomParticipant
import com.example.data.model.SyncStatus
import com.example.data.model.WatchRoom
import com.example.data.repository.WatchPartyRepository
import com.example.player.LocalPlaybackEvent
import com.example.rtc.AgoraCallManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

data class RemoteSyncCommand(
    val shouldPlay: Boolean,
    val positionSec: Double,
    val driftToleranceSec: Double = DRIFT_TOLERANCE_SECONDS,
    val mediaUrl: String? = null
)

data class WatchRoomUiState(
    val roomCode: String = "",
    val room: WatchRoom? = null,
    val participants: List<RoomParticipant> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val floatingParticles: List<FloatingEmojiParticle> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.READY,
    val hasDetectedVideo: Boolean = false,
    val currentUrl: String = DEFAULT_NETFLIX_URL,
    val hudVisible: Boolean = true,
    val chatDrawerOpen: Boolean = false,
    val unreadMessageCount: Int = 0,
    val micMuted: Boolean = false,
    val cameraEnabled: Boolean = true,
    val useFrontCamera: Boolean = true,
    val splitViewEnabled: Boolean = false,
    val toastMessage: String? = null,
    val errorMessage: String? = null
)

class WatchRoomViewModel(
    private val roomCode: String,
    private val currentUserId: String,
    private val repository: WatchPartyRepository,
    appContext: Context
) : ViewModel() {

    val callManager = AgoraCallManager(appContext)
    val callEngineMode: StateFlow<CallEngineMode> = callManager.engineMode
    val remoteAgoraUids: StateFlow<List<Int>> = callManager.remoteUids

    private val _uiState = MutableStateFlow(WatchRoomUiState(roomCode = roomCode))
    val uiState: StateFlow<WatchRoomUiState> = _uiState.asStateFlow()

    private val _remoteSyncCommands = MutableSharedFlow<RemoteSyncCommand>(extraBufferCapacity = 16)
    val remoteSyncCommands: SharedFlow<RemoteSyncCommand> = _remoteSyncCommands.asSharedFlow()

    private var localVideoPositionSec: Double = 0.0
    private var localVideoPaused: Boolean = true
    private var lastAppliedRoomUpdateMs: Long = 0L
    private var lastSyncOutboundMs: Long = 0L
    private var hudAutoHideJob: Job? = null
    private var seenMessageCount: Int = 0
    private val seenReactionIds = mutableSetOf<String>()
    private val joinedAtEpochSec: Long = System.currentTimeMillis() / 1000L

    val localDisplayName: String = repository.currentDisplayName()

    private val roomFlow = repository.observeRoom(roomCode)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _uiState.update { it.copy(errorMessage = (firestoreError ?: error).message ?: "Sync stream interrupted.") }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val participantsFlow = repository.observeParticipants(roomCode)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val messagesFlow = repository.observeMessages(roomCode)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val reactionsFlow = repository.observeReactions(roomCode)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        collectRoomUpdates()
        collectParticipants()
        collectMessages()
        collectReactions()
        scheduleHudAutoHide()
    }

    private fun collectRoomUpdates() {
        viewModelScope.launch {
            var lastSyncedMembers: List<String> = emptyList()
            roomFlow.collect { room ->
                if (room == null) return@collect
                _uiState.update { state ->
                    state.copy(
                        room = room,
                        syncStatus = computeSyncStatus(room, state.hasDetectedVideo)
                    )
                }

                // Keep local participant doc memberUids synced when new friends join
                if (room.memberUids != lastSyncedMembers && currentUserId in room.memberUids) {
                    lastSyncedMembers = room.memberUids
                    repository.upsertParticipantPresence(
                        roomCode = roomCode,
                        micMuted = _uiState.value.micMuted,
                        cameraEnabled = _uiState.value.cameraEnabled,
                        memberUids = room.memberUids
                    )
                }

                // Apply remote playback sync if another participant triggered a change
                val updateEpochMs = (room.updatedAt?.seconds ?: 0L) * 1000L +
                    ((room.updatedAt?.nanoseconds ?: 0) / 1_000_000L)
                val isFromOtherUser = room.lastActionByUid.isNotBlank() &&
                    room.lastActionByUid != currentUserId

                if (isFromOtherUser && updateEpochMs > lastAppliedRoomUpdateMs) {
                    lastAppliedRoomUpdateMs = updateEpochMs
                    val drift = abs(localVideoPositionSec - room.positionSec)
                    val playStateMismatch = localVideoPaused == room.playing
                    if (drift > DRIFT_TOLERANCE_SECONDS || playStateMismatch) {
                        _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
                        _remoteSyncCommands.tryEmit(
                            RemoteSyncCommand(
                                shouldPlay = room.playing,
                                positionSec = room.positionSec,
                                driftToleranceSec = DRIFT_TOLERANCE_SECONDS,
                                mediaUrl = room.mediaUrl.takeIf { it.contains("/watch/") && it != _uiState.value.currentUrl }
                            )
                        )
                        delay(700)
                        _uiState.update { state ->
                            state.copy(syncStatus = computeSyncStatus(room, state.hasDetectedVideo))
                        }
                    }
                }
            }
        }
    }

    private fun collectParticipants() {
        viewModelScope.launch {
            participantsFlow.collect { list ->
                _uiState.update { it.copy(participants = list) }
            }
        }
    }

    private fun collectMessages() {
        viewModelScope.launch {
            messagesFlow.collect { list ->
                val state = _uiState.value
                val delta = (list.size - seenMessageCount).coerceAtLeast(0)
                val nextUnread = if (state.chatDrawerOpen) {
                    seenMessageCount = list.size
                    0
                } else {
                    val remoteNew = list.takeLast(delta).count { it.senderUid != currentUserId }
                    seenMessageCount = list.size
                    state.unreadMessageCount + remoteNew
                }
                _uiState.update { it.copy(messages = list, unreadMessageCount = nextUnread) }
            }
        }
    }

    private fun collectReactions() {
        viewModelScope.launch {
            reactionsFlow.collect { reactions ->
                val newlyArrived = reactions.filter { rx ->
                    val rxSec = rx.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)
                    rx.id.isNotBlank() &&
                        rx.id !in seenReactionIds &&
                        rxSec >= joinedAtEpochSec - 3L
                }
                if (newlyArrived.isNotEmpty()) {
                    newlyArrived.forEach { seenReactionIds.add(it.id) }
                    val newParticles = newlyArrived.map { rx ->
                        FloatingEmojiParticle(
                            id = rx.id,
                            emoji = rx.emoji,
                            senderName = if (rx.senderUid == currentUserId) "You" else rx.senderName,
                            startXFraction = Random.nextFloat() * 0.68f + 0.16f,
                            swayAmplitudeDp = Random.nextFloat() * 24f + 12f
                        )
                    }
                    _uiState.update { state ->
                        state.copy(floatingParticles = (state.floatingParticles + newParticles).takeLast(24))
                    }
                }
            }
        }
    }

    fun startVideoCallIfPermitted() {
        val state = _uiState.value
        callManager.startCall(
            roomCode = roomCode,
            localAgoraUid = repository.deterministicAgoraUid(currentUserId),
            micMuted = state.micMuted,
            cameraEnabled = state.cameraEnabled
        )
    }

    fun canControlPlayback(): Boolean {
        val room = _uiState.value.room ?: return false
        return room.hostUid == currentUserId || room.allowAllControl
    }

    fun isHost(): Boolean = _uiState.value.room?.hostUid == currentUserId

    private fun computeSyncStatus(room: WatchRoom?, hasVideo: Boolean): SyncStatus {
        if (room == null || !hasVideo) return SyncStatus.READY
        if (room.hostUid != currentUserId && !room.allowAllControl) return SyncStatus.HOST_ONLY
        return SyncStatus.SYNCED
    }

    fun onWebViewUrlChanged(url: String) {
        _uiState.update { it.copy(currentUrl = url) }
    }

    fun onVideoDetected(hasVideo: Boolean, pageUrl: String) {
        _uiState.update { state ->
            state.copy(
                hasDetectedVideo = hasVideo,
                currentUrl = pageUrl.ifBlank { state.currentUrl },
                syncStatus = computeSyncStatus(state.room, hasVideo)
            )
        }
        // When a guest's video element finishes mounting, immediately snap to room's live timestamp
        val room = _uiState.value.room
        if (hasVideo && room != null && room.lastActionByUid != currentUserId && room.positionSec > 1.0) {
            _remoteSyncCommands.tryEmit(
                RemoteSyncCommand(
                    shouldPlay = room.playing,
                    positionSec = room.positionSec,
                    driftToleranceSec = DRIFT_TOLERANCE_SECONDS
                )
            )
        }
    }

    fun onLocalPlaybackEvent(event: LocalPlaybackEvent) {
        localVideoPositionSec = event.positionSec
        localVideoPaused = event.paused

        if (event.eventType == "heartbeat") return

        val room = _uiState.value.room ?: return
        if (!canControlPlayback()) {
            // Host-only mode active: softly re-align guest to host's authoritative state
            val drift = abs(event.positionSec - room.positionSec)
            if (drift > DRIFT_TOLERANCE_SECONDS || event.paused == room.playing) {
                _remoteSyncCommands.tryEmit(
                    RemoteSyncCommand(
                        shouldPlay = room.playing,
                        positionSec = room.positionSec,
                        driftToleranceSec = DRIFT_TOLERANCE_SECONDS
                    )
                )
                showToast("Host controls playback right now")
            }
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastSyncOutboundMs < 350L) return
        lastSyncOutboundMs = now

        val targetPlaying = when (event.eventType) {
            "play" -> true
            "pause" -> false
            else -> !event.paused
        }

        viewModelScope.launch {
            _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
            val result = repository.syncPlayback(
                roomCode = roomCode,
                playing = targetPlaying,
                positionSec = event.positionSec,
                mediaUrl = event.pageUrl.ifBlank { _uiState.value.currentUrl }
            )
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(syncStatus = SyncStatus.SYNCED) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            syncStatus = SyncStatus.READY,
                            toastMessage = err.localizedMessage ?: "Sync update failed"
                        )
                    }
                }
            )
        }
    }

    fun forceManualResync() {
        val room = _uiState.value.room ?: return
        _remoteSyncCommands.tryEmit(
            RemoteSyncCommand(
                shouldPlay = room.playing,
                positionSec = room.positionSec,
                driftToleranceSec = 0.25
            )
        )
        showToast("Resynced to room timestamp")
    }

    fun toggleAllowAllControl() {
        val room = _uiState.value.room ?: return
        if (room.hostUid != currentUserId) return
        val next = !room.allowAllControl
        viewModelScope.launch {
            val result = repository.setAllowAllControl(roomCode, next)
            result.fold(
                onSuccess = {
                    showToast(if (next) "Everyone can now control playback" else "Playback locked to Host only")
                },
                onFailure = { err ->
                    showToast(err.localizedMessage ?: "Failed to update control permissions")
                }
            )
        }
    }

    fun toggleMic() {
        val nextMuted = !_uiState.value.micMuted
        _uiState.update { it.copy(micMuted = nextMuted) }
        callManager.setMicMuted(nextMuted)
        syncLocalParticipantState()
    }

    fun toggleCamera() {
        val nextEnabled = !_uiState.value.cameraEnabled
        _uiState.update { it.copy(cameraEnabled = nextEnabled) }
        callManager.setCameraEnabled(nextEnabled)
        syncLocalParticipantState()
    }

    fun flipCamera() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
        callManager.switchCamera()
    }

    private fun syncLocalParticipantState() {
        val state = _uiState.value
        val members = state.room?.memberUids ?: listOf(currentUserId)
        viewModelScope.launch {
            repository.upsertParticipantPresence(
                roomCode = roomCode,
                micMuted = state.micMuted,
                cameraEnabled = state.cameraEnabled,
                memberUids = members
            )
        }
    }

    fun sendMessage(text: String) {
        val members = _uiState.value.room?.memberUids ?: listOf(currentUserId)
        viewModelScope.launch {
            val result = repository.sendMessage(roomCode, text, members)
            result.onFailure { err ->
                showToast(err.localizedMessage ?: "Failed to send message")
            }
        }
    }

    fun sendEmojiReaction(emoji: String) {
        val members = _uiState.value.room?.memberUids ?: listOf(currentUserId)
        // Optimistic immediate local particle burst at 60fps
        val localId = "local_${System.currentTimeMillis()}_${Random.nextInt(1000)}"
        val optimistic = FloatingEmojiParticle(
            id = localId,
            emoji = emoji,
            senderName = "You",
            startXFraction = Random.nextFloat() * 0.68f + 0.16f,
            swayAmplitudeDp = Random.nextFloat() * 24f + 12f
        )
        _uiState.update { state ->
            state.copy(floatingParticles = (state.floatingParticles + optimistic).takeLast(24))
        }
        onUserHudInteraction()
        viewModelScope.launch {
            repository.sendReaction(roomCode, emoji, members)
        }
    }

    fun removeFinishedParticle(id: String) {
        _uiState.update { state ->
            state.copy(floatingParticles = state.floatingParticles.filterNot { it.id == id })
        }
    }

    fun toggleChatDrawer() {
        val nextOpen = !_uiState.value.chatDrawerOpen
        _uiState.update {
            it.copy(
                chatDrawerOpen = nextOpen,
                unreadMessageCount = if (nextOpen) 0 else it.unreadMessageCount,
                hudVisible = true
            )
        }
        if (nextOpen) {
            hudAutoHideJob?.cancel()
        } else {
            scheduleHudAutoHide()
        }
    }

    fun setChatDrawerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                chatDrawerOpen = open,
                unreadMessageCount = if (open) 0 else it.unreadMessageCount
            )
        }
        if (open) hudAutoHideJob?.cancel() else scheduleHudAutoHide()
    }

    fun toggleSplitView() {
        _uiState.update { it.copy(splitViewEnabled = !it.splitViewEnabled) }
        onUserHudInteraction()
    }

    fun toggleHudVisibility() {
        val next = !_uiState.value.hudVisible
        _uiState.update { it.copy(hudVisible = next) }
        if (next && !_uiState.value.chatDrawerOpen) {
            scheduleHudAutoHide()
        } else {
            hudAutoHideJob?.cancel()
        }
    }

    fun onUserHudInteraction() {
        _uiState.update { it.copy(hudVisible = true) }
        if (!_uiState.value.chatDrawerOpen) {
            scheduleHudAutoHide()
        }
    }

    private fun scheduleHudAutoHide() {
        hudAutoHideJob?.cancel()
        hudAutoHideJob = viewModelScope.launch {
            delay(3000L)
            if (!_uiState.value.chatDrawerOpen) {
                _uiState.update { it.copy(hudVisible = false) }
            }
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
        viewModelScope.launch {
            delay(2400L)
            _uiState.update { current ->
                if (current.toastMessage == message) current.copy(toastMessage = null) else current
            }
        }
    }

    fun leaveRoom(onDone: () -> Unit) {
        val host = isHost()
        callManager.leaveAndDestroy()
        viewModelScope.launch {
            repository.leaveRoom(roomCode, isHost = host)
            onDone()
        }
    }

    override fun onCleared() {
        super.onCleared()
        hudAutoHideJob?.cancel()
        callManager.leaveAndDestroy()
    }
}
