package com.liquidglass.gemini.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SpaceGroteskFontFamily
import com.liquidglass.gemini.model.ConversationThread
import com.liquidglass.gemini.model.ConversationThreadHelper
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.model.ThreadFilter

private val QUICK_STARTER_PROMPTS = listOf(
    "Weather right now" to "Current weather",
    "Set a 5 minute focus timer" to "5m focus timer",
    "Summarize what's on my screen" to "Analyze screen"
)

@Composable
fun ConversationsHubSection(
    threads: List<ConversationThread>,
    searchQuery: String,
    activeFilter: ThreadFilter,
    isGeminiAppInstalled: Boolean,
    isAccessibilityEnabled: Boolean,
    isPinShortcutSupported: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (ThreadFilter) -> Unit,
    onOpenThread: (String) -> Unit,
    onStartNewChat: () -> Unit,
    onQuickStarterPrompt: (String) -> Unit,
    onOverlayGeminiApp: () -> Unit,
    onDownloadGeminiApp: () -> Unit,
    onPinThreadsShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFilters by remember { mutableStateOf(activeFilter != ThreadFilter.ALL) }
    var isSearchExpanded by remember { mutableStateOf(searchQuery.isNotBlank()) }

    val filteredThreads = remember(threads, searchQuery, activeFilter) {
        ConversationThreadHelper.filterAndSortThreads(threads, searchQuery, activeFilter)
    }
    val (leftColumn, rightColumn) = remember(filteredThreads) {
        ConversationThreadHelper.splitIntoMasonryColumns(filteredThreads)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GeminiAppCompanionCard(
            isGeminiAppInstalled = isGeminiAppInstalled,
            isAccessibilityEnabled = isAccessibilityEnabled,
            isPinShortcutSupported = isPinShortcutSupported,
            onOverlayGeminiApp = onOverlayGeminiApp,
            onDownloadGeminiApp = onDownloadGeminiApp,
            onPinThreadsShortcut = onPinThreadsShortcut
        )

        LiquidGlassPanel(
            cornerRadius = 26.dp,
            contentPadding = 16.dp
        ) {
            // Header: Conversations title + thread count + Filter toggle orb
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.threads_hub_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        if (threads.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .liquidGlassSurface(
                                        cornerRadius = 50.dp,
                                        tint = PrismCyan,
                                        elevated = false
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${threads.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrismCyan
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.threads_hub_subtitle),
                        fontSize = 12.sp,
                        color = ChromeMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showFilters = !showFilters },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .liquidGlassSurface(
                            cornerRadius = 24.dp,
                            tint = if (showFilters || activeFilter != ThreadFilter.ALL) PrismCyan else Color.Transparent,
                            elevated = showFilters || activeFilter != ThreadFilter.ALL
                        )
                        .testTag("threads_filter_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = stringResource(R.string.cd_threads_filter),
                        tint = if (showFilters || activeFilter != ThreadFilter.ALL) Color.White else ChromeSilver,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Expandable filter chips (All | Pinned | Widgets)
            AnimatedVisibility(
                visible = showFilters,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThreadFilter.entries.forEach { filter ->
                        val selected = activeFilter == filter
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(50))
                                .then(
                                    if (selected) {
                                        Modifier.liquidGlassSurface(
                                            cornerRadius = 50.dp,
                                            tint = IndigoTrack,
                                            elevated = true
                                        )
                                    } else {
                                        Modifier.liquidGlassWell(cornerRadius = 50.dp)
                                    }
                                )
                                .clickable(role = Role.Tab) { onSelectFilter(filter) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("threads_filter_${filter.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filter.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Color.White else ChromeMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2-Column Staggered Masonry Grid OR Clean Empty State
            if (filteredThreads.isEmpty()) {
                ThreadsEmptyState(
                    hasAnySavedThreads = threads.isNotEmpty(),
                    onClearSearch = {
                        onSearchQueryChange("")
                        onSelectFilter(ThreadFilter.ALL)
                    },
                    onQuickStarterPrompt = onQuickStarterPrompt,
                    onStartNewChat = onStartNewChat
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("threads_masonry_grid"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        leftColumn.forEach { thread ->
                            MasonryThreadCard(
                                thread = thread,
                                ambientPrimary = ambientPrimary,
                                ambientAccent = ambientAccent,
                                onClick = { onOpenThread(thread.id) }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rightColumn.forEach { thread ->
                            MasonryThreadCard(
                                thread = thread,
                                ambientPrimary = ambientPrimary,
                                ambientAccent = ambientAccent,
                                onClick = { onOpenThread(thread.id) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom Floating Search Pill + New Chat Compose Orb (matching reference layout)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isSearchExpanded) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .liquidGlassWell(cornerRadius = 50.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = PrismCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                cursorBrush = SolidColor(PrismCyan),
                                textStyle = TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 14.sp,
                                    color = Color.White
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("threads_search_input"),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.threads_search_placeholder),
                                            fontSize = 13.sp,
                                            color = ChromeMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            )
                        }
                        IconButton(
                            onClick = {
                                onSearchQueryChange("")
                                isSearchExpanded = false
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("threads_search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close search",
                                tint = ChromeMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .liquidGlassSurface(
                                cornerRadius = 50.dp,
                                elevated = true,
                                meniscusStrength = 1.1f
                            )
                            .clickable(role = Role.Button) { isSearchExpanded = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("threads_search_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_threads_search),
                            tint = ChromeSilver,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Search",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = ChromeSilver
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .liquidGlassSurface(
                            cornerRadius = 50.dp,
                            tint = AppleBlue,
                            elevated = true,
                            meniscusStrength = 1.2f
                        )
                        .clickable(role = Role.Button, onClick = onStartNewChat)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("threads_new_chat_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = stringResource(R.string.cd_threads_new_chat),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.threads_new_chat),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun GeminiAppCompanionCard(
    isGeminiAppInstalled: Boolean,
    isAccessibilityEnabled: Boolean,
    isPinShortcutSupported: Boolean,
    onOverlayGeminiApp: () -> Unit,
    onDownloadGeminiApp: () -> Unit,
    onPinThreadsShortcut: () -> Unit
) {
    LiquidGlassPanel(
        cornerRadius = 26.dp,
        tint = if (isGeminiAppInstalled) IndigoTrack else AppleBlue,
        elevated = true,
        contentPadding = 16.dp
    ) {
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
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .liquidGlassSurface(
                            cornerRadius = 19.dp,
                            tint = if (isGeminiAppInstalled) EmeraldLive else AppleBlue,
                            elevated = true
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = if (isGeminiAppInstalled) EmeraldLive else Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.companion_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = if (isGeminiAppInstalled) {
                            stringResource(R.string.companion_installed_subtitle)
                        } else {
                            stringResource(R.string.companion_missing_subtitle)
                        },
                        fontSize = 12.sp,
                        color = ChromeMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isGeminiAppInstalled) {
                LiquidGlassButton(
                    onClick = onOverlayGeminiApp,
                    accentColor = AppleBlue,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("companion_overlay_gemini_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAccessibilityEnabled) {
                            stringResource(R.string.companion_button_overlay_gemini)
                        } else {
                            "Enable & Overlay"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }

                LiquidGlassButton(
                    onClick = onDownloadGeminiApp,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("companion_play_store_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = ChromeSilver,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Play Store",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            } else {
                LiquidGlassButton(
                    onClick = onDownloadGeminiApp,
                    accentColor = AppleBlue,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("companion_download_gemini_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.companion_button_download_gemini),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }

                LiquidGlassButton(
                    onClick = onOverlayGeminiApp,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("companion_overlay_fallback_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = PrismCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Overlay",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        if (isPinShortcutSupported) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .liquidGlassWell(cornerRadius = 16.dp)
                    .clickable(role = Role.Button, onClick = onPinThreadsShortcut)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("companion_pin_shortcut_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddToHomeScreen,
                    contentDescription = null,
                    tint = PrismCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.companion_button_pin_shortcut),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ChromeSilver
                )
            }
        }
    }
}

@Composable
private fun MasonryThreadCard(
    thread: ConversationThread,
    ambientPrimary: Color,
    ambientAccent: Color,
    onClick: () -> Unit
) {
    val accent = accentColorForTopic(thread.topicAccent, ambientPrimary, ambientAccent)
    val timestampText = remember(thread.updatedAtMs) {
        ConversationThreadHelper.formatRelativeTimestamp(thread.updatedAtMs)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .liquidGlassSurface(
                cornerRadius = 22.dp,
                tint = accent,
                elevated = thread.isPinned,
                meniscusStrength = if (thread.isPinned) 1.2f else 0.95f
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(13.dp)
            .testTag("masonry_thread_card_${thread.id}"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Metadata row: Pin + Timestamp (matching reference card top caption)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (thread.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = PrismAmber,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = timestampText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = ChromeMuted,
                    maxLines = 1
                )
            }

            if (thread.turnCount > 2) {
                Text(
                    text = "${thread.turnCount / 2} turns",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent.copy(alpha = 0.9f)
                )
            }
        }

        // Bold Card Headline
        Text(
            text = thread.title,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        // Response Preview Text
        if (thread.previewText.isNotBlank()) {
            Text(
                text = thread.previewText,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 12.sp,
                lineHeight = 16.5.sp,
                color = ChromeSilver.copy(alpha = 0.74f),
                maxLines = if (thread.latestWidget != null) 3 else 5,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Embedded Visual / Widget Card Accent inside Masonry Card
        thread.latestWidget?.let { widget ->
            MasonryMiniWidgetBanner(
                widget = widget,
                accent = accent
            )
        } ?: if (thread.sourceAppLabel.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidGlassWell(cornerRadius = 50.dp)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = thread.sourceAppLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = ChromeMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Spacer(modifier = Modifier.height(1.dp))
        }
    }
}

@Composable
private fun MasonryMiniWidgetBanner(
    widget: RichWidgetData,
    accent: Color
) {
    val label = widget.title.ifBlank { widget.centerSubLabel.replace('\n', ' ') }.ifBlank { widget.type.name }
    val metric = widget.primaryValue.ifBlank { widget.leftScore }
    val secondary = widget.badge.ifBlank { widget.centerLabel }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.24f),
                            IndigoTrack.copy(alpha = 0.14f),
                            Color(0xFF0A0C12).copy(alpha = 0.85f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
            }
            .border(
                width = 0.8.dp,
                color = accent.copy(alpha = 0.34f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    fontSize = 10.sp,
                    color = ChromeSilver.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (metric.isNotBlank()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = metric,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ThreadsEmptyState(
    hasAnySavedThreads: Boolean,
    onClearSearch: () -> Unit,
    onQuickStarterPrompt: (String) -> Unit,
    onStartNewChat: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .liquidGlassWell(cornerRadius = 20.dp)
            .padding(16.dp)
            .testTag("threads_empty_state"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (hasAnySavedThreads) {
                "No Matching Conversations"
            } else {
                stringResource(R.string.threads_empty_title)
            },
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Text(
            text = if (hasAnySavedThreads) {
                "Try a different search keyword or reset your active filter."
            } else {
                stringResource(R.string.threads_empty_subtitle)
            },
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = ChromeMuted
        )

        if (hasAnySavedThreads) {
            LiquidGlassButton(
                onClick = onClearSearch,
                accentColor = IndigoTrack,
                height = 48.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("threads_reset_filter_button")
            ) {
                Text(
                    text = "Show All Conversations",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_STARTER_PROMPTS.forEachIndexed { idx, (fullPrompt, chipLabel) ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(50))
                            .liquidGlassSurface(
                                cornerRadius = 50.dp,
                                tint = PrismCyan,
                                elevated = true
                            )
                            .clickable(role = Role.Button) { onQuickStarterPrompt(fullPrompt) }
                            .padding(horizontal = 13.dp, vertical = 10.dp)
                            .testTag("threads_starter_chip_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chipLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

private fun accentColorForTopic(
    topic: GeminiWidgetType?,
    ambientPrimary: Color,
    ambientAccent: Color
): Color = when (topic) {
    GeminiWidgetType.WEATHER -> PrismCyan
    GeminiWidgetType.TIMER -> PrismAmber
    GeminiWidgetType.FLIGHT -> AppleBlue
    GeminiWidgetType.CALENDAR -> PrismViolet
    GeminiWidgetType.MEDIA -> PrismMagenta
    GeminiWidgetType.STOCK -> EmeraldLive
    GeminiWidgetType.NAVIGATION -> EmeraldLive
    GeminiWidgetType.SPORTS -> PrismAmber
    GeminiWidgetType.SMART_HOME -> PrismCyan
    GeminiWidgetType.PHOTO_RECALL -> ambientPrimary
    GeminiWidgetType.TRANSLATION -> IndigoTrack
    GeminiWidgetType.ACTION_RESULT -> AppleBlue
    GeminiWidgetType.GENERIC_DUAL, null -> ambientAccent
}
