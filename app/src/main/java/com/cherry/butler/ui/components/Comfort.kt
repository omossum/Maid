package com.cherry.butler.ui.components

import android.app.Activity
import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cherry.butler.feature.settings.SettingsSection
import com.cherry.butler.feature.settings.SliderRow
import com.cherry.butler.feature.settings.SwitchRow
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Reading comforts: night dimmer, full screen, volume scrolling and pinch text size. */
object Comfort {
    var dim by mutableFloatStateOf(0f)
    var fullScreen by mutableStateOf(false)
    var volume by mutableStateOf(false)
    var zoom by mutableFloatStateOf(1f)
    var userImage by mutableStateOf(true)
    var bend by mutableFloatStateOf(1f)
    /** Set while a chat is open. Takes -1 for up, 1 for down. */
    var onVolume: ((Int) -> Unit)? = null
    private var app: Context? = null

    private fun prefs() = app?.getSharedPreferences("butler_prefs", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (app != null) return
        app = c.applicationContext
        prefs()?.let {
            dim = it.getFloat("comfort_dim", 0f)
            fullScreen = it.getBoolean("comfort_full", false)
            volume = it.getBoolean("comfort_volume", false)
            zoom = it.getFloat("comfort_zoom", 1f)
            userImage = it.getBoolean("comfort_user_image", true)
            bend = it.getFloat("comfort_bend", 1f)
            applyBend()
        }
    }

    /** Scales how far the glass bends the picture behind it, from the settled numbers. */
    fun applyBend() {
        GlassTuning.pull = Glass.RIM_PULL * bend
        GlassTuning.depth = Glass.RIM_DEPTH * bend
        GlassTuning.fringe = Glass.FRINGE + (bend - 1f).coerceAtLeast(0f) * 2f
    }

    fun save() {
        applyBend()
        prefs()?.edit()?.putFloat("comfort_dim", dim)?.putBoolean("comfort_full", fullScreen)
            ?.putBoolean("comfort_volume", volume)?.putBoolean("comfort_user_image", userImage)?.putFloat("comfort_bend", bend)?.putFloat("comfort_zoom", zoom)?.apply()
    }

    /** True when the key was used for scrolling. */
    fun key(event: KeyEvent): Boolean {
        val scroll = onVolume.takeIf { volume } ?: return false
        val way = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> -1
            KeyEvent.KEYCODE_VOLUME_DOWN -> 1
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) scroll(way)
        return true
    }
}

/** Darkens the app without taking any touches. Pop-up sheets and dialogs sit above it. */
@Composable
fun DimOverlay() {
    Comfort.load(LocalContext.current)
    if (Comfort.dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = Comfort.dim)))
}

@Composable
fun ChatComfort(list: LazyListState) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    Comfort.load(context)
    DisposableEffect(list) {
        // The list runs newest first, so "down" is backwards through it.
        val scroll: (Int) -> Unit = { way -> scope.launch { list.scroll { scrollBy(-way * list.layoutInfo.viewportSize.height * 0.7f) } } }
        Comfort.onVolume = scroll
        onDispose { if (Comfort.onVolume === scroll) Comfort.onVolume = null }
    }
    val full = Comfort.fullScreen
    DisposableEffect(view, full) {
        val window = (context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        if (full) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (full) bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** Two fingers change the chat's text size. Read ahead of the list, so it doesn't scroll. */
fun Modifier.pinchZoom(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pinched = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
                Comfort.zoom = (Comfort.zoom * event.calculateZoom()).coerceIn(0.7f, 1.8f)
                event.changes.forEach { it.consume() }
                pinched = true
            }
        } while (event.changes.any { it.pressed })
        if (pinched) Comfort.save()
    }
}

@Composable
fun Zoomed(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density, base.fontScale * Comfort.zoom), content = content)
}

@Composable
fun ComfortSettings() {
    Comfort.load(LocalContext.current)
    SettingsSection(title = "Reading comfort") {
        SliderRow("Night dimmer", Comfort.dim, 0f..0.8f, 0.05f, { "${(it * 100).toInt()}%" }, { Comfort.dim = it; Comfort.save() })
        SliderRow("Chat text size", Comfort.zoom, 0.7f..1.8f, 0.1f, { "${(it * 100).toInt()}%" }, { Comfort.zoom = it; Comfort.save() })
        SwitchRow(title = "Show my picture in chats", subtitle = "Your avatar beside your messages", checked = Comfort.userImage, onChange = { Comfort.userImage = it; Comfort.save() })
        SliderRow("Glass bending", Comfort.bend, 0f..2.5f, 0.25f, { "${(it * 100).toInt()}%" }, { Comfort.bend = it; Comfort.save() })
        SwitchRow(title = "Full-screen chat", subtitle = "Hides the top bar and Android's bars", checked = Comfort.fullScreen, onChange = { Comfort.fullScreen = it; Comfort.save() })
        SwitchRow(title = "Volume buttons scroll", subtitle = "While a chat is open", checked = Comfort.volume, onChange = { Comfort.volume = it; Comfort.save() })
    }
}
