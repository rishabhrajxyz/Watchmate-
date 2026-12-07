package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatMessage
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaSlate
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.OledVoid
import com.example.ui.theme.RubyPulse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Translucent slide-in chat drawer (Mobile / Full-Screen) or docked chat panel (Tablet Split View)
 * designed so chatting never pauses the Netflix movie.
 */
@Composable
fun LiveChatPanel(
    messages: List<ChatMessage>,
    currentUserId: String,
    isTranslucentDrawer: Boolean,
    onSendMessage: (String) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val containerColor = if (isTranslucentDrawer) {
        OledVoid.copy(alpha = 0.84f)
    } else {
        CinemaSlate
    }

    Surface(
        color = containerColor,
        border = if (isTranslucentDrawer) BorderStroke(1.dp, CinemaBorder.copy(alpha = 0.7f)) else null,
        shape = if (isTranslucentDrawer) {
            RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)
        } else {
            RoundedCornerShape(0.dp)
        },
        modifier = modifier
            .fillMaxHeight()
            .testTag("live_chat_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .then(if (isTranslucentDrawer) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = CinemaCrimson,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.room_chat_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = IceWhite
                    )
                }
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("close_chat_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_chat),
                            tint = MutedSilver
                        )
                    }
                }
            }

            HorizontalDivider(color = CinemaBorder.copy(alpha = 0.6f))

            // Messages feed
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MutedSilver.copy(alpha = 0.55f),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.room_chat_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSilver
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.senderUid}_${it.text.hashCode()}" } }) { msg ->
                        val isSelf = msg.senderUid == currentUserId
                        val timestampStr = msg.createdAt?.toDate()?.let { timeFormat.format(it) }
                            ?: timeFormat.format(Date())

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isSelf) Alignment.End else Alignment.Start
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSelf) "You" else msg.senderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelf) RubyPulse else MutedSilver,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = timestampStr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSilver.copy(alpha = 0.65f)
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 14.dp,
                                    topEnd = 14.dp,
                                    bottomStart = if (isSelf) 14.dp else 4.dp,
                                    bottomEnd = if (isSelf) 4.dp else 14.dp
                                ),
                                color = if (isSelf) {
                                    CinemaCrimson.copy(alpha = 0.85f)
                                } else {
                                    ElevatedGlass.copy(alpha = 0.9f)
                                },
                                border = if (isSelf) null else BorderStroke(1.dp, CinemaBorder.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IceWhite,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = CinemaBorder.copy(alpha = 0.6f))

            // Composer bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledVoid.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 500) draft = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.room_chat_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSilver
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = IceWhite),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinemaCrimson,
                        unfocusedBorderColor = CinemaBorder,
                        focusedContainerColor = ElevatedGlass.copy(alpha = 0.7f),
                        unfocusedContainerColor = ElevatedGlass.copy(alpha = 0.5f),
                        cursorColor = CinemaCrimson
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (draft.isNotBlank()) {
                                onSendMessage(draft)
                                draft = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Surface(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    },
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) CinemaCrimson else ElevatedGlass,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (draft.isNotBlank()) IceWhite else MutedSilver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
