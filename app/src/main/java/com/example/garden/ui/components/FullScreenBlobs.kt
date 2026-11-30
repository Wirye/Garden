package com.example.garden.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.garden.ui.theme.windowInfo

@Composable
fun FullScreenBlobs(
    translationY: Float
) {
    Box(
        modifier = Modifier
            .size(
                width = MaterialTheme.windowInfo.widthDp,
                height = MaterialTheme.windowInfo.heightDp
            )
            .background(Color.Transparent)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(72.dp)
                .graphicsLayer {
                    alpha = 0.85f
                    this.translationY = translationY
                }
        ) {
            val width = size.width
            val height = size.height

            // Высота формы > 70% экрана (например, 78% высоты)
            val blobBottomY = height * 0.78f

            val leftColor = Color(0xFFA855F7)
            val centerColor = Color(0xFFEC4899)
            val rightColor = Color(0xFFF97316)

            // 1. Основной широкий полуовал во всю ширину экрана (100% width)
            val fullWidthPath = flatTopOvalPath(
                left = -width * 0.08f,
                right = width * 1.08f,
                bottom = blobBottomY,
                bellyDepth = height * 0.22f
            )
            drawPath(
                path = fullWidthPath,
                brush = Brush.verticalGradient(
                    0.0f to leftColor,
                    0.45f to centerColor.copy(alpha = 0.75f),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = blobBottomY
                )
            )

            // 2. Левый акцентный полуовал с плоским верхом и плавным затуханием вниз
            val leftPath = flatTopOvalPath(
                left = -width * 0.12f,
                right = width * 0.68f,
                bottom = height * 0.74f,
                bellyDepth = height * 0.18f
            )
            drawPath(
                path = leftPath,
                brush = Brush.verticalGradient(
                    0.0f to leftColor,
                    0.55f to leftColor.copy(alpha = 0.55f),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = height * 0.74f
                ),
                blendMode = BlendMode.Screen
            )

            // 3. Правый тёплый полуовал с плоским верхом
            val rightPath = flatTopOvalPath(
                left = width * 0.32f,
                right = width * 1.12f,
                bottom = height * 0.76f,
                bellyDepth = height * 0.2f
            )
            drawPath(
                path = rightPath,
                brush = Brush.verticalGradient(
                    0.0f to rightColor,
                    0.5f to rightColor.copy(alpha = 0.55f),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = height * 0.76f
                ),
                blendMode = BlendMode.Screen
            )
        }
    }
}

/**
 * Рисует фигуру с плоским верхним краем на y = 0f и скруглённым «овальным» низом.
 * @param bellyDepth насколько сильно бока расширяются/выгибаются перед сужением к нижней точке.
 */
private fun flatTopOvalPath(
    left: Float,
    right: Float,
    bottom: Float,
    bellyDepth: Float
): Path {
    val centerX = (left + right) / 2f
    val halfSpan = (right - left) / 2f
    val controlY = (bottom - bellyDepth).coerceAtLeast(0f)

    return Path().apply {
        moveTo(left, 0f)
        lineTo(right, 0f)
        // Правый скруглённый край вниз к нижней точке
        cubicTo(
            right, controlY * 0.65f,
            centerX + halfSpan * 0.65f, bottom,
            centerX, bottom
        )
        // Левый скруглённый край обратно к верхнему левому углу
        cubicTo(
            centerX - halfSpan * 0.65f, bottom,
            left, controlY * 0.65f,
            left, 0f
        )
        close()
    }
}
