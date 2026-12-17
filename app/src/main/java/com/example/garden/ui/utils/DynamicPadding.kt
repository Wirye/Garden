package com.example.garden.ui.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import kotlin.math.roundToInt

fun Modifier.dynamicPadding(paddingPx: () -> Float): Modifier = this.layout { measurable, constraints ->
    val pad = paddingPx().roundToInt()
    val horizontal = pad * 2
    val vertical = pad * 2

    val placeable = measurable.measure(
        constraints.offset(-horizontal, -vertical)
    )

    val width = constraints.constrainWidth(placeable.width + horizontal)
    val height = constraints.constrainHeight(placeable.height + vertical)

    layout(width, height) {
        placeable.place(pad, pad)
    }
}
