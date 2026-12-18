package com.cherry.butler.feature.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cherry.butler.core.generation.Fact
import com.cherry.butler.core.generation.Knowledge

@Composable
internal fun KnowledgeSheet(chatId: Long, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val version = Knowledge.version
    val on = remember(version) { Knowledge.on(chatId) }
    val facts = remember(version) { Knowledge.facts(chatId) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var text by remember { mutableStateOf("") }
    var who by remember { mutableStateOf("") }
    fun edit(i: Int) {
        editing = i
        text = facts.getOrNull(i)?.text.orEmpty()
        who = facts.getOrNull(i)?.knows?.joinToString(", ").orEmpty()
    }
    com.cherry.butler.ui.components.ButlerSheet(onDismiss = onDismiss, skipPartiallyExpanded = true) {
        LazyColumn(Modifier.fillMaxHeight(0.85f).navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            item {
                Text("Who knows what", style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(on, { Knowledge.setOn(chatId, it) })
                    Text("  Track in this chat (extra model call per reply)")
                }
                if (Knowledge.progress >= 0) Text("Reading the whole chat… ${Knowledge.progress}%")
                Knowledge.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row {
                    TextButton(enabled = on && Knowledge.progress < 0, onClick = onUpdate) { Text("Scan whole chat") }
                    TextButton(onClick = { edit(facts.size) }) { Text("Add") }
                }
            }
            editing?.let { i ->
                item {
                    OutlinedTextField(text, { text = it }, label = { Text("What happened") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(who, { who = it }, label = { Text("Who knows (commas between names)") }, modifier = Modifier.fillMaxWidth())
                    Row {
                        TextButton(enabled = text.isNotBlank(), onClick = {
                            val next = facts.toMutableList()
                            val fact = Fact(text.trim(), Knowledge.names(who))
                            if (i < next.size) next[i] = fact else next.add(fact)
                            Knowledge.save(chatId, next)
                            editing = null
                        }) { Text("Save") }
                        TextButton(onClick = {
                            if (i < facts.size) Knowledge.save(chatId, facts.filterIndexed { n, _ -> n != i })
                            editing = null
                        }) { Text("Delete") }
                    }
                }
            }
            items(facts.size) { i ->
                TextButton(onClick = { edit(i) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(facts[i].text, color = MaterialTheme.colorScheme.onSurface)
                        Text("Knows: " + facts[i].knows.joinToString().ifEmpty { "nobody" }, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
