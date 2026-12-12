package com.gyan.r2pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gyan.r2pro.data.AiDiscoveryConfig
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.AskR2
import com.gyan.r2pro.data.TitleItem

/**
 * Stage 10 — "Ask R2" catalog assistant sheet + long-press card actions.
 * The assistant answers only from the real catalog (see data/Discovery.kt);
 * a server AI provider is NOT CONFIGURED and the sheet says so.
 */

private data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val titles: List<TitleItem> = emptyList()
)

@Composable
fun AskR2Sheet(
    state: AppState,
    onDismiss: () -> Unit,
    onOpen: (TitleItem) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var messages by remember {
        mutableStateOf(
            listOf(
                ChatMessage(
                    fromUser = false,
                    text = "Hi Gyan, I am Ask R2. Tell me a mood or a title you liked — " +
                        "for example \"sad anime hindi dubbed\", \"top rated series\" " +
                        "or \"something like Neon Ronin\". I only suggest titles that " +
                        "really exist in the R2 PRO catalog."
                )
            )
        )
    }
    val listState = rememberLazyListState()

    fun send(raw: String) {
        val query = raw.trim()
        if (query.isEmpty()) return
        state.addRecentSearch(query)
        val replyMessage = runCatching { AskR2.answer(state, query) }
            .fold(
                onSuccess = { reply ->
                    ChatMessage(false, reply.text, reply.titles.distinctBy { it.id })
                },
                onFailure = {
                    ChatMessage(
                        false,
                        "Sorry, I could not search the catalog just now. " +
                            "Please try again."
                    )
                }
            )
        messages = (messages + ChatMessage(true, query) + replyMessage)
            .takeLast(60)
        input = ""
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            cornerRadius = 20.dp, strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .imePadding()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(R2.GlassStrong)
                            .border(1.dp, R2.GlassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome, contentDescription = null,
                            tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Ask R2", color = R2.TextPrimary,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText(AiDiscoveryConfig.status, color = R2.TextMuted, size = 11)
                    }
                    GlassIconButton(
                        Icons.Filled.Close, "Close", onClick = onDismiss,
                        size = 40.dp, iconSize = 18.dp
                    )
                }
                Spacer(Modifier.height(14.dp))

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(messages, key = { index, _ -> index }) { _, message ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (message.fromUser) {
                                Alignment.End
                            } else {
                                Alignment.Start
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 18.dp, topEnd = 18.dp,
                                            bottomStart = if (message.fromUser) 18.dp else 6.dp,
                                            bottomEnd = if (message.fromUser) 6.dp else 18.dp
                                        )
                                    )
                                    .background(
                                        if (message.fromUser) R2.Accent else R2.Glass
                                    )
                                    .border(
                                        1.dp,
                                        if (message.fromUser) Color.Transparent else R2.GlassBorder,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    message.text,
                                    color = if (message.fromUser) R2.OnAccent else R2.TextPrimary,
                                    fontSize = 14.sp, lineHeight = 20.sp
                                )
                            }
                            if (message.titles.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(end = 8.dp)
                                ) {
                                    items(message.titles, key = { it.id }) { item ->
                                        PosterCard(
                                            item,
                                            onClick = {
                                                onDismiss()
                                                onOpen(item)
                                            },
                                            width = 92
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(
                        listOf(
                            "Recommend something",
                            "Sad anime hindi dubbed",
                            "Top rated series",
                            "Funny movie under 2 hours",
                            "Something like Neon Ronin"
                        ),
                        key = { index, _ -> index }
                    ) { _, suggestion ->
                        GlassChip(suggestion, false, { send(suggestion) })
                    }
                }
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(R2.Glass)
                            .border(1.dp, R2.GlassBorder, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (input.isEmpty()) {
                                Text(
                                    "Ask for a movie, anime or series...",
                                    color = R2.TextMuted, fontSize = 14.sp
                                )
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = { input = it.take(500) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    imeAction = ImeAction.Send
                                ),
                                keyboardActions = KeyboardActions(
                                    onSend = { send(input) }
                                ),
                                textStyle = TextStyle(color = R2.TextPrimary, fontSize = 14.sp),
                                cursorBrush = SolidColor(R2.Accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassIconButton(
                        icon = Icons.Filled.Send,
                        contentDescription = "Send",
                        onClick = { send(input) },
                        size = 44.dp, iconSize = 20.dp, filled = true
                    )
                }
            }
        }
    }
}

/**
 * Long-press actions for poster cards: Like, Not Interested, My List,
 * Favorite. Like/Not Interested feed the recommendation engine.
 */
@Composable
fun CardActionSheet(
    item: TitleItem,
    state: AppState,
    onDismiss: () -> Unit,
    onOpen: (TitleItem) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TitleArtwork(
                        item,
                        modifier = Modifier
                            .width(46.dp)
                            .height(66.dp),
                        showTitle = false,
                        cornerRadius = 12
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title, color = R2.TextPrimary,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        MetaText(
                            "${item.type.label} • ${item.year} • ${item.genres.joinToString(", ")}",
                            size = 12
                        )
                    }
                    GlassIconButton(
                        Icons.Filled.Close, "Close", onClick = onDismiss,
                        size = 40.dp, iconSize = 18.dp
                    )
                }
                Spacer(Modifier.height(18.dp))

                ActionRow(
                    icon = Icons.Filled.ThumbUp,
                    label = if (state.isLiked(item.id)) "Liked — tap to undo" else "Like",
                    active = state.isLiked(item.id)
                ) {
                    state.toggleLike(item.id)
                    onDismiss()
                }
                ActionRow(
                    icon = Icons.Filled.ThumbDown,
                    label = if (state.isNotInterested(item.id)) {
                        "Hidden from recommendations — tap to undo"
                    } else {
                        "Not Interested"
                    },
                    active = state.isNotInterested(item.id)
                ) {
                    state.toggleNotInterested(item.id)
                    onDismiss()
                }
                ActionRow(
                    icon = if (state.isInMyList(item.id)) Icons.Filled.Check else Icons.Filled.Add,
                    label = if (state.isInMyList(item.id)) "In My List" else "Add to My List",
                    active = state.isInMyList(item.id)
                ) {
                    state.toggleMyList(item.id)
                    onDismiss()
                }
                ActionRow(
                    icon = if (state.isFavorite(item.id)) {
                        Icons.Filled.Favorite
                    } else {
                        Icons.Filled.FavoriteBorder
                    },
                    label = if (state.isFavorite(item.id)) "Favorited" else "Favorite",
                    active = state.isFavorite(item.id)
                ) {
                    state.toggleFavorite(item.id)
                    onDismiss()
                }
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "Open Details",
                    icon = Icons.Filled.Bookmark,
                    filled = true,
                    onClick = {
                        onDismiss()
                        onOpen(item)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                MetaText(
                    "Like and Not Interested tune your Recommended row on this device.",
                    color = R2.TextMuted, size = 11
                )
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) R2.GlassStrong else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (active) R2.TextPrimary else R2.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            color = if (active) R2.TextPrimary else R2.TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
        )
    }
    Spacer(Modifier.height(4.dp))
}
