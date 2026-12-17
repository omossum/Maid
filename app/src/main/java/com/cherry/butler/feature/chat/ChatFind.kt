package com.cherry.butler.feature.chat

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cherry.butler.core.data.local.MessageEntity

/** Bookmarked lines, kept on the phone, per chat. */
internal class Bookmarks(context: Context, private val chatId: String) {
    private val prefs = context.getSharedPreferences("butler_bookmarks", Context.MODE_PRIVATE)
    var keys by mutableStateOf(prefs.getStringSet(chatId, null)?.toSet().orEmpty())
        private set

    private fun key(m: MessageEntity) = m.serverId?.toString() ?: "local${m.localId}"

    operator fun contains(m: MessageEntity) = key(m) in keys

    fun toggle(m: MessageEntity) {
        keys = if (m in this) keys - key(m) else keys + key(m)
        prefs.edit().putStringSet(chatId, keys).apply()
    }
}

/** Search this chat, or just its bookmarks; tapping a line goes to it. Newest first. */
@Composable
internal fun FindSheet(
    lines: List<MessageEntity>,
    bookmarks: Bookmarks,
    onPick: (MessageEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var onlyMarked by remember { mutableStateOf(false) }
    val found = lines.asReversed().filter {
        (!onlyMarked || it in bookmarks) && it.text.contains(query.trim(), ignoreCase = true)
    }
    com.cherry.butler.ui.components.ButlerSheet(onDismiss = onDismiss, skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxHeight(0.85f).navigationBarsPadding().padding(horizontal = 16.dp)) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search this chat") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FilterChip(selected = onlyMarked, onClick = { onlyMarked = !onlyMarked }, label = { Text("Bookmarked only") })
            if (found.isEmpty()) Text("Nothing found", Modifier.padding(vertical = 16.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(found, key = { it.localId }) { m ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(m) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val at = m.text.indexOf(query.trim(), ignoreCase = true).coerceAtLeast(0)
                        Column(Modifier.weight(1f)) {
                            Text(if (m.isBot) "Reply" else "You", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(m.text.substring((at - 40).coerceAtLeast(0)), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { bookmarks.toggle(m) }) {
                            Icon(if (m in bookmarks) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (m in bookmarks) "Remove bookmark" else "Bookmark")
                        }
                    }
                }
            }
        }
    }
}
