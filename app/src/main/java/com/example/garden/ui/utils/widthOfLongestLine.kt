package com.example.garden.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import kotlin.math.ceil


/**
 * Multiline Text takes the whole available width, even if all its lines are shorter.
 * This shrinks it to the longest line, so the next element in a Row stays right after it.
 */
@Composable
fun Modifier.widthOfLongestLine(
    text: String,
    style: TextStyle,
    maxLines: Int
): Modifier {
    val textMeasurer = rememberTextMeasurer()

    return layout { measurable, constraints ->
        val result = textMeasurer.measure(
            text = text,
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = maxLines,
            constraints = Constraints(maxWidth = constraints.maxWidth)
        )

        // A truncated title keeps the whole width, otherwise it could be cut even more
        val width = if (result.hasVisualOverflow) {
            constraints.maxWidth
        } else {
            val longestLine = (0 until result.lineCount).maxOf { line ->
                result.getLineRight(line) - result.getLineLeft(line)
            }
            ceil(longestLine).toInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        }

        val placeable = measurable.measure(constraints.copy(maxWidth = width))
        layout(placeable.width, placeable.height) {
            placeable.place(0, 0)
        }
    }
}
