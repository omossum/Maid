package com.cherry.butler.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class BubbleShape(val label: String) {
    Classic("Classic"), Pill("Pill"), Square("Square"), Tailed("Tailed"), Custom("Custom corners"),
}

/** How chat bubbles are drawn (Bubbles layout only). Opacity is the fill's, never the text's. */
data class BubbleLook(
    val shape: BubbleShape = BubbleShape.Classic,
    val corner: Float = 18f,
    val mineOpacity: Float = 1f,
    val botOpacity: Float = 1f,
)

val LocalBubbleLook = staticCompositionLocalOf { BubbleLook() }

val TAIL_WIDTH = 8.dp

/** A rounded body with a small tail at the top: right for your lines, left for replies. */
private class TailedShape(private val mine: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val tail = with(density) { TAIL_WIDTH.toPx() }
        val r = CornerRadius(with(density) { 16.dp.toPx() })
        val right = mine == (layoutDirection == LayoutDirection.Ltr)
        val body = Path().apply {
            addRoundRect(
                RoundRect(
                    left = if (right) 0f else tail,
                    top = 0f,
                    right = if (right) size.width - tail else size.width,
                    bottom = size.height,
                    topLeftCornerRadius = if (right) r else CornerRadius.Zero,
                    topRightCornerRadius = if (right) CornerRadius.Zero else r,
                    bottomRightCornerRadius = r,
                    bottomLeftCornerRadius = r,
                ),
            )
        }
        val point = Path().apply {
            val edge = if (right) size.width - tail else tail
            val tip = if (right) size.width else 0f
            val inward = if (right) -1f else 1f
            moveTo(edge + inward, 0f)
            lineTo(tip, 0f)
            lineTo(edge + inward, tail * 1.5f)
            close()
        }
        return Outline.Generic(Path.combine(PathOperation.Union, body, point))
    }
}

@Composable
@ReadOnlyComposable
fun BubbleLook.outline(mine: Boolean): Shape {
    @Composable
    @ReadOnlyComposable
    fun rounded(radius: Float) = liftedShape(topStart = radius.dp, topEnd = radius.dp, bottomStart = radius.dp, bottomEnd = radius.dp)
    return when (shape) {
        BubbleShape.Classic -> liftedShape(
            topStart = if (mine) 18.dp else 6.dp, topEnd = if (mine) 6.dp else 18.dp,
            bottomStart = 18.dp, bottomEnd = 18.dp,
        )
        BubbleShape.Pill -> rounded(28f)
        BubbleShape.Square -> rounded(2f)
        BubbleShape.Tailed -> TailedShape(mine)
        BubbleShape.Custom -> rounded(corner)
    }
}
