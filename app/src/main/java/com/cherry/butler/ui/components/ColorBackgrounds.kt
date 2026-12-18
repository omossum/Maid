package com.cherry.butler.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private fun render(colors: List<Int>, angle: Float): Bitmap {
    val w = 720
    val h = 1280
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val a = Math.toRadians(angle.toDouble())
    val dx = sin(a).toFloat() * w / 2f
    val dy = -cos(a).toFloat() * h / 2f
    val paint = Paint().apply {
        shader = if (colors.size == 1) null else LinearGradient(w / 2f - dx, h / 2f - dy, w / 2f + dx, h / 2f + dy, colors.toIntArray(), null, Shader.TileMode.CLAMP)
        color = colors.first()
    }
    Canvas(bitmap).drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    return bitmap
}

/** Solid and gradient grounds for a chat, drawn here and kept in the backgrounds library. */
@Composable
fun ColorBackgrounds(onCreate: (Bitmap) -> Unit) {
    var picking by remember { mutableStateOf<Int?>(null) }
    var colors by remember { mutableStateOf(listOf(Color(0xFF1B1F3B), Color(0xFF6A3A7C))) }
    var gradient by remember { mutableStateOf(false) }
    var angle by remember { mutableFloatStateOf(180f) }
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedButton(onClick = { open = !open }) { Text("Solid or gradient color") }
        if (open) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { gradient = false }) { Text(if (!gradient) "Solid \u2713" else "Solid") }
                TextButton(onClick = { gradient = true }) { Text(if (gradient) "Gradient \u2713" else "Gradient") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picking = 0 }) { Text("Color 1") }
                if (gradient) OutlinedButton(onClick = { picking = 1 }) { Text("Color 2") }
            }
            if (gradient) {
                Text("Angle ${angle.toInt()}\u00B0")
                Slider(angle, { angle = it }, valueRange = 0f..360f)
            }
            Row {
                androidx.compose.foundation.layout.Box(Modifier.size(48.dp, 24.dp).androidBox(colors, gradient, angle))
                TextButton(onClick = {
                    onCreate(render(if (gradient) colors.map { it.toArgb() } else listOf(colors[0].toArgb()), angle))
                    open = false
                }) { Text("Use this background") }
            }
        }
    }
    picking?.let { which ->
        ColorPickerSheet(
            title = if (which == 0) "First color" else "Second color",
            initial = colors[which],
            recent = emptyList(),
            onPick = { picked -> colors = colors.toMutableList().also { it[which] = Color(picked.toInt()) }; picking = null },
            onDismiss = { picking = null },
        )
    }
}

private fun Modifier.androidBox(colors: List<Color>, gradient: Boolean, angle: Float): Modifier = this.then(
    androidx.compose.ui.draw.drawBehind {
        drawRect(if (gradient) androidx.compose.ui.graphics.Brush.linearGradient(colors) else androidx.compose.ui.graphics.SolidColor(colors[0]))
    },
)
