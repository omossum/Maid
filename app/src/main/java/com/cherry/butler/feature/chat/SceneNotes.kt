package com.cherry.butler.feature.chat

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cherry.butler.core.data.local.MessageEntity
import org.json.JSONObject

/** Titled dividers you put above messages, each private or shown to the bot. Kept on the phone. */
internal object SceneNotes {
    data class Note(val title: String, val text: String, val forBot: Boolean)

    private var version by mutableIntStateOf(0)
    private var app: Context? = null
    /** The message a note is being written for. */
    var editing by mutableStateOf<Pair<String, MessageEntity>?>(null)

    private fun prefs() = app?.getSharedPreferences("butler_notes", Context.MODE_PRIVATE)
    private fun key(m: MessageEntity) = m.serverId?.toString() ?: "local${m.localId}"
    private fun all(chatId: String) = runCatching { JSONObject(prefs()?.getString(chatId, null) ?: "{}") }.getOrDefault(JSONObject())

    fun load(c: Context) { app = c.applicationContext }

    fun of(chatId: String, m: MessageEntity): Note? {
        version // read, so a change redraws
        val o = all(chatId).optJSONObject(key(m)) ?: return null
        return Note(o.optString("t"), o.optString("n"), o.optBoolean("b"))
    }

    fun put(chatId: String, m: MessageEntity, note: Note?) {
        val all = all(chatId)
        if (note == null) all.remove(key(m))
        else all.put(key(m), JSONObject().put("t", note.title).put("n", note.text).put("b", note.forBot))
        prefs()?.edit()?.putString(chatId, all.toString())?.apply()
        version++
    }

    fun forBot(chatId: String): String? {
        val all = all(chatId)
        val lines = all.keys().asSequence().mapNotNull { all.optJSONObject(it) }.filter { it.optBoolean("b") }
            .map { listOf(it.optString("t"), it.optString("n")).filter(String::isNotBlank).joinToString(": ") }.toList()
        return if (lines.isEmpty()) null else "Story notes from the user:\n" + lines.joinToString("\n")
    }
}

@Composable
internal fun SceneDivider(chatId: String, message: MessageEntity) {
    val note = SceneNotes.of(chatId, message) ?: return
    Column(
        Modifier.fillMaxWidth().clickable { SceneNotes.editing = chatId to message }.padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f))
            Text("  ${note.title}  ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(Modifier.weight(1f))
        }
        if (note.text.isNotBlank()) Text(note.text, style = MaterialTheme.typography.bodySmall)
        Text(if (note.forBot) "Bot can see this" else "Only you", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun SceneNoteDialog() {
    SceneNotes.load(LocalContext.current)
    val (chatId, message) = SceneNotes.editing ?: return
    val old = remember(message.localId) { SceneNotes.of(chatId, message) }
    var title by remember(message.localId) { mutableStateOf(old?.title.orEmpty()) }
    var text by remember(message.localId) { mutableStateOf(old?.text.orEmpty()) }
    var forBot by remember(message.localId) { mutableStateOf(old?.forBot ?: false) }
    fun close(save: () -> Unit) { save(); SceneNotes.editing = null }
    AlertDialog(
        onDismissRequest = { SceneNotes.editing = null },
        title = { Text("Scene marker") },
        text = {
            Column {
                OutlinedTextField(title, { title = it.take(60) }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(text, { text = it.take(500) }, label = { Text("Note (optional)") }, maxLines = 4)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(forBot, { forBot = it })
                    Text("  Bot can see this")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = { close { SceneNotes.put(chatId, message, SceneNotes.Note(title.trim(), text.trim(), forBot)) } }) { Text("Save") }
        },
        dismissButton = {
            if (old != null) TextButton(onClick = { close { SceneNotes.put(chatId, message, null) } }) { Text("Delete") }
        },
    )
}
