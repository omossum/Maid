package com.cherry.butler.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.cherry.butler.core.background.MediaListenerService
import com.cherry.butler.feature.settings.SettingsSection
import com.cherry.butler.feature.settings.SwitchRow
import kotlinx.coroutines.delay

/** Holds the screen on while this is on show, if the setting asks for it. */
@Composable
fun KeepAwake() {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    MediaPrefs.load(context)
    val on = MediaPrefs.awake
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

private object MediaPrefs {
    var awake by mutableStateOf(false)
        private set
    var bar by mutableStateOf(true)
        private set
    var details by mutableStateOf(false)
        private set
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("butler_prefs", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        bar = prefs(c).getBoolean("media_bar", true)
        details = prefs(c).getBoolean("media_details", false)
        awake = prefs(c).getBoolean("keep_awake", false)
        loaded = true
    }

    fun setAwake(c: Context, on: Boolean) {
        awake = on
        prefs(c).edit().putBoolean("keep_awake", on).apply()
    }

    fun setBar(c: Context, on: Boolean) {
        bar = on
        prefs(c).edit().putBoolean("media_bar", on).apply()
    }

    fun setDetails(c: Context, on: Boolean) {
        details = on
        prefs(c).edit().putBoolean("media_details", on).apply()
    }
}

private fun hasAccess(c: Context) = c.packageName in NotificationManagerCompat.getEnabledListenerPackages(c)

private data class Playing(val playing: Boolean, val title: String? = null, val artist: String? = null, val art: Bitmap? = null)

/** Previous, play/pause and next for whatever music app is playing. */
@Composable
fun MediaBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    MediaPrefs.load(context)
    if (!MediaPrefs.bar) return
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var now by remember { mutableStateOf<Playing?>(null) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    val owner = LocalLifecycleOwner.current
    val details = MediaPrefs.details

    LaunchedEffect(owner, details) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val session = if (details && hasAccess(context)) {
                    runCatching {
                        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                        val all = manager.getActiveSessions(ComponentName(context, MediaListenerService::class.java))
                        all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull()
                    }.getOrNull()
                } else {
                    null
                }
                controller = session
                val meta = session?.metadata
                now = when {
                    session != null -> Playing(
                        playing = session.playbackState?.state == PlaybackState.STATE_PLAYING,
                        title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE),
                        artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                        art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART),
                    )
                    // Without access, Android only says whether something is making sound. Once it
                    // has, the bar stays so a paused song can be started again.
                    audio.isMusicActive -> Playing(playing = true)
                    else -> now?.copy(playing = false, title = null, artist = null, art = null)
                }
                delay(1000)
            }
        }
    }

    val state = now ?: return

    fun press(key: Int) {
        val c = controller
        if (c != null) {
            when (key) {
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> c.transportControls.skipToPrevious()
                KeyEvent.KEYCODE_MEDIA_NEXT -> c.transportControls.skipToNext()
                else -> if (state.playing) c.transportControls.pause() else c.transportControls.play()
            }
        } else {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        }
        now = state.copy(playing = if (key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) !state.playing else state.playing)
    }

    Row(
        modifier = modifier
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .fillMaxWidth()
            .card(shape = RoundedCornerShape(24.dp), color = com.cherry.butler.core.design.ButlerTheme.colors.surfaceHigh)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = state.art
        if (art != null) {
            Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)))
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(state.title ?: "Media", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.artist?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        IconButton(onClick = { press(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }) { Icon(Icons.Rounded.SkipPrevious, "Previous track") }
        IconButton(onClick = { press(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }) {
            Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) "Pause" else "Play")
        }
        IconButton(onClick = { press(KeyEvent.KEYCODE_MEDIA_NEXT) }) { Icon(Icons.Rounded.SkipNext, "Next track") }
    }
}

@Composable
fun MediaSettings() {
    val context = LocalContext.current
    MediaPrefs.load(context)
    SettingsSection(title = "Media and screen", icon = Icons.Rounded.MusicNote) {
    SwitchRow(title = "Keep screen awake", subtitle = "While a chat is open", checked = MediaPrefs.awake, onChange = { MediaPrefs.setAwake(context, it) })
    SwitchRow(title = "Media controls", subtitle = "Play, pause and skip your music", checked = MediaPrefs.bar, onChange = { MediaPrefs.setBar(context, it) })
    SwitchRow(
        title = "Song title and art",
        subtitle = "Needs Android's notification access",
        checked = MediaPrefs.details,
        enabled = MediaPrefs.bar,
        onChange = { on ->
            MediaPrefs.setDetails(context, on)
            if (on && !hasAccess(context)) {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        },
    )
    }
}
