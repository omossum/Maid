package com.cherry.butler.feature.chat

import androidx.compose.foundation.lazy.LazyListState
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
import kotlinx.coroutines.launch

/** Arrows to the start and the newest line, each only while there is somewhere to go. */
@Composable
internal fun JumpArrows(list: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val up by remember(list) { derivedStateOf { list.canScrollForward } }
    val down by remember(list) { derivedStateOf { list.canScrollBackward } }
    Column(modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Newest first: the start of the story is the last item.
        if (up) SmallFloatingActionButton(onClick = { scope.launch { list.scrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) } }) {
            Icon(Icons.Rounded.KeyboardArrowUp, "Jump to the top")
        }
        if (down) SmallFloatingActionButton(onClick = { scope.launch { list.scrollToItem(0) } }) {
            Icon(Icons.Rounded.KeyboardArrowDown, "Jump to the bottom")
        }
    }
}

/** Two quick taps in one place. Only watches, so buttons and long-press still work. */
internal fun Modifier.onDoubleTap(key: Any, act: () -> Unit): Modifier = pointerInput(key) {
    var last = 0L
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var moved = false
        var up = down
        do {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
            up = change
        } while (up.pressed)
        if (moved || up.uptimeMillis - down.uptimeMillis > 250) last = 0L
        else if (down.uptimeMillis - last < 300) { last = 0L; act() }
        else last = up.uptimeMillis
    }
}

/** Puts a line that failed to send back in the message box. Set by the open chat. */
internal var restoreToBox: ((String) -> Unit)? = null
