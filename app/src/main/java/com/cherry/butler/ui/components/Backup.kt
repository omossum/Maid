package com.cherry.butler.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cherry.butler.feature.settings.SettingsSection
import com.cherry.butler.feature.settings.SwitchRow
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Only these leave the phone or come back: never a sign-in, a key, a proxy or the app lock. */
private val SETTINGS = listOf(
    "bubble_", "comfort_", "dice_", "keep_awake", "media_bar", "retry_presets", "addon_", "custom_", "recent_colors", "app_theme",
    "chat_bubbles", "chat_style", "thinking_", "thought_look", "depth", "glass_", "font_", "look_profiles", "text_color",
    "background_color", "rich_typing", "reply_glow", "chats_as_cards", "close_keyboard", "shift_enter", "writer",
    "write_prompt", "memory_compact", "recent_bots",
)

private class Part(val label: String, val prefs: List<String>, val dirs: List<String>)

private val PARTS = listOf(
    Part("Looks and settings", listOf("butler_prefs"), emptyList()),
    Part("Fonts and backgrounds", listOf("butler_backgrounds"), listOf("fonts", "backgrounds")),
    Part("Bookmarks, notes and who-knows lists", listOf("butler_bookmarks", "butler_notes", "butler_knowledge"), emptyList()),
)

private fun allowed(store: String, key: String) = store != "butler_prefs" || SETTINGS.any { key.startsWith(it) }

private fun export(c: Context, uri: Uri, parts: List<Part>) {
    ZipOutputStream(c.contentResolver.openOutputStream(uri, "wt")!!).use { zip ->
        val root = JSONObject()
        for (store in parts.flatMap { it.prefs }) {
            val out = JSONObject()
            c.getSharedPreferences(store, Context.MODE_PRIVATE).all.filterKeys { allowed(store, it) }.forEach { (k, v) ->
                val type = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is Set<*> -> "s"; else -> "t" }
                out.put(k, JSONArray().put(type).put(if (v is Set<*>) JSONArray(v.toList()) else v))
            }
            root.put(store, out)
        }
        zip.putNextEntry(ZipEntry("butler-backup.json"))
        zip.write(root.toString().toByteArray())
        for (dir in parts.flatMap { it.dirs }) {
            File(c.filesDir, dir).walkTopDown().filter { it.isFile }.forEach {
                zip.putNextEntry(ZipEntry(it.relativeTo(c.filesDir).invariantSeparatorsPath))
                it.inputStream().use { input -> input.copyTo(zip) }
            }
        }
    }
}

private fun import(c: Context, uri: Uri, parts: List<Part>) {
    var root: JSONObject? = null
    ZipInputStream(c.contentResolver.openInputStream(uri)!!).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == "butler-backup.json") {
                root = JSONObject(zip.readBytes().decodeToString())
                continue
            }
            // The backup file comes first, so anything else in a stranger's zip is refused.
            require(root != null) { "Not a Butler backup" }
            val file = File(c.filesDir, entry.name).canonicalFile
            val inside = parts.flatMap { it.dirs }.any { file.path.startsWith(File(c.filesDir, it).canonicalPath + File.separator) }
            if (entry.isDirectory || !inside) continue
            file.parentFile?.mkdirs()
            file.outputStream().use { zip.copyTo(it) }
        }
    }
    val data = requireNotNull(root) { "Not a Butler backup" }
    for (store in parts.flatMap { it.prefs }) {
        val from = data.optJSONObject(store) ?: continue
        val edit = c.getSharedPreferences(store, Context.MODE_PRIVATE).edit()
        from.keys().forEach { k ->
            if (!allowed(store, k)) return@forEach
            val pair = from.getJSONArray(k)
            when (pair.getString(0)) {
                "b" -> edit.putBoolean(k, pair.getBoolean(1))
                "i" -> edit.putInt(k, pair.getInt(1))
                "l" -> edit.putLong(k, pair.getLong(1))
                "f" -> edit.putFloat(k, pair.getDouble(1).toFloat())
                "s" -> pair.getJSONArray(1).let { a -> edit.putStringSet(k, List(a.length()) { a.getString(it) }.toSet()) }
                else -> edit.putString(k, pair.getString(1))
            }
        }
        edit.commit()
    }
}

/** Starts the app afresh, so every setting is read again. */
private fun restart(c: Context) {
    val launch = c.packageManager.getLaunchIntentForPackage(c.packageName) ?: return
    c.startActivity(Intent.makeRestartActivityTask(launch.component))
    Runtime.getRuntime().exit(0)
}

@Composable
fun BackupSettings() {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(PARTS.map { it.label }.toSet()) }
    val chosen = { PARTS.filter { it.label in picked } }

    fun run(done: String, work: () -> Unit, after: () -> Unit = {}) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(work) }
            Toast.makeText(app, if (result.isSuccess) done else "That didn't work: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
            if (result.isSuccess) after()
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) run("Backup saved", { export(app, uri, chosen()) })
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("Imported, restarting", { import(app, uri, chosen()) }, { restart(app) })
    }

    SettingsSection(title = "Export and import") {
        PARTS.forEach { part ->
            SwitchRow(title = part.label, subtitle = null, checked = part.label in picked, onChange = { picked = if (it) picked + part.label else picked - part.label })
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(enabled = picked.isNotEmpty(), onClick = { save.launch("butler-backup.zip") }) { Text("Export") }
            OutlinedButton(enabled = picked.isNotEmpty(), onClick = { open.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Import") }
        }
    }
}
