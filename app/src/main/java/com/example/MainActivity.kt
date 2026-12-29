package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AuthService
import com.example.data.VideoService
import com.example.data.authStateFlow
import com.example.model.ViboDestination
import com.example.ui.AuthScreen
import com.example.ui.HomeScreen
import com.example.ui.ProfileScreen
import com.example.ui.ViboViewModel
import com.example.ui.VideoCallScreen
import com.example.ui.theme.MoltenAmber
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ViboTheme
import com.example.ui.theme.WarmIvory
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Arabic RTL layout direction for natural right-to-left experience
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ViboTheme {
                    AppContent()
                }
            }
        }
    }
}

@Composable
private fun AppContent() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedViboShell(
                currentUserId = user.uid,
                authDisplayName = user.displayName ?: "مستخدم Vibo",
                authEmail = user.email,
                authPhotoUrl = user.photoUrl?.toString(),
            )
        }
    }
}

@Composable
private fun AuthenticatedViboShell(
    currentUserId: String,
    authDisplayName: String,
    authEmail: String?,
    authPhotoUrl: String?,
) {
    val viewModel: ViboViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ViboViewModel(
                    videoService = VideoService(db),
                    currentUserId = currentUserId,
                    authDisplayName = authDisplayName,
                    authEmail = authEmail,
                    authPhotoUrl = authPhotoUrl,
                )
            }
        },
    )

    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val roomsState by viewModel.roomsState.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val participants by viewModel.participants.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val controls by viewModel.callControls.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val showCreateDialog by viewModel.showCreateDialog.collectAsStateWithLifecycle()
    val showJoinDialog by viewModel.showJoinDialog.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(feedback.message) {
        val msg = feedback.message
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    BackHandler(enabled = destination != ViboDestination.HOME) {
        viewModel.navigate(ViboDestination.HOME)
    }

    val isFullScreenCall = destination == ViboDestination.VIDEO && activeRoom != null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase),
    ) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = ObsidianBase,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail && !isFullScreenCall) {
                    NavigationBar(
                        containerColor = Color(0xFF14111C),
                        contentColor = WarmIvory,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        ViboDestination.entries.forEach { dest ->
                            val selected = destination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigate(dest) },
                                icon = {
                                    Icon(
                                        imageVector = destinationIcon(dest, selected),
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBase,
                                    selectedTextColor = MoltenAmber,
                                    indicatorColor = MoltenAmber,
                                    unselectedIconColor = WarmIvory.copy(alpha = 0.62f),
                                    unselectedTextColor = WarmIvory.copy(alpha = 0.56f),
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail && !isFullScreenCall) {
                    NavigationRail(
                        containerColor = Color(0xFF14111C),
                        contentColor = WarmIvory,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding(),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        ViboDestination.entries.forEach { dest ->
                            val selected = destination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigate(dest) },
                                icon = {
                                    Icon(
                                        imageVector = destinationIcon(dest, selected),
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ObsidianBase,
                                    selectedTextColor = MoltenAmber,
                                    indicatorColor = MoltenAmber,
                                    unselectedIconColor = WarmIvory.copy(alpha = 0.62f),
                                    unselectedTextColor = WarmIvory.copy(alpha = 0.56f),
                                ),
                                modifier = Modifier.testTag("nav_rail_${dest.name.lowercase()}"),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding(),
                ) {
                    if (!isFullScreenCall) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MoltenAmber),
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = WarmIvory,
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "vibo_nav",
                        modifier = Modifier.weight(1f),
                    ) { target ->
                        when (target) {
                            ViboDestination.HOME -> HomeScreen(
                                displayName = viewModel.currentDisplayName(),
                                currentUserId = currentUserId,
                                roomsState = roomsState,
                                isBusy = isBusy,
                                showCreateDialog = showCreateDialog,
                                showJoinDialog = showJoinDialog,
                                onOpenCreate = viewModel::openCreateDialog,
                                onCloseCreate = viewModel::closeCreateDialog,
                                onOpenJoin = viewModel::openJoinDialog,
                                onCloseJoin = viewModel::closeJoinDialog,
                                onCreateRoom = viewModel::createAndEnterRoom,
                                onJoinRoom = viewModel::joinRoomByCode,
                                onSelectRoom = viewModel::enterExistingRoom,
                            )

                            ViboDestination.VIDEO -> VideoCallScreen(
                                room = activeRoom,
                                currentUserId = currentUserId,
                                participants = participants,
                                messages = messages,
                                controls = controls,
                                onToggleCamera = viewModel::toggleCamera,
                                onToggleMic = viewModel::toggleMic,
                                onFlipCamera = viewModel::flipCamera,
                                onToggleHand = viewModel::toggleHandRaised,
                                onOpenChat = { viewModel.setChatSheetOpen(true) },
                                onCloseChat = { viewModel.setChatSheetOpen(false) },
                                onSendMessage = viewModel::sendChatMessage,
                                onLeaveOrEnd = viewModel::leaveOrEndActiveRoom,
                                onGoHome = { viewModel.navigate(ViboDestination.HOME) },
                                onShowInfo = viewModel::showInfo,
                            )

                            ViboDestination.PROFILE -> ProfileScreen(
                                profileState = userProfile,
                                roomsState = roomsState,
                                fallbackName = authDisplayName,
                                fallbackEmail = authEmail,
                                fallbackPhotoUrl = authPhotoUrl,
                                isBusy = isBusy,
                                onSaveProfile = viewModel::saveProfile,
                                onSignOut = {
                                    AuthService.signOut(credentialManager, scope)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun destinationIcon(dest: ViboDestination, selected: Boolean) = when (dest) {
    ViboDestination.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    ViboDestination.VIDEO -> if (selected) Icons.Rounded.Videocam else Icons.Outlined.Videocam
    ViboDestination.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}
