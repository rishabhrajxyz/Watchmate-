package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

val WATCH_PARTY_EMOJIS = listOf("😂", "😱", "❤️", "🔥", "😭", "👏")

const val DEFAULT_NETFLIX_URL = "https://www.netflix.com/browse"
const val DRIFT_TOLERANCE_SECONDS = 1.5

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SyncStatus {
    READY,
    SYNCED,
    SYNCING,
    HOST_ONLY
}

enum class CallEngineMode {
    AGORA_LIVE,
    LOCAL_CAMERA_FALLBACK
}

@Keep
@IgnoreExtraProperties
data class WatchRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val title: String = "Netflix Watch Party",
    val hostUid: String = "",
    val hostName: String = "Host",
    val allowAllControl: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val playing: Boolean = false,
    val positionSec: Double = 0.0,
    val mediaUrl: String = DEFAULT_NETFLIX_URL,
    val lastActionByUid: String = "",
    val lastActionByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomParticipant(
    @DocumentId val id: String = "",
    val uid: String = "",
    val roomCode: String = "",
    val displayName: String = "Guest",
    val micMuted: Boolean = false,
    val cameraEnabled: Boolean = true,
    val agoraUid: Int = 0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val senderUid: String = "",
    val senderName: String = "Guest",
    val text: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmojiReaction(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val senderUid: String = "",
    val senderName: String = "Guest",
    val emoji: String = "🔥",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class FloatingEmojiParticle(
    val id: String,
    val emoji: String,
    val senderName: String,
    val startXFraction: Float,
    val swayAmplitudeDp: Float,
    val createdAtMs: Long = System.currentTimeMillis()
)
