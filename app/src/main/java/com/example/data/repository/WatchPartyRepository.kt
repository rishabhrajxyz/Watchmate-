package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.ChatMessage
import com.example.data.model.DEFAULT_NETFLIX_URL
import com.example.data.model.EmojiReaction
import com.example.data.model.RoomParticipant
import com.example.data.model.WATCH_PARTY_EMOJIS
import com.example.data.model.WatchRoom
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs
import kotlin.random.Random

class WatchPartyRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun currentDisplayName(): String {
        val raw = auth.currentUser?.displayName?.trim()
            ?: auth.currentUser?.email?.substringBefore("@")?.trim()
            ?: "Cinema Guest"
        return raw.ifBlank { "Cinema Guest" }.take(60)
    }

    fun deterministicAgoraUid(uid: String): Int {
        val hash = abs(uid.hashCode())
        return (hash % 900_000) + 100_000
    }

    fun observeUserRooms(): Flow<List<WatchRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<WatchRoom?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomCode"
        emitAll(
            db.collection("rooms").document(roomCode)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        WatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeParticipants(roomCode: String): Flow<List<RoomParticipant>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomCode/participants"
        emitAll(
            db.collection("rooms").document(roomCode).collection("participants")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RoomParticipant::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.joinedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(roomCode: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomCode/messages"
        emitAll(
            db.collection("rooms").document(roomCode).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ChatMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                            .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeReactions(roomCode: String): Flow<List<EmojiReaction>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomCode/reactions"
        emitAll(
            db.collection("rooms").document(roomCode).collection("reactions")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EmojiReaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<EmojiReaction> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                            .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(rawTitle: String): Result<String> {
        var docPath = "rooms"
        return try {
            val uid = requireUserId()
            val displayName = currentDisplayName()
            val cleanTitle = rawTitle.trim().ifBlank { "$displayName's Watch Party" }.take(80)

            var generatedCode = ""
            for (attempt in 0 until 6) {
                val candidate = Random.nextInt(100_000, 1_000_000).toString()
                val existing = db.collection("rooms").document(candidate).get().await()
                if (!existing.exists()) {
                    generatedCode = candidate
                    break
                }
            }
            if (generatedCode.isBlank()) {
                return Result.failure(IllegalStateException("Unable to allocate a unique 6-digit room code. Please retry."))
            }

            docPath = "rooms/$generatedCode"
            val roomPayload = mapOf(
                "roomCode" to generatedCode,
                "title" to cleanTitle,
                "hostUid" to uid,
                "hostName" to displayName,
                "allowAllControl" to false,
                "memberUids" to listOf(uid),
                "playing" to false,
                "positionSec" to 0.0,
                "mediaUrl" to DEFAULT_NETFLIX_URL,
                "lastActionByUid" to uid,
                "lastActionByName" to displayName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(generatedCode).set(roomPayload).await()

            upsertParticipantPresence(
                roomCode = generatedCode,
                micMuted = false,
                cameraEnabled = true,
                memberUids = listOf(uid)
            )

            Result.success(generatedCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String): Result<WatchRoom> {
        val code = rawCode.filter { it.isDigit() }
        if (code.length != 6) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-digit room code."))
        }
        val docPath = "rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(code)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                return Result.failure(IllegalArgumentException("Room $code was not found. Check the code and try again."))
            }
            val room = snapshot.toObject(
                WatchRoom::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Could not parse room $code."))

            val updatedMembers = if (uid in room.memberUids) {
                room.memberUids
            } else {
                if (room.memberUids.size >= 20) {
                    return Result.failure(IllegalStateException("Room $code is full (max 20 participants)."))
                }
                room.memberUids + uid
            }

            docRef.update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            upsertParticipantPresence(
                roomCode = code,
                micMuted = false,
                cameraEnabled = true,
                memberUids = updatedMembers
            )

            Result.success(room.copy(memberUids = updatedMembers))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertParticipantPresence(
        roomCode: String,
        micMuted: Boolean,
        cameraEnabled: Boolean,
        memberUids: List<String>
    ): Result<Unit> {
        if (!roomCode.matches(Regex("^[0-9]{6}$"))) {
            return Result.failure(IllegalArgumentException("Invalid room code"))
        }
        var docPath = "rooms/$roomCode/participants"
        return try {
            val uid = requireUserId()
            docPath = "rooms/$roomCode/participants/$uid"
            val normalizedMembers = (memberUids + uid).distinct().take(20)
            val displayName = currentDisplayName()
            val agoraUid = deterministicAgoraUid(uid)
            val docRef = db.collection("rooms").document(roomCode)
                .collection("participants").document(uid)

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to displayName,
                        "micMuted" to micMuted,
                        "cameraEnabled" to cameraEnabled,
                        "agoraUid" to agoraUid,
                        "memberUids" to normalizedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to uid,
                        "roomCode" to roomCode,
                        "displayName" to displayName,
                        "micMuted" to micMuted,
                        "cameraEnabled" to cameraEnabled,
                        "agoraUid" to agoraUid,
                        "memberUids" to normalizedMembers,
                        "joinedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomCode: String, isHost: Boolean): Result<Unit> {
        val docPath = "rooms/$roomCode"
        return try {
            val uid = requireUserId()
            val participantRef = db.collection("rooms").document(roomCode)
                .collection("participants").document(uid)
            try {
                participantRef.delete().await()
            } catch (_: Exception) {
                // Ignore if already removed
            }

            if (!isHost) {
                val roomRef = db.collection("rooms").document(roomCode)
                val snapshot = roomRef.get().await()
                val room = snapshot.toObject(WatchRoom::class.java)
                if (room != null && uid in room.memberUids && room.hostUid != uid) {
                    val remaining = room.memberUids.filter { it != uid }
                    if (remaining.isNotEmpty()) {
                        roomRef.update(
                            mapOf(
                                "memberUids" to remaining,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRoom(roomCode: String): Result<Unit> {
        val docPath = "rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("rooms").document(roomCode).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPlayback(
        roomCode: String,
        playing: Boolean,
        positionSec: Double,
        mediaUrl: String
    ): Result<Unit> {
        val docPath = "rooms/$roomCode"
        return try {
            val uid = requireUserId()
            val safePos = positionSec.coerceIn(0.0, 86400.0)
            val safeUrl = mediaUrl.trim().takeIf { it.startsWith("https://") && it.length <= 500 }
                ?: DEFAULT_NETFLIX_URL
            db.collection("rooms").document(roomCode).update(
                mapOf(
                    "playing" to playing,
                    "positionSec" to safePos,
                    "mediaUrl" to safeUrl,
                    "lastActionByUid" to uid,
                    "lastActionByName" to currentDisplayName(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setAllowAllControl(roomCode: String, allowAll: Boolean): Result<Unit> {
        val docPath = "rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("rooms").document(roomCode).update(
                mapOf(
                    "allowAllControl" to allowAll,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        roomCode: String,
        rawText: String,
        memberUids: List<String>
    ): Result<Unit> {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty() || cleanText.length > 500) {
            return Result.failure(IllegalArgumentException("Message must be 1 to 500 characters."))
        }
        val docPath = "rooms/$roomCode/messages"
        return try {
            val uid = requireUserId()
            val normalizedMembers = (memberUids + uid).distinct().take(20)
            val docRef = db.collection("rooms").document(roomCode)
                .collection("messages").document()
            docRef.set(
                mapOf(
                    "roomCode" to roomCode,
                    "senderUid" to uid,
                    "senderName" to currentDisplayName(),
                    "text" to cleanText,
                    "memberUids" to normalizedMembers,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendReaction(
        roomCode: String,
        emoji: String,
        memberUids: List<String>
    ): Result<Unit> {
        if (emoji !in WATCH_PARTY_EMOJIS) {
            return Result.failure(IllegalArgumentException("Unsupported reaction emoji."))
        }
        val docPath = "rooms/$roomCode/reactions"
        return try {
            val uid = requireUserId()
            val normalizedMembers = (memberUids + uid).distinct().take(20)
            val docRef = db.collection("rooms").document(roomCode)
                .collection("reactions").document()
            docRef.set(
                mapOf(
                    "roomCode" to roomCode,
                    "senderUid" to uid,
                    "senderName" to currentDisplayName(),
                    "emoji" to emoji,
                    "memberUids" to normalizedMembers,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
