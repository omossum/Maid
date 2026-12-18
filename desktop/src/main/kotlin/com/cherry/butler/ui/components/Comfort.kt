package com.cherry.butler.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Android only. */
object Comfort {
    var fullScreen = false
    var userImage = true
    fun save() = Unit
}

@Composable
fun ChatComfort(list: LazyListState) = Unit

fun Modifier.pinchZoom(): Modifier = this

@Composable
fun Zoomed(content: @Composable () -> Unit) = content()

@Composable
fun ComfortSettings() = Unit
