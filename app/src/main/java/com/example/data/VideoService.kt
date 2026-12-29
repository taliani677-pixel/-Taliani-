package com.example.data

import com.example.model.RoomMessage
import com.example.model.RoomParticipant
import com.example.model.RoomStatus
import com.example.model.UserProfile
import com.example.model.VideoRoom
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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
import kotlin.random.Random

/**
 * VideoService mirrors video_service.dart, providing real-time Firestore streams
 * and crash-safe Result<T> mutations aligned 1:1 with firestore.rules.
 */
class VideoService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- User Profile (/users/{userId}) ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                },
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val snap = ref.get().await()
            val safeName = displayName.trim().ifBlank { "مستخدم Vibo" }.take(60)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.takeIf { it.isNotBlank() }?.take(160),
                    "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        bio: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim()
            require(cleanName.length in 1..60) { "Display name must be between 1 and 60 characters" }
            val cleanBio = bio.trim().take(200)
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "displayName" to cleanName,
                    "bio" to cleanBio,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Video Rooms (/rooms/{roomId}) ---

    fun observeMyRooms(userId: String): Flow<List<VideoRoom>> = flow {
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(VideoRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                },
        )
    }

    fun observeRoom(roomCode: String, userId: String): Flow<VideoRoom?> = flow {
        val path = "rooms/$roomCode"
        emitAll(
            db.collection("rooms").document(roomCode)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(VideoRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                },
        )
    }

    suspend fun createRoom(
        title: String,
        description: String,
        hostName: String,
        hostPhotoUrl: String?,
    ): Result<VideoRoom> {
        var docPath = "rooms"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.length in 1..80) { "Room title must be 1..80 chars" }
            val cleanDesc = description.trim().take(200)
            val cleanHost = hostName.trim().ifBlank { "مضيف Vibo" }.take(60)
            val code = generateRoomCode()
            val roomRef = db.collection("rooms").document(code)
            docPath = roomRef.path

            val payload = mapOf(
                "title" to cleanTitle,
                "description" to cleanDesc.takeIf { it.isNotEmpty() },
                "hostId" to uid,
                "hostName" to cleanHost,
                "roomCode" to code,
                "status" to RoomStatus.ACTIVE.raw,
                "memberUids" to listOf(uid),
                "participantCount" to 1,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            roomRef.set(payload).await()

            // Immediately register host presence inside participants subcollection
            upsertParticipantDoc(
                roomCode = code,
                uid = uid,
                displayName = cleanHost,
                photoUrl = hostPhotoUrl,
                memberUids = listOf(uid),
                cameraOn = true,
                micOn = true,
                handRaised = false,
            )

            val created = VideoRoom(
                id = code,
                title = cleanTitle,
                description = cleanDesc.takeIf { it.isNotEmpty() },
                hostId = uid,
                hostName = cleanHost,
                roomCode = code,
                status = RoomStatus.ACTIVE.raw,
                memberUids = listOf(uid),
                participantCount = 1L,
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(
        rawCode: String,
        displayName: String,
        photoUrl: String?,
    ): Result<VideoRoom> {
        val code = rawCode.trim().uppercase()
        var docPath = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 4..24 && code.matches(Regex("^[A-Za-z0-9_-]+$"))) {
                "INVALID_CODE"
            }
            val roomRef = db.collection("rooms").document(code)
            docPath = roomRef.path
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("ROOM_NOT_FOUND"))
            }
            val room = snap.toObject(VideoRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("ROOM_NOT_FOUND"))

            if (room.parsedStatus == RoomStatus.ENDED) {
                return Result.failure(IllegalStateException("ROOM_ENDED"))
            }

            val updatedMembers = if (uid in room.memberUids) {
                room.memberUids
            } else {
                if (room.memberUids.size >= 16) {
                    return Result.failure(IllegalStateException("ROOM_FULL"))
                }
                val next = room.memberUids + uid
                roomRef.update(
                    mapOf(
                        "memberUids" to next,
                        "participantCount" to next.size,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
                next
            }

            upsertParticipantDoc(
                roomCode = code,
                uid = uid,
                displayName = displayName.trim().ifBlank { "مشارك" }.take(60),
                photoUrl = photoUrl,
                memberUids = updatedMembers,
                cameraOn = true,
                micOn = true,
                handRaised = false,
            )

            Result.success(room.copy(memberUids = updatedMembers, participantCount = updatedMembers.size.toLong()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(room: VideoRoom): Result<Unit> {
        var docPath = "rooms/${room.roomCode}"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("rooms").document(room.roomCode)
            docPath = roomRef.path

            // Delete own participant presence doc first
            try {
                roomRef.collection("participants").document(uid).delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }

            if (room.hostId != uid && room.parsedStatus == RoomStatus.ACTIVE && uid in room.memberUids) {
                val remaining = room.memberUids.filter { it != uid }
                if (remaining.isNotEmpty()) {
                    roomRef.update(
                        mapOf(
                            "memberUids" to remaining,
                            "participantCount" to remaining.size,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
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

    suspend fun endRoom(roomCode: String): Result<Unit> {
        val docPath = "rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("rooms").document(roomCode)
                .update(
                    mapOf(
                        "status" to RoomStatus.ENDED.raw,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Participants (/rooms/{roomId}/participants/{participantId}) ---

    fun observeParticipants(roomCode: String, userId: String): Flow<List<RoomParticipant>> = flow {
        val path = "rooms/$roomCode/participants"
        emitAll(
            db.collection("rooms").document(roomCode)
                .collection("participants")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RoomParticipant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.joinedAt }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                },
        )
    }

    private suspend fun upsertParticipantDoc(
        roomCode: String,
        uid: String,
        displayName: String,
        photoUrl: String?,
        memberUids: List<String>,
        cameraOn: Boolean,
        micOn: Boolean,
        handRaised: Boolean,
    ) {
        val ref = db.collection("rooms").document(roomCode)
            .collection("participants").document(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val payload = mapOf(
                "userId" to uid,
                "displayName" to displayName,
                "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(500),
                "cameraOn" to cameraOn,
                "micOn" to micOn,
                "handRaised" to handRaised,
                "memberUids" to memberUids,
                "joinedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
        } else {
            ref.update(
                mapOf(
                    "displayName" to displayName,
                    "cameraOn" to cameraOn,
                    "micOn" to micOn,
                    "handRaised" to handRaised,
                    "memberUids" to memberUids,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }
    }

    suspend fun updateParticipantMedia(
        roomCode: String,
        displayName: String,
        photoUrl: String?,
        memberUids: List<String>,
        cameraOn: Boolean,
        micOn: Boolean,
        handRaised: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "rooms/$roomCode/participants/${uid ?: "unauthenticated"}"
        return try {
            val safeUid = requireUserId()
            upsertParticipantDoc(
                roomCode = roomCode,
                uid = safeUid,
                displayName = displayName.trim().ifBlank { "مشارك" }.take(60),
                photoUrl = photoUrl,
                memberUids = memberUids,
                cameraOn = cameraOn,
                micOn = micOn,
                handRaised = handRaised,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- In-Call Chat Messages (/rooms/{roomId}/messages/{messageId}) ---

    fun observeMessages(roomCode: String, userId: String): Flow<List<RoomMessage>> = flow {
        val path = "rooms/$roomCode/messages"
        emitAll(
            db.collection("rooms").document(roomCode)
                .collection("messages")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                },
        )
    }

    suspend fun sendMessage(
        roomCode: String,
        senderName: String,
        text: String,
        memberUids: List<String>,
    ): Result<Unit> {
        var docPath = "rooms/$roomCode/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.length in 1..500) { "Message must be between 1 and 500 characters" }
            val ref = db.collection("rooms").document(roomCode).collection("messages").document()
            docPath = ref.path
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to senderName.trim().ifBlank { "مشارك" }.take(60),
                "text" to cleanText,
                "memberUids" to memberUids,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operation: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
    }

    private fun generateRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rng = Random(System.currentTimeMillis() xor Random.nextLong())
        return buildString(6) {
            repeat(6) {
                append(alphabet[rng.nextInt(alphabet.length)])
            }
        }
    }
}
