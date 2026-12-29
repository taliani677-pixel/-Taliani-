package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.VideoService
import com.example.model.RoomMessage
import com.example.model.RoomParticipant
import com.example.model.RoomStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.ViboDestination
import com.example.model.VideoRoom
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CallControlsState(
    val cameraOn: Boolean = true,
    val micOn: Boolean = true,
    val handRaised: Boolean = false,
    val useFrontCamera: Boolean = true,
    val showChatSheet: Boolean = false,
)

data class ViboActionFeedback(
    val message: String? = null,
    val isError: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ViboViewModel(
    private val videoService: VideoService,
    val currentUserId: String,
    private val authDisplayName: String,
    private val authEmail: String?,
    private val authPhotoUrl: String?,
) : ViewModel() {

    private val _destination = MutableStateFlow(ViboDestination.HOME)
    val destination: StateFlow<ViboDestination> = _destination.asStateFlow()

    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    private val _callControls = MutableStateFlow(CallControlsState())
    val callControls: StateFlow<CallControlsState> = _callControls.asStateFlow()

    private val _feedback = MutableStateFlow(ViboActionFeedback())
    val feedback: StateFlow<ViboActionFeedback> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _showCreateDialog = MutableStateFlow(false)
    val showCreateDialog: StateFlow<Boolean> = _showCreateDialog.asStateFlow()

    private val _showJoinDialog = MutableStateFlow(false)
    val showJoinDialog: StateFlow<Boolean> = _showJoinDialog.asStateFlow()

    // Reactive profile stream
    val userProfile: StateFlow<UiState<UserProfile?>> = videoService.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error, "تعذر تحميل الملف الشخصي") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    // Reactive scoped list of user's rooms
    val roomsState: StateFlow<UiState<List<VideoRoom>>> = videoService.observeMyRooms(currentUserId)
        .map<List<VideoRoom>, UiState<List<VideoRoom>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error, "تعذر تحميل الغرف") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    // Active room live snapshot
    val activeRoom: StateFlow<VideoRoom?> = _activeRoomCode
        .flatMapLatest { code ->
            if (code.isNullOrBlank()) flowOf(null)
            else videoService.observeRoom(code, currentUserId)
        }
        .catch { error ->
            val fs = unwrapFirestoreException(error)
            if (fs == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    // Active room participants
    val participants: StateFlow<List<RoomParticipant>> = _activeRoomCode
        .flatMapLatest { code ->
            if (code.isNullOrBlank()) flowOf(emptyList())
            else videoService.observeParticipants(code, currentUserId)
        }
        .catch { error ->
            val fs = unwrapFirestoreException(error)
            if (fs == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    // Active room live chat messages
    val messages: StateFlow<List<RoomMessage>> = _activeRoomCode
        .flatMapLatest { code ->
            if (code.isNullOrBlank()) flowOf(emptyList())
            else videoService.observeMessages(code, currentUserId)
        }
        .catch { error ->
            val fs = unwrapFirestoreException(error)
            if (fs == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            videoService.ensureUserProfile(
                displayName = authDisplayName,
                email = authEmail,
                photoUrl = authPhotoUrl,
            )
        }

        // Automatically sync own participant doc memberUids when another user joins the room
        viewModelScope.launch {
            activeRoom.collect { room ->
                if (room == null || room.parsedStatus == RoomStatus.ENDED) return@collect
                if (currentUserId !in room.memberUids) return@collect
                val myDoc = participants.value.firstOrNull { it.userId == currentUserId }
                if (myDoc == null || myDoc.memberUids.toSet() != room.memberUids.toSet()) {
                    val controls = _callControls.value
                    videoService.updateParticipantMedia(
                        roomCode = room.roomCode,
                        displayName = currentDisplayName(),
                        photoUrl = authPhotoUrl,
                        memberUids = room.memberUids,
                        cameraOn = controls.cameraOn,
                        micOn = controls.micOn,
                        handRaised = controls.handRaised,
                    )
                }
            }
        }
    }

    fun currentDisplayName(): String {
        val loaded = (userProfile.value as? UiState.Success)?.data?.displayName
        return loaded?.takeIf { it.isNotBlank() }
            ?: authDisplayName.takeIf { it.isNotBlank() }
            ?: "مستخدم Vibo"
    }

    fun navigate(dest: ViboDestination) {
        _destination.value = dest
    }

    fun openCreateDialog() {
        _showCreateDialog.value = true
    }

    fun closeCreateDialog() {
        _showCreateDialog.value = false
    }

    fun openJoinDialog() {
        _showJoinDialog.value = true
    }

    fun closeJoinDialog() {
        _showJoinDialog.value = false
    }

    fun clearFeedback() {
        _feedback.value = ViboActionFeedback()
    }

    fun createAndEnterRoom(title: String, description: String) {
        if (title.isBlank()) {
            _feedback.value = ViboActionFeedback("أدخل اسماً للغرفة.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = videoService.createRoom(
                title = title,
                description = description,
                hostName = currentDisplayName(),
                hostPhotoUrl = authPhotoUrl,
            )
            _isBusy.value = false
            result.onSuccess { room ->
                _showCreateDialog.value = false
                _activeRoomCode.value = room.roomCode
                _callControls.value = CallControlsState()
                _destination.value = ViboDestination.VIDEO
            }.onFailure { err ->
                _feedback.value = ViboActionFeedback(err.localizedMessage ?: "تعذر إنشاء الغرفة", isError = true)
            }
        }
    }

    fun joinRoomByCode(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.length < 4 || !code.matches(Regex("^[A-Za-z0-9_-]+$"))) {
            _feedback.value = ViboActionFeedback("أدخل رمز غرفة صحيح (4 أحرف أو أرقام على الأقل).", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = videoService.joinRoomByCode(
                rawCode = code,
                displayName = currentDisplayName(),
                photoUrl = authPhotoUrl,
            )
            _isBusy.value = false
            result.onSuccess { room ->
                _showJoinDialog.value = false
                _activeRoomCode.value = room.roomCode
                _callControls.value = CallControlsState()
                _destination.value = ViboDestination.VIDEO
            }.onFailure { err ->
                val message = when (err.message) {
                    "ROOM_NOT_FOUND" -> "لم يتم العثور على غرفة بهذا الرمز."
                    "ROOM_ENDED" -> "هذه الغرفة انتهت بالفعل."
                    "ROOM_FULL" -> "هذه الغرفة مكتملة (الحد الأقصى 16 مشاركاً)."
                    "INVALID_CODE" -> "أدخل رمز غرفة صحيح."
                    else -> err.localizedMessage ?: "تعذر الانضمام إلى الغرفة."
                }
                _feedback.value = ViboActionFeedback(message, isError = true)
            }
        }
    }

    fun enterExistingRoom(room: VideoRoom) {
        if (room.parsedStatus == RoomStatus.ENDED) {
            _feedback.value = ViboActionFeedback("هذه الغرفة انتهت بالفعل.", isError = true)
            return
        }
        _activeRoomCode.value = room.roomCode
        _callControls.value = CallControlsState()
        _destination.value = ViboDestination.VIDEO
        viewModelScope.launch {
            videoService.updateParticipantMedia(
                roomCode = room.roomCode,
                displayName = currentDisplayName(),
                photoUrl = authPhotoUrl,
                memberUids = room.memberUids,
                cameraOn = true,
                micOn = true,
                handRaised = false,
            )
        }
    }

    fun toggleCamera() {
        _callControls.update { it.copy(cameraOn = !it.cameraOn) }
        syncMediaState()
    }

    fun toggleMic() {
        _callControls.update { it.copy(micOn = !it.micOn) }
        syncMediaState()
    }

    fun toggleHandRaised() {
        _callControls.update { it.copy(handRaised = !it.handRaised) }
        syncMediaState()
    }

    fun flipCamera() {
        _callControls.update { it.copy(useFrontCamera = !it.useFrontCamera) }
    }

    fun setChatSheetOpen(open: Boolean) {
        _callControls.update { it.copy(showChatSheet = open) }
    }

    private fun syncMediaState() {
        val room = activeRoom.value ?: return
        if (room.parsedStatus == RoomStatus.ENDED) return
        val controls = _callControls.value
        viewModelScope.launch {
            videoService.updateParticipantMedia(
                roomCode = room.roomCode,
                displayName = currentDisplayName(),
                photoUrl = authPhotoUrl,
                memberUids = room.memberUids,
                cameraOn = controls.cameraOn,
                micOn = controls.micOn,
                handRaised = controls.handRaised,
            )
        }
    }

    fun sendChatMessage(text: String) {
        val room = activeRoom.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            val result = videoService.sendMessage(
                roomCode = room.roomCode,
                senderName = currentDisplayName(),
                text = text,
                memberUids = room.memberUids,
            )
            result.onFailure { err ->
                _feedback.value = ViboActionFeedback(err.localizedMessage ?: "تعذر إرسال الرسالة", isError = true)
            }
        }
    }

    fun leaveOrEndActiveRoom() {
        val room = activeRoom.value
        if (room == null) {
            _activeRoomCode.value = null
            _destination.value = ViboDestination.HOME
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            if (room.hostId == currentUserId && room.parsedStatus == RoomStatus.ACTIVE) {
                videoService.endRoom(room.roomCode)
            } else {
                videoService.leaveRoom(room)
            }
            _isBusy.value = false
            _callControls.value = CallControlsState()
            _activeRoomCode.value = null
            _destination.value = ViboDestination.HOME
        }
    }

    fun saveProfile(displayName: String, bio: String) {
        if (displayName.isBlank()) {
            _feedback.value = ViboActionFeedback("الاسم الظاهر مطلوب.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = videoService.updateUserProfile(displayName, bio)
            _isBusy.value = false
            result.onSuccess {
                _feedback.value = ViboActionFeedback("تم حفظ الملف الشخصي بنجاح", isError = false)
            }.onFailure { err ->
                _feedback.value = ViboActionFeedback(err.localizedMessage ?: "تعذر حفظ التعديلات", isError = true)
            }
        }
    }

    fun showInfo(message: String) {
        _feedback.value = ViboActionFeedback(message, isError = false)
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitStreamError(
        error: Throwable,
        fallback: String,
    ) {
        val fsError = unwrapFirestoreException(error)
        if (fsError == null && error is CancellationException) throw error
        emit(UiState.Error((fsError ?: error).localizedMessage ?: fallback))
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
