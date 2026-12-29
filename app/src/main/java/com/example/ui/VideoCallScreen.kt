package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FrontHand
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.RoomMessage
import com.example.model.RoomParticipant
import com.example.model.RoomStatus
import com.example.model.VideoRoom
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.JadePrimary
import com.example.ui.theme.MoltenAmber
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OrchidGlow
import com.example.ui.theme.SanctuarySurface
import com.example.ui.theme.WarmIvory

/**
 * Mirrors video_page.dart: Real CameraX live preview, runtime CAMERA/RECORD_AUDIO
 * permissions, Firestore-synced participant presence, and live in-call chat sheet.
 */
@Composable
fun VideoCallScreen(
    room: VideoRoom?,
    currentUserId: String,
    participants: List<RoomParticipant>,
    messages: List<RoomMessage>,
    controls: CallControlsState,
    onToggleCamera: () -> Unit,
    onToggleMic: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleHand: () -> Unit,
    onOpenChat: () -> Unit,
    onCloseChat: () -> Unit,
    onSendMessage: (String) -> Unit,
    onLeaveOrEnd: () -> Unit,
    onGoHome: () -> Unit,
    onShowInfo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (room == null) {
        NoRoomSelectedView(onGoHome = onGoHome, modifier = modifier)
        return
    }

    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasCameraPermission = result[Manifest.permission.CAMERA] == true
    }

    LaunchedEffect(room.roomCode) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
            )
        }
    }

    val copiedText = stringResource(R.string.copied_code)
    val shareTemplate = stringResource(R.string.video_share_code_format, room.roomCode)
    val isEnded = room.parsedStatus == RoomStatus.ENDED

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBase),
    ) {
        // Live CameraX preview layer
        if (hasCameraPermission && controls.cameraOn && !isEnded) {
            CameraPreviewView(
                useFrontCamera = controls.useFrontCamera,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Atmospheric placeholder when camera is off or awaiting permission
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                OrchidGlow.copy(alpha = 0.25f),
                                ObsidianBase,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) {
                    if (!hasCameraPermission && !isEnded) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(MoltenAmber.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = MoltenAmber,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.video_permission_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = WarmIvory,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.video_permission_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmIvory.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                                )
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MoltenAmber,
                                contentColor = ObsidianBase,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("video_grant_permission_button"),
                        ) {
                            Text(stringResource(R.string.video_grant_permission))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideocamOff,
                                contentDescription = null,
                                tint = WarmIvory.copy(alpha = 0.72f),
                                modifier = Modifier.size(40.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(
                                if (isEnded) R.string.video_room_ended else R.string.video_camera_off,
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = WarmIvory,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Top & bottom scrim for legible floating controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianBase.copy(alpha = 0.78f), Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, ObsidianBase.copy(alpha = 0.90f)),
                    ),
                ),
        )

        // Top Room Overlay Bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = room.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = WarmIvory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Vibo Room", room.roomCode))
                                onShowInfo(copiedText)
                            }
                            .padding(vertical = 2.dp),
                    ) {
                        Text(
                            text = room.roomCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = MoltenAmber,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_code),
                            tint = MoltenAmber,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareTemplate)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, room.title))
                    },
                    modifier = Modifier.testTag("video_share_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.cd_share_room),
                        tint = WarmIvory,
                    )
                }
            }

            // Honest local preview / WebRTC note pill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianBase.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MoltenAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.video_local_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmIvory.copy(alpha = 0.85f),
                    )
                }
            }
        }

        // Bottom participant presence strip + call dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (participants.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(participants, key = { it.userId.ifBlank { it.id } }) { participant ->
                        ParticipantPresenceChip(
                            participant = participant,
                            isMe = participant.userId == currentUserId,
                        )
                    }
                }
            }

            // Floating control dock
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = ObsidianBase.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallDockIconButton(
                        active = controls.micOn,
                        activeColor = Color.White.copy(alpha = 0.16f),
                        inactiveColor = ErrorCoral.copy(alpha = 0.25f),
                        iconTint = if (controls.micOn) WarmIvory else ErrorCoral,
                        icon = if (controls.micOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = stringResource(R.string.cd_mic_toggle),
                        onClick = onToggleMic,
                        tag = "call_mic_button",
                    )

                    CallDockIconButton(
                        active = controls.cameraOn,
                        activeColor = Color.White.copy(alpha = 0.16f),
                        inactiveColor = ErrorCoral.copy(alpha = 0.25f),
                        iconTint = if (controls.cameraOn) WarmIvory else ErrorCoral,
                        icon = if (controls.cameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        contentDescription = stringResource(R.string.cd_camera_toggle),
                        onClick = onToggleCamera,
                        tag = "call_camera_button",
                    )

                    CallDockIconButton(
                        active = true,
                        activeColor = Color.White.copy(alpha = 0.16f),
                        inactiveColor = Color.White.copy(alpha = 0.12f),
                        iconTint = WarmIvory,
                        icon = Icons.Rounded.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_flip_camera),
                        onClick = onFlipCamera,
                        tag = "call_flip_button",
                    )

                    CallDockIconButton(
                        active = controls.handRaised,
                        activeColor = MoltenAmber,
                        inactiveColor = Color.White.copy(alpha = 0.14f),
                        iconTint = if (controls.handRaised) ObsidianBase else WarmIvory,
                        icon = Icons.Rounded.FrontHand,
                        contentDescription = stringResource(R.string.cd_raise_hand),
                        onClick = onToggleHand,
                        tag = "call_hand_button",
                    )

                    IconButton(
                        onClick = onOpenChat,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("call_chat_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(OrchidGlow.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            BadgedBox(
                                badge = {
                                    if (messages.isNotEmpty()) {
                                        Badge(containerColor = MoltenAmber, contentColor = ObsidianBase) {
                                            Text(messages.size.coerceAtMost(99).toString())
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = stringResource(R.string.cd_open_chat),
                                    tint = WarmIvory,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onLeaveOrEnd,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("call_end_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(ErrorCoral),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.cd_end_call),
                                tint = ObsidianBase,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        if (controls.showChatSheet) {
            RoomChatBottomSheet(
                messages = messages,
                currentUserId = currentUserId,
                onDismiss = onCloseChat,
                onSendMessage = onSendMessage,
            )
        }
    }
}

@Composable
private fun CameraPreviewView(
    useFrontCamera: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (_: Throwable) {
                // Gracefully keep UI alive on devices/emulators without physical camera HAL
            }
        }
        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
                if (providerFuture.isDone) {
                    providerFuture.get().unbindAll()
                }
            } catch (_: Throwable) {
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

@Composable
private fun ParticipantPresenceChip(
    participant: RoomParticipant,
    isMe: Boolean,
) {
    Surface(
        shape = CircleShape,
        color = ObsidianBase.copy(alpha = 0.72f),
        border = BorderStroke(
            1.dp,
            if (participant.handRaised) MoltenAmber else Color.White.copy(alpha = 0.16f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isMe) MoltenAmber.copy(alpha = 0.3f) else JadePrimary.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = if (isMe) MoltenAmber else JadePrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = participant.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = WarmIvory,
                maxLines = 1,
            )
            if (!participant.micOn) {
                Icon(
                    imageVector = Icons.Rounded.MicOff,
                    contentDescription = null,
                    tint = ErrorCoral,
                    modifier = Modifier.size(13.dp),
                )
            }
            if (!participant.cameraOn) {
                Icon(
                    imageVector = Icons.Rounded.VideocamOff,
                    contentDescription = null,
                    tint = WarmIvory.copy(alpha = 0.6f),
                    modifier = Modifier.size(13.dp),
                )
            }
            if (participant.handRaised) {
                Icon(
                    imageVector = Icons.Rounded.FrontHand,
                    contentDescription = null,
                    tint = MoltenAmber,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun CallDockIconButton(
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    iconTint: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tag: String,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else inactiveColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomChatBottomSheet(
    messages: List<RoomMessage>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onSendMessage: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SanctuarySurface,
        contentColor = WarmIvory,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.video_chat_title),
                style = MaterialTheme.typography.headlineMedium,
                color = WarmIvory,
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.video_chat_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmIvory.copy(alpha = 0.6f),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.senderId}_${it.text.hashCode()}" } }) { msg ->
                        val isMine = msg.senderId == currentUserId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isMine) MoltenAmber.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isMine) MoltenAmber.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f),
                                ),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) MoltenAmber else OrchidGlow,
                                    )
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WarmIvory,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 500) draft = it },
                    placeholder = { Text(stringResource(R.string.video_chat_hint)) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                )
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (draft.isNotBlank()) MoltenAmber else Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (draft.isNotBlank()) ObsidianBase else WarmIvory.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoRoomSelectedView(
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MoltenAmber.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = MoltenAmber,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.video_no_room_title),
                style = MaterialTheme.typography.headlineMedium,
                color = WarmIvory,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.video_no_room_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = WarmIvory.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onGoHome,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MoltenAmber,
                    contentColor = ObsidianBase,
                ),
                modifier = Modifier.height(48.dp),
            ) {
                Text(stringResource(R.string.video_go_home))
            }
        }
    }
}
