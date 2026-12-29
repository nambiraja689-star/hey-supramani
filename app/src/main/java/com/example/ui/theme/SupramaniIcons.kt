package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Compact 24x24 Material-style vector icons replacing material-icons-extended
 * to reduce APK DEX size by ~8–10 MB while keeping crisp UI iconography.
 */
object SupramaniIcons {

    private fun solidIcon(name: String, block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    val Mic: ImageVector by lazy {
        solidIcon("Mic") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 14f)
                curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
                verticalLineTo(5f)
                curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
                reflectiveCurveTo(9f, 3.34f, 9f, 5f)
                verticalLineToRelative(6f)
                curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
                close()
                moveTo(17f, 11f)
                curveToRelative(0f, 2.76f, -2.24f, 5f, -5f, 5f)
                reflectiveCurveToRelative(-5f, -2.24f, -5f, -5f)
                horizontalLineTo(5f)
                curveToRelative(0f, 3.53f, 2.61f, 6.43f, 6f, 6.92f)
                verticalLineTo(21f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(-3.08f)
                curveToRelative(3.39f, -0.49f, 6f, -3.39f, 6f, -6.92f)
                horizontalLineToRelative(-2f)
                close()
            }
        }
    }

    val MicOutlined: ImageVector by lazy {
        solidIcon("MicOutlined") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
                verticalLineToRelative(5f)
                curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
                reflectiveCurveToRelative(3f, -1.34f, 3f, -3f)
                verticalLineTo(6f)
                curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
                close()
                moveTo(6f, 11f)
                curveToRelative(0f, 3.31f, 2.69f, 6f, 6f, 6f)
                reflectiveCurveToRelative(6f, -2.69f, 6f, -6f)
                moveTo(12f, 17f)
                verticalLineToRelative(4f)
            }
        }
    }

    val Podcasts: ImageVector by lazy {
        solidIcon("Podcasts") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 13f)
                verticalLineToRelative(8f)
                moveTo(8.5f, 15.5f)
                curveToRelative(-2f, -2f, -2f, -5.1f, 0f, -7.1f)
                moveTo(15.5f, 8.4f)
                curveToRelative(2f, 2f, 2f, 5.1f, 0f, 7.1f)
                moveTo(5.7f, 18.3f)
                curveToRelative(-3.5f, -3.5f, -3.5f, -9.1f, 0f, -12.6f)
                moveTo(18.3f, 5.7f)
                curveToRelative(3.5f, 3.5f, 3.5f, 9.1f, 0f, 12.6f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 10f)
                arcToRelative(2f, 2f, 0f, true, false, 0f, 4f)
                arcToRelative(2f, 2f, 0f, true, false, 0f, -4f)
                close()
            }
        }
    }

    val Tune: ImageVector by lazy {
        solidIcon("Tune") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 17f); verticalLineToRelative(2f); horizontalLineToRelative(6f); verticalLineToRelative(-2f); horizontalLineTo(3f); close()
                moveTo(3f, 5f); verticalLineToRelative(2f); horizontalLineToRelative(10f); verticalLineTo(5f); horizontalLineTo(3f); close()
                moveTo(13f, 21f); verticalLineToRelative(-2f); horizontalLineToRelative(8f); verticalLineToRelative(-2f); horizontalLineToRelative(-8f); verticalLineToRelative(-2f); horizontalLineToRelative(-2f); verticalLineToRelative(6f); horizontalLineToRelative(2f); close()
                moveTo(7f, 9f); verticalLineToRelative(2f); horizontalLineTo(3f); verticalLineToRelative(2f); horizontalLineToRelative(4f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineTo(9f); horizontalLineTo(7f); close()
                moveTo(21f, 13f); verticalLineToRelative(-2f); horizontalLineTo(11f); verticalLineToRelative(2f); horizontalLineToRelative(10f); close()
                moveTo(15f, 9f); horizontalLineToRelative(2f); verticalLineTo(7f); horizontalLineToRelative(4f); verticalLineTo(5f); horizontalLineToRelative(-4f); verticalLineTo(3f); horizontalLineToRelative(-2f); verticalLineToRelative(6f); close()
            }
        }
    }

    val History: ImageVector by lazy {
        solidIcon("History") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 12f)
                arcToRelative(8f, 8f, 0f, true, false, 2.34f, -5.66f)
                lineTo(4f, 8.7f)
                moveTo(4f, 4f)
                verticalLineToRelative(4.7f)
                horizontalLineToRelative(4.7f)
                moveTo(12f, 8f)
                verticalLineToRelative(4.5f)
                lineToRelative(3f, 2f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        solidIcon("Shield") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                lineTo(4f, 5.5f)
                verticalLineToRelative(5.5f)
                curveToRelative(0f, 5.1f, 3.4f, 9.8f, 8f, 11f)
                curveToRelative(4.6f, -1.2f, 8f, -5.9f, 8f, -11f)
                verticalLineTo(5.5f)
                lineTo(12f, 2f)
                close()
            }
        }
    }

    val VerifiedUser: ImageVector by lazy {
        solidIcon("VerifiedUser") {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                lineTo(4f, 5.5f)
                verticalLineToRelative(5.5f)
                curveToRelative(0f, 5.1f, 3.4f, 9.8f, 8f, 11f)
                curveToRelative(4.6f, -1.2f, 8f, -5.9f, 8f, -11f)
                verticalLineTo(5.5f)
                lineTo(12f, 2f)
                close()
                moveTo(10.5f, 15.8f)
                lineTo(7f, 12.3f)
                lineToRelative(1.4f, -1.4f)
                lineToRelative(2.1f, 2.1f)
                lineToRelative(5.1f, -5.1f)
                lineTo(17f, 9.3f)
                lineToRelative(-6.5f, 6.5f)
                close()
            }
        }
    }

    val GraphicEq: ImageVector by lazy {
        solidIcon("GraphicEq") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7f, 18f); horizontalLineToRelative(2f); verticalLineTo(6f); horizontalLineTo(7f); verticalLineToRelative(12f); close()
                moveTo(11f, 22f); horizontalLineToRelative(2f); verticalLineTo(2f); horizontalLineToRelative(-2f); verticalLineToRelative(20f); close()
                moveTo(3f, 14f); horizontalLineToRelative(2f); verticalLineToRelative(-4f); horizontalLineTo(3f); verticalLineToRelative(4f); close()
                moveTo(15f, 18f); horizontalLineToRelative(2f); verticalLineTo(6f); horizontalLineToRelative(-2f); verticalLineToRelative(12f); close()
                moveTo(19f, 10f); verticalLineToRelative(4f); horizontalLineToRelative(2f); verticalLineToRelative(-4f); horizontalLineToRelative(-2f); close()
            }
        }
    }

    val Stop: ImageVector by lazy {
        solidIcon("Stop") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 6f); horizontalLineToRelative(12f); verticalLineToRelative(12f); horizontalLineTo(6f); close()
            }
        }
    }

    val StopCircle: ImageVector by lazy {
        solidIcon("StopCircle") {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(8f, 8f); horizontalLineToRelative(8f); verticalLineToRelative(8f); horizontalLineTo(8f); close()
            }
        }
    }

    val PauseCircle: ImageVector by lazy {
        solidIcon("PauseCircle") {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(9f, 8f); horizontalLineToRelative(2.2f); verticalLineToRelative(8f); horizontalLineTo(9f); close()
                moveTo(12.8f, 8f); horizontalLineToRelative(2.2f); verticalLineToRelative(8f); horizontalLineToRelative(-2.2f); close()
            }
        }
    }

    val PowerSettingsNew: ImageVector by lazy {
        solidIcon("PowerSettingsNew") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 3f); verticalLineToRelative(8f)
                moveTo(7.05f, 6.05f)
                arcToRelative(7f, 7f, 0f, true, false, 9.9f, 0f)
            }
        }
    }

    val VolumeUp: ImageVector by lazy {
        solidIcon("VolumeUp") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 9f); verticalLineToRelative(6f); horizontalLineToRelative(4f); lineToRelative(5f, 5f); verticalLineTo(4f); lineTo(7f, 9f); horizontalLineTo(3f); close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(15.5f, 8.5f); curveToRelative(1.5f, 1.5f, 1.5f, 5.5f, 0f, 7f)
                moveTo(18.5f, 5.5f); curveToRelative(3.2f, 3.2f, 3.2f, 9.8f, 0f, 13f)
            }
        }
    }

    val Wifi: ImageVector by lazy {
        solidIcon("Wifi") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(3f, 9f); curveToRelative(5f, -4.5f, 13f, -4.5f, 18f, 0f)
                moveTo(6.5f, 12.8f); curveToRelative(3f, -2.8f, 8f, -2.8f, 11f, 0f)
                moveTo(9.8f, 16.2f); curveToRelative(1.2f, -1.1f, 3.2f, -1.1f, 4.4f, 0f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 18.2f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, 2.8f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, -2.8f); close()
            }
        }
    }

    val WifiOff: ImageVector by lazy {
        solidIcon("WifiOff") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(3f, 9f); curveToRelative(5f, -4.5f, 13f, -4.5f, 18f, 0f)
                moveTo(6.5f, 12.8f); curveToRelative(3f, -2.8f, 8f, -2.8f, 11f, 0f)
                moveTo(4f, 4f); lineTo(20f, 20f)
            }
        }
    }

    val Hearing: ImageVector by lazy {
        solidIcon("Hearing") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(17f, 11f)
                arcToRelative(5f, 5f, 0f, true, false, -10f, 0f)
                curveToRelative(0f, 3.5f, 2f, 4.5f, 2f, 6.5f)
                curveToRelative(0f, 1.7f, 1.3f, 3f, 3f, 3f)
                curveToRelative(1.4f, 0f, 2.6f, -1f, 2.9f, -2.3f)
                moveTo(13.5f, 11f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, -3f, 0f)
            }
        }
    }

    val HearingDisabled: ImageVector by lazy {
        solidIcon("HearingDisabled") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(17f, 11f)
                arcToRelative(5f, 5f, 0f, true, false, -10f, 0f)
                moveTo(4f, 4f); lineTo(20f, 20f)
            }
        }
    }

    val BatteryFull: ImageVector by lazy {
        solidIcon("BatteryFull") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.67f, 4f); horizontalLineTo(14f); verticalLineTo(2f); horizontalLineToRelative(-4f); verticalLineToRelative(2f); horizontalLineTo(8.33f)
                curveTo(7.6f, 4f, 7f, 4.6f, 7f, 5.33f); verticalLineToRelative(15.33f); curveTo(7f, 21.4f, 7.6f, 22f, 8.33f, 22f)
                horizontalLineToRelative(7.33f); curveToRelative(0.74f, 0f, 1.34f, -0.6f, 1.34f, -1.33f); verticalLineTo(5.33f)
                curveTo(17f, 4.6f, 16.4f, 4f, 15.67f, 4f); close()
            }
        }
    }

    val BatteryAlert: ImageVector by lazy {
        solidIcon("BatteryAlert") {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(15.67f, 4f); horizontalLineTo(14f); verticalLineTo(2f); horizontalLineToRelative(-4f); verticalLineToRelative(2f); horizontalLineTo(8.33f)
                curveTo(7.6f, 4f, 7f, 4.6f, 7f, 5.33f); verticalLineToRelative(15.33f); curveTo(7f, 21.4f, 7.6f, 22f, 8.33f, 22f)
                horizontalLineToRelative(7.33f); curveToRelative(0.74f, 0f, 1.34f, -0.6f, 1.34f, -1.33f); verticalLineTo(5.33f)
                curveTo(17f, 4.6f, 16.4f, 4f, 15.67f, 4f); close()
                moveTo(11f, 8f); horizontalLineToRelative(2f); verticalLineToRelative(6f); horizontalLineToRelative(-2f); close()
                moveTo(11f, 16f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineToRelative(-2f); close()
            }
        }
    }

    val AccessibilityNew: ImageVector by lazy {
        solidIcon("AccessibilityNew") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f); arcToRelative(2f, 2f, 0f, true, false, 0f, 4f); arcToRelative(2f, 2f, 0f, true, false, 0f, -4f); close()
                moveTo(20.5f, 8f); horizontalLineToRelative(-17f); verticalLineToRelative(2f); horizontalLineTo(9f); verticalLineToRelative(12f); horizontalLineToRelative(2f); verticalLineToRelative(-6f); horizontalLineToRelative(2f); verticalLineToRelative(6f); horizontalLineToRelative(2f); verticalLineTo(10f); horizontalLineToRelative(5.5f); close()
            }
        }
    }

    val Contacts: ImageVector by lazy {
        solidIcon("Contacts") {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(5f, 4f); horizontalLineToRelative(14f); verticalLineToRelative(16f); horizontalLineTo(5f); close()
                moveTo(12f, 7.5f); arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f); arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f); close()
                moveTo(8f, 16.5f); curveToRelative(0f, -2f, 2.7f, -3f, 4f, -3f); reflectiveCurveToRelative(4f, 1f, 4f, 3f); close()
            }
        }
    }

    val DeleteSweep: ImageVector by lazy {
        solidIcon("DeleteSweep") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15f, 16f); horizontalLineToRelative(4f); verticalLineToRelative(2f); horizontalLineToRelative(-4f); close()
                moveTo(15f, 8f); horizontalLineToRelative(7f); verticalLineToRelative(2f); horizontalLineToRelative(-7f); close()
                moveTo(15f, 12f); horizontalLineToRelative(6f); verticalLineToRelative(2f); horizontalLineToRelative(-6f); close()
                moveTo(3f, 18f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(6f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(8f); horizontalLineTo(3f); verticalLineToRelative(10f); close()
                moveTo(14f, 5f); horizontalLineToRelative(-3f); lineToRelative(-1f, -1f); horizontalLineTo(6f); lineTo(5f, 5f); horizontalLineTo(2f); verticalLineToRelative(2f); horizontalLineToRelative(12f); close()
            }
        }
    }
}
