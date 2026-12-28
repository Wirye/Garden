package com.example.garden.ui.components.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val PlaylistPlayIco: ImageVector
    get() {
        if (_PlaylistPlay24DpE3E3E3FILL0Wght400GRAD0Opsz24 != null) {
            return _PlaylistPlay24DpE3E3E3FILL0Wght400GRAD0Opsz24!!
        }
        _PlaylistPlay24DpE3E3E3FILL0Wght400GRAD0Opsz24 = ImageVector.Builder(
            name = "PlaylistPlay24DpE3E3E3FILL0Wght400GRAD0Opsz24",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color(0xFFE3E3E3))) {
                moveTo(3f, 16f)
                lineTo(3f, 14f)
                horizontalLineToRelative(8f)
                verticalLineToRelative(2f)
                lineTo(3f, 16f)
                close()
                moveTo(3f, 12f)
                lineTo(3f, 10f)
                lineTo(15f, 10f)
                verticalLineToRelative(2f)
                lineTo(3f, 12f)
                close()
                moveTo(3f, 8f)
                lineTo(3f, 6f)
                lineTo(15f, 6f)
                lineTo(15f, 8f)
                lineTo(3f, 8f)
                close()
                moveTo(16f, 21f)
                lineTo(16f, 13f)
                lineToRelative(6f, 4f)
                lineToRelative(-6f, 4f)
                close()
            }
        }.build()

        return _PlaylistPlay24DpE3E3E3FILL0Wght400GRAD0Opsz24!!
    }

@Suppress("ObjectPropertyName")
private var _PlaylistPlay24DpE3E3E3FILL0Wght400GRAD0Opsz24: ImageVector? = null
