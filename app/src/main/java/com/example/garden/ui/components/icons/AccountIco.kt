package com.example.garden.ui.components.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val AccountIco: ImageVector
    get() {
        if (_AccountIco != null) {
            return _AccountIco!!
        }
        _AccountIco = ImageVector.Builder(
            name = "AccountIco",
            defaultWidth = 64.dp,
            defaultHeight = 64.dp,
            viewportWidth = 64f,
            viewportHeight = 64f
        ).apply {
            group(
                clipPathData = PathData {
                    moveTo(0f, 0f)
                    horizontalLineToRelative(64f)
                    verticalLineToRelative(64f)
                    horizontalLineToRelative(-64f)
                    close()
                }
            ) {
                path(fill = SolidColor(Color(0xFFFDFDFD))) {
                    moveTo(15.6f, 45.6f)
                    curveTo(17.867f, 43.867f, 20.4f, 42.5f, 23.2f, 41.5f)
                    curveTo(26f, 40.5f, 28.933f, 40f, 32f, 40f)
                    curveTo(35.067f, 40f, 38f, 40.5f, 40.8f, 41.5f)
                    curveTo(43.6f, 42.5f, 46.133f, 43.867f, 48.4f, 45.6f)
                    curveTo(49.956f, 43.778f, 51.167f, 41.711f, 52.033f, 39.4f)
                    curveTo(52.9f, 37.089f, 53.333f, 34.622f, 53.333f, 32f)
                    curveTo(53.333f, 26.089f, 51.256f, 21.056f, 47.1f, 16.9f)
                    curveTo(42.944f, 12.744f, 37.911f, 10.667f, 32f, 10.667f)
                    curveTo(26.089f, 10.667f, 21.056f, 12.744f, 16.9f, 16.9f)
                    curveTo(12.745f, 21.056f, 10.667f, 26.089f, 10.667f, 32f)
                    curveTo(10.667f, 34.622f, 11.1f, 37.089f, 11.967f, 39.4f)
                    curveTo(12.833f, 41.711f, 14.045f, 43.778f, 15.6f, 45.6f)
                    close()
                    moveTo(32f, 34.667f)
                    curveTo(29.378f, 34.667f, 27.167f, 33.767f, 25.367f, 31.967f)
                    curveTo(23.567f, 30.167f, 22.667f, 27.955f, 22.667f, 25.333f)
                    curveTo(22.667f, 22.711f, 23.567f, 20.5f, 25.367f, 18.7f)
                    curveTo(27.167f, 16.9f, 29.378f, 16f, 32f, 16f)
                    curveTo(34.622f, 16f, 36.833f, 16.9f, 38.633f, 18.7f)
                    curveTo(40.433f, 20.5f, 41.333f, 22.711f, 41.333f, 25.333f)
                    curveTo(41.333f, 27.955f, 40.433f, 30.167f, 38.633f, 31.967f)
                    curveTo(36.833f, 33.767f, 34.622f, 34.667f, 32f, 34.667f)
                    close()
                    moveTo(32f, 58.667f)
                    curveTo(28.311f, 58.667f, 24.844f, 57.967f, 21.6f, 56.567f)
                    curveTo(18.356f, 55.167f, 15.533f, 53.267f, 13.133f, 50.867f)
                    curveTo(10.733f, 48.467f, 8.833f, 45.644f, 7.433f, 42.4f)
                    curveTo(6.033f, 39.155f, 5.333f, 35.689f, 5.333f, 32f)
                    curveTo(5.333f, 28.311f, 6.033f, 24.844f, 7.433f, 21.6f)
                    curveTo(8.833f, 18.355f, 10.733f, 15.533f, 13.133f, 13.133f)
                    curveTo(15.533f, 10.733f, 18.356f, 8.833f, 21.6f, 7.433f)
                    curveTo(24.844f, 6.033f, 28.311f, 5.333f, 32f, 5.333f)
                    curveTo(35.689f, 5.333f, 39.156f, 6.033f, 42.4f, 7.433f)
                    curveTo(45.645f, 8.833f, 48.467f, 10.733f, 50.867f, 13.133f)
                    curveTo(53.267f, 15.533f, 55.167f, 18.355f, 56.567f, 21.6f)
                    curveTo(57.967f, 24.844f, 58.667f, 28.311f, 58.667f, 32f)
                    curveTo(58.667f, 35.689f, 57.967f, 39.155f, 56.567f, 42.4f)
                    curveTo(55.167f, 45.644f, 53.267f, 48.467f, 50.867f, 50.867f)
                    curveTo(48.467f, 53.267f, 45.645f, 55.167f, 42.4f, 56.567f)
                    curveTo(39.156f, 57.967f, 35.689f, 58.667f, 32f, 58.667f)
                    close()
                }
            }
        }.build()

        return _AccountIco!!
    }

@Suppress("ObjectPropertyName")
private var _AccountIco: ImageVector? = null
