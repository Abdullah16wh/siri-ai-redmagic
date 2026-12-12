package com.liquidglass.gemini.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.SpaceGroteskFontFamily
import com.liquidglass.gemini.model.ConversationMessage
import com.liquidglass.gemini.model.ConversationThread
import com.liquidglass.gemini.model.ConversationThreadHelper
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.MessageRole

private val DRAFT_SUGGESTIONS = listOf(
    "What is the weather in San Francisco?",
    "Start a 5 minute focus timer",
    "What is the score or status on my screen?"
)

@Composable
fun ThreadDetailOverlay(
    thread: ConversationThread?,
    isNewDraft: Boolean,
    isSendingReply: Boolean,
    isGeminiAppInstalled: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    onSendMessage: (threadId: String?, prompt: String) -> Unit,
    onResumeInOverlay: (String) -> Unit,
    onOverlayGeminiApp: () -> Unit,
    onTogglePin: (String) -> Unit,
    onDeleteThread: (String) -> Unit,
    onWidgetAction: (threadId: String, GeminiWidgetAction) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var replyInput by rememberSaveable(thread?.id ?: "new_draft") { mutableStateOf("") }
    val listState = rememberLazyListState()

    val messageCount = thread?.messages?.size ?: 0
    LaunchedEffect(messageCount) {
        if (messageCount > 0) {
            listState.animateScrollToItem(messageCount - 1)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        LiquidGlassAmbientCanvas(
            primaryTint = ambientPrimary,
            accentTint = ambientAccent,
            animateTilt = true
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .liquidGlassSurface(cornerRadius = 24.dp, elevated = true)
                                .testTag("thread_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_threads_back),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = thread?.title ?: "New Gemini Thread",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subLine = if (thread != null) {
                                buildString {
                                    append(ConversationThreadHelper.formatRelativeTimestamp(thread.updatedAtMs))
                                    if (thread.sourceAppLabel.isNotBlank()) {
                                        append(" · ")
                                        append(thread.sourceAppLabel)
                                    }
                                }
                            } else {
                                "Saved automatically to your Threads Hub"
                            }
                            Text(
                                text = subLine,
                                fontSize = 11.5.sp,
                                color = ChromeMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (thread != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = { onTogglePin(thread.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .liquidGlassSurface(
                                        cornerRadius = 24.dp,
                                        tint = if (thread.isPinned) PrismAmber else Color.Transparent,
                                        elevated = thread.isPinned
                                    )
                                    .testTag("thread_detail_pin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = stringResource(R.string.cd_thread_pin),
                                    tint = if (thread.isPinned) PrismAmber else ChromeSilver,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { onDeleteThread(thread.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .liquidGlassSurface(cornerRadius = 24.dp)
                                    .testTag("thread_detail_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_thread_delete),
                                    tint = CrimsonAlert,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Quick Handoff Action Strip (Resume in Glass Overlay | Overlay Gemini App)
                if (thread != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = { onResumeInOverlay(thread.id) },
                            accentColor = AppleBlue,
                            height = 48.dp,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("thread_resume_overlay_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.threads_resume_overlay),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isGeminiAppInstalled) {
                            LiquidGlassButton(
                                onClick = onOverlayGeminiApp,
                                accentColor = null,
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .testTag("thread_overlay_gemini_app_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = PrismCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Gemini App",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Conversation Message List
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (thread == null || (isNewDraft && thread.messages.isEmpty())) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LiquidGlassPanel(
                                cornerRadius = 24.dp,
                                tint = IndigoTrack,
                                contentPadding = 18.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = PrismCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Start a Liquid Glass Thread",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Ask anything below or tap a quick starter. You can reopen this thread anytime or float it back into the overlay.",
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = ChromeMuted
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DRAFT_SUGGESTIONS.forEachIndexed { idx, prompt ->
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .clip(RoundedCornerShape(50))
                                            .liquidGlassSurface(
                                                cornerRadius = 50.dp,
                                                tint = PrismCyan,
                                                elevated = true
                                            )
                                            .clickable(role = Role.Button) {
                                                onSendMessage(null, prompt)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .testTag("draft_suggestion_$idx"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = prompt,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("thread_messages_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = thread.messages,
                                key = { it.id }
                            ) { msg ->
                                ThreadMessageBubble(
                                    message = msg,
                                    ambientPrimary = ambientPrimary,
                                    ambientAccent = ambientAccent,
                                    onWidgetAction = { action ->
                                        onWidgetAction(thread.id, action)
                                    }
                                )
                            }
                            if (isSendingReply) {
                                item(key = "sending_indicator") {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .liquidGlassSurface(cornerRadius = 20.dp)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = PrismCyan,
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "Gemini is thinking…",
                                            fontSize = 13.sp,
                                            color = ChromeSilver
                                        )
                                    }
                                }
                            }
                            item(key = "bottom_spacer") {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Bottom Reply Composer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .liquidGlassSurface(
                            cornerRadius = 28.dp,
                            elevated = true,
                            meniscusStrength = 1.1f
                        )
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        BasicTextField(
                            value = replyInput,
                            onValueChange = { replyInput = it },
                            maxLines = 4,
                            cursorBrush = SolidColor(PrismCyan),
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 15.sp,
                                color = Color.White
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val clean = replyInput.trim()
                                    if (clean.isNotEmpty() && !isSendingReply) {
                                        replyInput = ""
                                        onSendMessage(thread?.id, clean)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("thread_reply_input"),
                            decorationBox = { inner ->
                                if (replyInput.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.threads_reply_placeholder),
                                        fontSize = 14.sp,
                                        color = ChromeMuted
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    val canSend = replyInput.isNotBlank() && !isSendingReply
                    IconButton(
                        onClick = {
                            val clean = replyInput.trim()
                            if (clean.isNotEmpty() && !isSendingReply) {
                                replyInput = ""
                                onSendMessage(thread?.id, clean)
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .liquidGlassSurface(
                                cornerRadius = 24.dp,
                                tint = if (canSend) AppleBlue else Color.Transparent,
                                elevated = canSend
                            )
                            .testTag("thread_send_reply_button")
                    ) {
                        if (isSendingReply) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.threads_send_reply),
                                tint = if (canSend) Color.White else ChromeMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadMessageBubble(
    message: ConversationMessage,
    ambientPrimary: Color,
    ambientAccent: Color,
    onWidgetAction: (GeminiWidgetAction) -> Unit
) {
    val isUser = message.role == MessageRole.USER
    val timeText = ConversationThreadHelper.formatRelativeTimestamp(message.timestampMs)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(if (isUser) 0.84f else 0.94f)
                .clip(RoundedCornerShape(22.dp))
                .liquidGlassSurface(
                    cornerRadius = 22.dp,
                    tint = if (isUser) AppleBlue else IndigoTrack,
                    elevated = !isUser
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isUser) "You" else "Gemini",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isUser) Color.White.copy(alpha = 0.82f) else PrismCyan
                )
                Text(
                    text = timeText,
                    fontSize = 10.sp,
                    color = ChromeMuted
                )
            }

            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = Color.White.copy(alpha = 0.94f)
                )
            }

            message.widget?.let { widget ->
                NestedFrostedWidgetPill(
                    widget = widget,
                    ambientPrimary = ambientPrimary,
                    ambientAccent = ambientAccent,
                    onAction = onWidgetAction
                )
            }
        }
    }
}
