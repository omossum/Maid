
package com.cherry.butler.core.design

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** What the thinking line shows while a thought is being written: a Settings choice. */
enum class ThinkingLook(val key: String, val label: String, val blurb: String) {
    Butler("butler", "Butler", "A little pixel butler walks the line, the reply on his tray"),
    Dither("dither", "Dither", "Bands of dots drift along the line and thicken as the thought grows"),
    Field("field", "Dot field", "A field of dots, as on Browse, drifting in two slow waves"),
    Hearts("hearts", "Hearts", "Little hearts float up along the line"),
    Stars("stars", "Stars", "Stars twinkle and drift along the line"),
    Sparkles("sparkles", "Sparkles", "Tiny diamonds glint as the thought grows"),
    Bubbles("bubbles", "Bubbles", "Soft bubbles rise and fade"),
}

/** What a finished thought folds to above the reply: a Settings choice. */
enum class ThoughtLook(val key: String, val label: String, val blurb: String) {
    Stripe("stripe", "Stripe", "A line with the thought's first words"),
    Box("box", "Small box", "The animation continues in a small square, with an arrow beside it"),
    Button("button", "Button", "Just \"Thought for 12s\"; tap to read it"),
    Hearts("hearts", "Hearts", "A small box of still hearts beside \"Thought for 12s\""),
}

val LocalThinkingLook = staticCompositionLocalOf { ThinkingLook.Butler }
val LocalThoughtLook = staticCompositionLocalOf { ThoughtLook.Stripe }

/** The colour of the hearts, stars, diamonds and bubbles, while thinking and after; null keeps each one's own. */
object GlyphColor {
    var value by androidx.compose.runtime.mutableStateOf<Long?>(null)
}
