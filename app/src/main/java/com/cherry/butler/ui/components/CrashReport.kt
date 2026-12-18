package com.cherry.butler.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.File

/** Keeps the error behind a crash, and shows it once at the next start so it can be copied. */
object CrashReport {
    private fun file(c: Context) = File(c.filesDir, "last-crash.txt")

    fun install(c: Context) {
        val app = c.applicationContext
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(app).writeText(error.stackTraceToString().take(8000)) }
            before?.uncaughtException(thread, error)
        }
    }

    fun take(c: Context): String? = file(c).takeIf { it.exists() }?.let { f -> f.readText().also { f.delete() } }
}

@Composable
fun CrashDialog() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(CrashReport.take(context)) }
    val text = report ?: return
    AlertDialog(
        onDismissRequest = { report = null },
        title = { Text("Butler crashed last time") },
        text = { Text(text.lines().take(14).joinToString("\n"), style = androidx.compose.material3.MaterialTheme.typography.bodySmall) },
        confirmButton = {
            TextButton(onClick = {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", text))
                report = null
            }) { Text("Copy report") }
        },
        dismissButton = { TextButton(onClick = { report = null }) { Text("Close") } },
    )
}
