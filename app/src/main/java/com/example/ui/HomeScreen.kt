package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.RoomStatus
import com.example.model.UiState
import com.example.model.VideoRoom
import com.example.ui.theme.JadePrimary
import com.example.ui.theme.MoltenAmber
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OrchidGlow
import com.example.ui.theme.SanctuarySurface
import com.example.ui.theme.WarmIvory

/**
 * Mirrors home_page.dart: Arabic video chat rooms dashboard with create/join
 * actions and real-time room feed.
 */
@Composable
fun HomeScreen(
    displayName: String,
    currentUserId: String,
    roomsState: UiState<List<VideoRoom>>,
    isBusy: Boolean,
    showCreateDialog: Boolean,
    showJoinDialog: Boolean,
    onOpenCreate: () -> Unit,
    onCloseCreate: () -> Unit,
    onOpenJoin: () -> Unit,
    onCloseJoin: () -> Unit,
    onCreateRoom: (String, String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onSelectRoom: (VideoRoom) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "greeting_hero") {
                HomeHeroBanner(
                    displayName = displayName,
                    onCreateClick = onOpenCreate,
                    onJoinClick = onOpenJoin,
                )
            }

            item(key = "section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.home_rooms_section),
                        style = MaterialTheme.typography.headlineMedium,
                        color = WarmIvory,
                    )
                    if (roomsState is UiState.Success && roomsState.data.isNotEmpty()) {
                        val activeCount = roomsState.data.count { it.parsedStatus == RoomStatus.ACTIVE }
                        Surface(
                            shape = CircleShape,
                            color = JadePrimary.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = "$activeCount ${stringResource(R.string.home_active_rooms)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = JadePrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            when (roomsState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MoltenAmber)
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "error") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = roomsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmIvory,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (roomsState.data.isEmpty()) {
                        item(key = "empty") {
                            EmptyRoomsCard(onCreateClick = onOpenCreate)
                        }
                    } else {
                        items(roomsState.data, key = { it.roomCode.ifBlank { it.id } }) { room ->
                            RoomCard(
                                room = room,
                                isHost = room.hostId == currentUserId,
                                onClick = { onSelectRoom(room) },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showCreateDialog) {
        CreateRoomDialog(
            isBusy = isBusy,
            onDismiss = onCloseCreate,
            onConfirm = onCreateRoom,
        )
    }

    if (showJoinDialog) {
        JoinRoomDialog(
            isBusy = isBusy,
            onDismiss = onCloseJoin,
            onConfirm = onJoinRoom,
        )
    }
}

@Composable
private fun HomeHeroBanner(
    displayName: String,
    onCreateClick: () -> Unit,
    onJoinClick: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_vibe_midnight_tide_1798583121431)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box {
            AsyncImage(
                model = R.drawable.img_vibe_midnight_tide_1798583121431,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                ObsidianBase.copy(alpha = 0.62f),
                                ObsidianBase.copy(alpha = 0.84f),
                            ),
                        ),
                    ),
            )
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = if (displayName.isNotBlank()) {
                        stringResource(R.string.home_greeting_format, displayName)
                    } else {
                        stringResource(R.string.home_greeting_default)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MoltenAmber,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_hero_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = WarmIvory,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmIvory.copy(alpha = 0.78f),
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onCreateClick,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MoltenAmber,
                            contentColor = ObsidianBase,
                        ),
                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("home_create_room_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_create_room),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onJoinClick,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmIvory),
                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("home_join_room_button"),
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_join_room),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomCard(
    room: VideoRoom,
    isHost: Boolean,
    onClick: () -> Unit,
) {
    val active = room.parsedStatus == RoomStatus.ACTIVE
    val statusColor = if (active) JadePrimary else WarmIvory.copy(alpha = 0.45f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = if (active) 0.08f else 0.04f),
        border = BorderStroke(
            1.dp,
            if (active) MoltenAmber.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_card_${room.roomCode}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (active) {
                            Brush.linearGradient(listOf(MoltenAmber.copy(alpha = 0.28f), OrchidGlow.copy(alpha = 0.24f)))
                        } else {
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.05f)))
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VideoCall,
                    contentDescription = null,
                    tint = if (active) MoltenAmber else WarmIvory.copy(alpha = 0.45f),
                    modifier = Modifier.size(28.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = room.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = WarmIvory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isHost) {
                        Surface(
                            shape = CircleShape,
                            color = OrchidGlow.copy(alpha = 0.20f),
                        ) {
                            Text(
                                text = stringResource(R.string.room_host_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = OrchidGlow,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (!room.description.isNullOrBlank()) {
                    Text(
                        text = room.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmIvory.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.room_code_format, room.roomCode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MoltenAmber.copy(alpha = 0.9f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = null,
                            tint = WarmIvory.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.room_participants_format, room.participantCount.toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmIvory.copy(alpha = 0.62f),
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = statusColor.copy(alpha = 0.16f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Text(
                        text = stringResource(if (active) R.string.room_status_active else R.string.room_status_ended),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRoomsCard(onCreateClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.White.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.11f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(MoltenAmber.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = MoltenAmber,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.home_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = WarmIvory,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.home_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = WarmIvory.copy(alpha = 0.68f),
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onCreateClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MoltenAmber,
                    contentColor = ObsidianBase,
                ),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_create_room))
            }
        }
    }
}

@Composable
private fun CreateRoomDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SanctuarySurface,
        titleContentColor = WarmIvory,
        textContentColor = WarmIvory,
        title = {
            Text(
                text = stringResource(R.string.dialog_create_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text(stringResource(R.string.dialog_room_title_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_room_title_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_room_title_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 200) description = it },
                    label = { Text(stringResource(R.string.dialog_room_desc_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_room_desc_hint)) },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_room_desc_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, description) },
                enabled = !isBusy && title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MoltenAmber,
                    contentColor = ObsidianBase,
                ),
                modifier = Modifier.testTag("confirm_create_room_button"),
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), color = ObsidianBase, strokeWidth = 2.dp)
                else Text(stringResource(R.string.dialog_confirm_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel), color = WarmIvory.copy(alpha = 0.72f))
            }
        },
    )
}

@Composable
private fun JoinRoomDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var code by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SanctuarySurface,
        titleContentColor = WarmIvory,
        textContentColor = WarmIvory,
        title = {
            Text(
                text = stringResource(R.string.dialog_join_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { if (it.length <= 24) code = it.uppercase() },
                label = { Text(stringResource(R.string.dialog_join_code_label)) },
                placeholder = { Text(stringResource(R.string.dialog_join_code_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_room_code_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(code) },
                enabled = !isBusy && code.trim().length >= 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MoltenAmber,
                    contentColor = ObsidianBase,
                ),
                modifier = Modifier.testTag("confirm_join_room_button"),
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), color = ObsidianBase, strokeWidth = 2.dp)
                else Text(stringResource(R.string.dialog_confirm_join))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel), color = WarmIvory.copy(alpha = 0.72f))
            }
        },
    )
}
