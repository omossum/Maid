package com.cherry.butler.feature.chats

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** The last twenty bots whose page was opened, newest first. Kept on the phone: one per line. */
object RecentBots {
    data class Bot(val id: String, val name: String)

    private const val MAX = 20
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("butler_prefs", Context.MODE_PRIVATE)

    fun all(c: Context): List<Bot> = prefs(c).getString("recent_bots", null).orEmpty().lines()
        .mapNotNull { it.split('\t').takeIf { p -> p.size >= 2 }?.let { p -> Bot(p[0], p[1]) } }

    fun add(c: Context, id: String, name: String) {
        val next = listOf(Bot(id, name)) + all(c).filter { it.id != id }
        prefs(c).edit().putString("recent_bots", next.take(MAX).joinToString("\n") { it.id + "\t" + it.name.replace('\t', ' ').replace('\n', ' ') }).apply()
        version++
    }

    fun clear(c: Context) {
        prefs(c).edit().remove("recent_bots").apply()
        version++
    }
}

@Composable
fun RecentBotsButton(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val bots = remember(RecentBots.version) { RecentBots.all(context) }
    if (bots.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.padding(horizontal = 12.dp)) { Text("Recently viewed bots") }
    if (open) com.cherry.butler.ui.components.ButlerSheet(onDismiss = { open = false }, skipPartiallyExpanded = true) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp)) {
            item {
                Row {
                    Text("Recently viewed", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { RecentBots.clear(context); open = false }) { Text("Clear") }
                }
            }
            items(bots, key = { it.id }) { bot ->
                Text(bot.name, Modifier.fillMaxWidth().clickable { open = false; onOpen(bot.id) }.padding(vertical = 14.dp))
            }
        }
    }
}

@Composable
internal fun RememberViewed(id: String?, name: String?) {
    val context = LocalContext.current
    LaunchedEffect(id) { if (id != null && !name.isNullOrBlank()) RecentBots.add(context, id, name) }
}
