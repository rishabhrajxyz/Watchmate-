package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.UiState
import com.example.data.model.WatchRoom
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaSlate
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.OledVoid
import com.example.ui.theme.RubyPulse
import com.example.ui.theme.SyncedEmerald
import com.example.ui.theme.SyncedEmeraldContainer
import com.example.viewmodel.LobbyViewModel

@Composable
fun LobbyScreen(
    viewModel: LobbyViewModel,
    currentUserId: String,
    pendingDeepLinkCode: String?,
    onDeepLinkConsumed: () -> Unit,
    onEnterRoom: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val roomsState by viewModel.roomsState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()

    var roomTitleInput by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }

    // Auto-join if user launched via watchmate://join/123456 invite link
    LaunchedEffect(pendingDeepLinkCode) {
        val code = pendingDeepLinkCode?.filter { it.isDigit() }
        if (code != null && code.length == 6) {
            joinCodeInput = code
            onDeepLinkConsumed()
            viewModel.joinRoom(code, onJoined = onEnterRoom)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledVoid),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top bar
            item(key = "lobby_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.watchmate_launcher_fg_1796577541988),
                            contentDescription = stringResource(R.string.cd_app_emblem),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, CinemaCrimson.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = IceWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Hi, ${viewModel.displayName()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CinemaSlate)
                            .border(1.dp, CinemaBorder, CircleShape)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = stringResource(R.string.lobby_sign_out),
                            tint = MutedSilver
                        )
                    }
                }
            }

            // Cinema Hero Host Card
            item(key = "host_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CinemaSlate,
                    border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = R.drawable.img_cinema_hero_1796577542312),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            OledVoid.copy(alpha = 0.92f),
                                            CinemaSlate.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = CinemaCrimson,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.lobby_host_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = IceWhite
                                )
                            }
                            Text(
                                text = stringResource(R.string.lobby_host_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSilver
                            )

                            OutlinedTextField(
                                value = roomTitleInput,
                                onValueChange = { if (it.length <= 80) roomTitleInput = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.lobby_room_name_hint),
                                        color = MutedSilver
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CinemaCrimson,
                                    unfocusedBorderColor = CinemaBorder,
                                    focusedContainerColor = OledVoid.copy(alpha = 0.65f),
                                    unfocusedContainerColor = OledVoid.copy(alpha = 0.55f),
                                    focusedTextColor = IceWhite,
                                    unfocusedTextColor = IceWhite,
                                    cursorColor = CinemaCrimson
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("host_room_title_input")
                            )

                            Button(
                                onClick = {
                                    viewModel.createRoom(roomTitleInput, onCreated = onEnterRoom)
                                },
                                enabled = !actionState.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaCrimson,
                                    contentColor = IceWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("create_room_button")
                            ) {
                                if (actionState.isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = IceWhite,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AddCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.lobby_create_room),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Join Room by 6-digit code card
            item(key = "join_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CinemaSlate,
                    border = BorderStroke(1.dp, CinemaBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.lobby_join_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                        Text(
                            text = stringResource(R.string.lobby_join_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSilver
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { raw ->
                                    joinCodeInput = raw.filter { it.isDigit() }.take(6)
                                    viewModel.clearError()
                                },
                                placeholder = {
                                    Text(
                                        text = "482915",
                                        color = MutedSilver.copy(alpha = 0.55f),
                                        letterSpacing = 4.sp
                                    )
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    color = IceWhite,
                                    letterSpacing = 5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        if (joinCodeInput.length == 6) {
                                            viewModel.joinRoom(joinCodeInput, onJoined = onEnterRoom)
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CinemaCrimson,
                                    unfocusedBorderColor = CinemaBorder,
                                    focusedContainerColor = ElevatedGlass,
                                    unfocusedContainerColor = ElevatedGlass.copy(alpha = 0.7f),
                                    cursorColor = CinemaCrimson
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("join_room_code_input")
                            )

                            OutlinedButton(
                                onClick = {
                                    viewModel.joinRoom(joinCodeInput, onJoined = onEnterRoom)
                                },
                                enabled = joinCodeInput.length == 6 && !actionState.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (joinCodeInput.length == 6) CinemaCrimson else CinemaBorder
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (joinCodeInput.length == 6) IceWhite else MutedSilver
                                ),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("join_room_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Join", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Action error banner
            if (actionState.errorMessage != null) {
                item(key = "action_error") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CrimsonContainer,
                        border = BorderStroke(1.dp, RubyPulse.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = actionState.errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = IceWhite,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Active & Recent Rooms Header
            item(key = "recent_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.lobby_recent_rooms),
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    if (roomsState is UiState.Success) {
                        Text(
                            text = "${(roomsState as UiState.Success<List<WatchRoom>>).data.size} rooms",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedSilver
                        )
                    }
                }
            }

            // Rooms List
            when (val state = roomsState) {
                is UiState.Loading -> {
                    item(key = "rooms_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CinemaCrimson)
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "rooms_error") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CrimsonContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IceWhite,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item(key = "rooms_empty") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = CinemaSlate.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, CinemaBorder.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Groups,
                                        contentDescription = null,
                                        tint = MutedSilver.copy(alpha = 0.6f),
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.lobby_empty_rooms),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MutedSilver
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.data, key = { it.roomCode.ifBlank { it.id } }) { room ->
                            WatchRoomCard(
                                room = room,
                                isHost = room.hostUid == currentUserId,
                                onOpen = { onEnterRoom(room.roomCode) },
                                onDelete = { viewModel.deleteRoom(room.roomCode) }
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun WatchRoomCard(
    room: WatchRoom,
    isHost: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CinemaSlate,
        border = BorderStroke(1.dp, CinemaBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .testTag("room_card_${room.roomCode}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (room.playing) SyncedEmeraldContainer else ElevatedGlass)
                    .border(
                        1.dp,
                        if (room.playing) SyncedEmerald.copy(alpha = 0.6f) else CinemaBorder,
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = if (room.playing) SyncedEmerald else CinemaCrimson,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = room.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ElevatedGlass
                    ) {
                        Text(
                            text = room.roomCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (isHost) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CrimsonContainer
                        ) {
                            Text(
                                text = "HOST",
                                style = MaterialTheme.typography.labelSmall,
                                color = RubyPulse,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${room.memberUids.size} watching",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSilver
                    )
                }
            }

            if (isHost) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("delete_room_${room.roomCode}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete room",
                        tint = MutedSilver
                    )
                }
            }
        }
    }
}
