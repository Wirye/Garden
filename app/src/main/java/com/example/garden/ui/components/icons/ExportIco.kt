package com.example.garden.ui.components.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val ExportIco: ImageVector
    get() {
        if (_ExportIco != null) {
            return _ExportIco!!
        }
        _ExportIco = ImageVector.Builder(
            name = "ExportIco",
            defaultWidth = 48.dp,
            defaultHeight = 48.dp,
            viewportWidth = 960f,
            viewportHeight = 960f
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(480f, 480f)
                close()
                moveTo(329f, 753f)
                lineTo(222f, 860f)
                quadToRelative(-9f, 9f, -21f, 8.5f)
                reflectiveQuadToRelative(-21.39f, -9.5f)
                quadToRelative(-8.61f, -9f, -8.61f, -21f)
                reflectiveQuadToRelative(9f, -21f)
                lineToRelative(107f, -107f)
                horizontalLineToRelative(-96f)
                quadToRelative(-12.75f, 0f, -21.37f, -8.68f)
                quadToRelative(-8.63f, -8.67f, -8.63f, -21.5f)
                quadToRelative(0f, -12.82f, 8.63f, -21.32f)
                quadToRelative(8.62f, -8.5f, 21.37f, -8.5f)
                horizontalLineToRelative(168f)
                quadToRelative(12.75f, 0f, 21.38f, 8.62f)
                quadTo(389f, 667.25f, 389f, 680f)
                verticalLineToRelative(168f)
                quadToRelative(0f, 12.75f, -8.68f, 21.37f)
                quadToRelative(-8.67f, 8.63f, -21.5f, 8.63f)
                quadToRelative(-12.82f, 0f, -21.32f, -8.63f)
                quadTo(329f, 860.75f, 329f, 848f)
                verticalLineToRelative(-95f)
                close()
                moveTo(168.5f, 581.37f)
                quadTo(160f, 572.75f, 160f, 560f)
                verticalLineToRelative(-420f)
                quadToRelative(0f, -24.75f, 17.63f, -42.38f)
                quadTo(195.25f, 80f, 220f, 80f)
                horizontalLineToRelative(340f)
                lineToRelative(240f, 240f)
                verticalLineToRelative(500f)
                quadToRelative(0f, 24.75f, -17.62f, 42.37f)
                quadTo(764.75f, 880f, 740f, 880f)
                horizontalLineTo(479f)
                quadToRelative(-12.75f, 0f, -21.37f, -8.68f)
                quadToRelative(-8.63f, -8.67f, -8.63f, -21.5f)
                quadToRelative(0f, -12.82f, 8.63f, -21.32f)
                quadToRelative(8.62f, -8.5f, 21.37f, -8.5f)
                horizontalLineToRelative(261f)
                verticalLineToRelative(-460f)
                horizontalLineTo(550f)
                quadToRelative(-12.75f, 0f, -21.37f, -8.63f)
                quadTo(520f, 342.75f, 520f, 330f)
                verticalLineToRelative(-190f)
                horizontalLineTo(220f)
                verticalLineToRelative(420f)
                quadToRelative(0f, 12.75f, -8.68f, 21.37f)
                quadToRelative(-8.67f, 8.63f, -21.5f, 8.63f)
                quadToRelative(-12.82f, 0f, -21.32f, -8.63f)
                close()
            }
        }.build()

        return _ExportIco!!
    }

@Suppress("ObjectPropertyName")
private var _ExportIco: ImageVector? = null
