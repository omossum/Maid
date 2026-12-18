package com.cherry.butler.feature.chat

import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Animatable
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cherry.butler.feature.settings.SettingsSection
import com.cherry.butler.feature.settings.SwitchRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A D20 whose number goes out with your next message. */
internal object Dice {
    var show by mutableStateOf(true)
        private set
    var auto by mutableStateOf(false)
        private set
    /** Rolled and not yet sent, with the chat it was rolled in. */
    var waiting by mutableStateOf<Pair<String, Int>?>(null)
    private var loaded = false
    /** The roll the die on screen is landing on. */
    var thrown by mutableStateOf<Int?>(null)

    private val command = Regex("^/roll(?:\\s+([+-]\\d{1,2}))?(?:\\s+(.*))?$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    private fun prefs(c: Context) = c.getSharedPreferences("butler_prefs", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        show = prefs(c).getBoolean("dice_show", true)
        auto = prefs(c).getBoolean("dice_auto", false)
        loaded = true
    }

    fun setShow(c: Context, on: Boolean) {
        show = on
        prefs(c).edit().putBoolean("dice_show", on).apply()
    }

    fun setAuto(c: Context, on: Boolean) {
        auto = on
        prefs(c).edit().putBoolean("dice_auto", on).apply()
    }

    fun d20() = (1..20).random()

    /** What to send and what to tell the bot, or null when no die is in play. */
    fun apply(chatId: String, text: String): Pair<String, String>? {
        val typed = command.matchEntire(text)
        val held = waiting?.takeIf { it.first == chatId }?.second
        // Other commands are never rolled for.
        if (typed == null && (text.startsWith("/") || (held == null && !auto))) return null
        val roll = if (typed != null) d20() else held ?: d20()
        val bonus = typed?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val words = typed?.groupValues?.get(2)?.trim() ?: text
        waiting = null
        thrown = roll
        val shown = "\uD83C\uDFB2 d20: $roll" + if (bonus == 0) "" else " (${if (bonus > 0) "+" else ""}$bonus = ${roll + bonus})"
        val told = "The user's action is decided by a D20 roll: $shown. A natural 1 is a critical failure, " +
            "around 10 is a middling, mixed result, and a natural 20 is a critical success. " +
            "Scale the outcome in your reply to match."
        return listOf(words, "*$shown*").filter { it.isNotBlank() }.joinToString("\n\n") to told
    }
}

/** Over the message box: roll now, or roll with every message. */
@Composable
internal fun DiceBar(chatId: String) {
    val context = LocalContext.current
    Dice.load(context)
    ThrownDie()
    if (!Dice.show) return
    val held = Dice.waiting?.takeIf { it.first == chatId }?.second
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            onClick = {
                if (held != null) {
                    Dice.waiting = null
                } else {
                    val roll = Dice.d20()
                    Dice.waiting = chatId to roll
                    Dice.thrown = roll
                }
            },
            label = { Text("\uD83C\uDFB2 " + (held?.let { "$it, goes with your message (tap to drop)" } ?: "Roll d20")) },
        )
        FilterChip(selected = Dice.auto, onClick = { Dice.setAuto(context, !Dice.auto) }, label = { Text("Auto") })
    }
}

/** A D20 that tumbles in, slows and lands on the roll. It takes no touches and no focus. */
@Composable
private fun ThrownDie() {
    val roll = Dice.thrown ?: return
    val turn = remember { Animatable(0f) }
    var face by remember { mutableIntStateOf(roll) }
    LaunchedEffect(roll) {
        turn.snapTo(0f)
        launch { turn.animateTo(1f, tween(1400, easing = LinearOutSlowInEasing)) }
        var wait = 50L
        while (wait < 220L) {
            face = Dice.d20()
            delay(wait)
            wait += 14L
        }
        face = roll
        delay(1600)
        Dice.thrown = null
    }
    val fill = MaterialTheme.colorScheme.primaryContainer
    val edge = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Popup(alignment = Alignment.Center, properties = PopupProperties(focusable = false)) {
        Box(
            Modifier.size(180.dp).graphicsLayer {
                val left = 1f - turn.value
                rotationZ = left * 1080f
                rotationX = left * 540f
                translationY = -kotlin.math.abs(kotlin.math.sin(turn.value * 9.42f)) * left * 260f
                scaleX = 0.6f + 0.4f * turn.value
                scaleY = scaleX
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                fun at(degrees: Float, far: Float = r): Offset {
                    val a = Math.toRadians(degrees.toDouble())
                    return center + Offset((kotlin.math.cos(a) * far).toFloat(), (kotlin.math.sin(a) * far).toFloat())
                }
                // A d20 seen face on: a six-sided outline around the facing triangle.
                val rim = List(6) { at(-90f + it * 60f) }
                val front = listOf(at(-90f, r * 0.6f), at(30f, r * 0.6f), at(150f, r * 0.6f))
                val outline = Path().apply {
                    moveTo(rim[0].x, rim[0].y)
                    rim.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(outline, fill)
                drawPath(outline, edge, style = Stroke(4.dp.toPx()))
                val line = 2.dp.toPx()
                for (i in 0..2) {
                    drawLine(edge, front[i], front[(i + 1) % 3], line)
                    for (j in listOf(5, 0, 1)) drawLine(edge, front[i], rim[(i * 2 + j) % 6], line)
                }
            }
            Text(face.toString(), color = ink, style = MaterialTheme.typography.displaySmall)
        }
    }
}

@Composable
fun DiceSettings() {
    val context = LocalContext.current
    Dice.load(context)
    SettingsSection(title = "Dice") {
        SwitchRow(title = "Show dice in chat", subtitle = "/roll works either way", checked = Dice.show, onChange = { Dice.setShow(context, it) })
        SwitchRow(title = "Roll with every message", subtitle = "A D20 decides each reply", checked = Dice.auto, onChange = { Dice.setAuto(context, it) })
    }
}

/** Retry instructions you saved yourself. */
internal class RetryPresets(context: Context) {
    private val prefs = context.getSharedPreferences("butler_prefs", Context.MODE_PRIVATE)
    var all by mutableStateOf(prefs.getStringSet("retry_presets", null)?.sorted().orEmpty())
        private set

    private fun keep(next: List<String>) {
        all = next.sorted()
        prefs.edit().putStringSet("retry_presets", next.toSet()).apply()
    }

    fun add(text: String) = keep(all + text)
    fun remove(text: String) = keep(all - text)
}
