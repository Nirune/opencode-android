package ai.opencode.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

/** Settings › Appearance › Colorful Replies: what a reply's Markdown draws in, from the theme's syntax colours. */
@Immutable
data class ReplyColors(
    val heading: Color,
    val strong: Color,
    val emphasis: Color,
    val code: Color,
    val quote: Color,
) {
    companion object {
        /** WCAG AA for body text. */
        private const val MIN_CONTRAST = 4.5f

        /** A colour too faint to read on [canvas] gives way to [fallback]. */
        fun of(variant: ThemeVariant, canvas: Color, fallback: Color): ReplyColors {
            fun readable(color: Color) = if (contrast(color.compositeOver(canvas), canvas) >= MIN_CONTRAST) color else fallback
            return ReplyColors(
                heading = readable(variant.syntaxKeyword.color),
                strong = readable(variant.syntaxType.color),
                emphasis = readable(variant.syntaxNumber.color),
                code = readable(variant.syntaxString.color),
                quote = readable(variant.syntaxComment.color),
            )
        }

        fun contrast(first: Color, second: Color): Float {
            val a = first.luminance() + 0.05f
            val b = second.luminance() + 0.05f
            return if (a > b) a / b else b / a
        }
    }
}
