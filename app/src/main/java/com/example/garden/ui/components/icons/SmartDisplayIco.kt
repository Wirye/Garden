package com.example.garden.ui.components.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val SmartDisplayIco: ImageVector
    get() {
        if (_SmartDisplay24DpE3E3E3FILL0Wght400GRAD0Opsz24 != null) {
            return _SmartDisplay24DpE3E3E3FILL0Wght400GRAD0Opsz24!!
        }
        _SmartDisplay24DpE3E3E3FILL0Wght400GRAD0Opsz24 = ImageVector.Builder(
            name = "SmartDisplay24DpE3E3E3FILL0Wght400GRAD0Opsz24",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color(0xFFE3E3E3))) {
                moveTo(9.5f, 16.5f)
                lineToRelative(7f, -4.5f)
                lineToRelative(-7f, -4.5f)
                verticalLineToRelative(9f)
                close()
                moveTo(4f, 20f)
                quadToRelative(-0.82f, 0f, -1.41f, -0.59f)
                reflectiveQuadTo(2f, 18f)
                lineTo(2f, 6f)
                quadTo(2f, 5.18f, 2.59f, 4.59f)
                reflectiveQuadTo(4f, 4f)
                lineTo(20f, 4f)
                quadToRelative(0.83f, 0f, 1.41f, 0.59f)
                quadTo(22f, 5.18f, 22f, 6f)
                lineTo(22f, 18f)
                quadToRelative(0f, 0.82f, -0.59f, 1.41f)
                reflectiveQuadTo(20f, 20f)
                lineTo(4f, 20f)
                close()
                moveTo(4f, 18f)
                lineTo(20f, 18f)
                lineTo(20f, 6f)
                lineTo(4f, 6f)
                lineTo(4f, 18f)
                close()
                moveTo(4f, 18f)
                lineTo(4f, 6f)
                lineTo(4f, 18f)
                close()
            }
        }.build()

        return _SmartDisplay24DpE3E3E3FILL0Wght400GRAD0Opsz24!!
    }

@Suppress("ObjectPropertyName")
private var _SmartDisplay24DpE3E3E3FILL0Wght400GRAD0Opsz24: ImageVector? = null
