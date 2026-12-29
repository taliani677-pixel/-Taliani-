package com.example.model

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ViboDestination(@StringRes val labelRes: Int) {
    HOME(R.string.nav_home),
    VIDEO(R.string.nav_video),
    PROFILE(R.string.nav_profile),
}

enum class RoomStatus(val raw: String) {
    ACTIVE("active"),
    ENDED("ended");

    companion object {
        fun fromRaw(value: String?): RoomStatus =
            entries.firstOrNull { it.raw == value } ?: ACTIVE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val bio: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoRoom(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String? = null,
    val hostId: String = "",
    val hostName: String = "",
    val roomCode: String = "",
    val status: String = RoomStatus.ACTIVE.raw,
    val memberUids: List<String> = emptyList(),
    val participantCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: RoomStatus get() = RoomStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class RoomParticipant(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val cameraOn: Boolean = true,
    val micOn: Boolean = true,
    val handRaised: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)
