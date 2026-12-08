package app.form.ui.kit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled Material-style ImageVectors (~30 icons) so UI never pulls in
 * the multi-MB `material-icons-extended` dependency on 2 GB RAM ZC-356.
 */
object FormIcons {
    private fun vec(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.strokePath(width: Float = 2f, d: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = d,
        )
    }

    private fun ImageVector.Builder.fillPath(d: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(fill = SolidColor(Color.Black), pathBuilder = d)
    }

    val Accessibility: ImageVector by lazy {
        vec("Accessibility") {
            fillPath {
                moveTo(12f, 2f); arcTo(2f, 2f, 0f, true, true, 12f, 6f); arcTo(2f, 2f, 0f, true, true, 12f, 2f); close()
            }
            strokePath(2.2f) {
                moveTo(5f, 8.5f); lineTo(19f, 8.5f)
                moveTo(12f, 8.5f); lineTo(12f, 14f)
                moveTo(12f, 14f); lineTo(9f, 21f)
                moveTo(12f, 14f); lineTo(15f, 21f)
            }
        }
    }

    val Barefoot: ImageVector by lazy {
        vec("Barefoot") {
            strokePath(2f) {
                // Sock silhouette (cuff top-right -> ankle shaft -> curved heel -> rounded toe bottom-left)
                moveTo(11.5f, 3.5f)
                lineTo(18.5f, 3.5f)
                lineTo(18.5f, 13.5f)
                quadTo(18.5f, 16.5f, 15.5f, 18.2f)
                lineTo(8.5f, 20.5f)
                curveTo(6.0f, 21.2f, 4.5f, 19.3f, 5.4f, 17.0f)
                curveTo(6.2f, 15.2f, 9.2f, 14.0f, 11.5f, 12.0f)
                close()
                // Ribbed cuff line
                moveTo(11.5f, 6.8f); lineTo(18.5f, 6.8f)
                // Prohibition slash
                moveTo(4f, 4f); lineTo(20f, 20f)
            }
        }
    }

    val TouchApp: ImageVector by lazy {
        vec("TouchApp") {
            strokePath(1.9f) {
                moveTo(7.2f, 8.2f)
                arcTo(4.2f, 4.2f, 0f, false, true, 14.8f, 8.2f)
                moveTo(9.5f, 15.2f)
                lineTo(9.5f, 6.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 12.5f, 6.5f)
                lineTo(12.5f, 11.5f)
                arcTo(1.35f, 1.35f, 0f, false, true, 15.2f, 11.5f)
                lineTo(15.2f, 12.5f)
                arcTo(1.3f, 1.3f, 0f, false, true, 17.8f, 12.5f)
                lineTo(17.8f, 13.6f)
                arcTo(1.2f, 1.2f, 0f, false, true, 20f, 14.6f)
                lineTo(20f, 16.5f)
                curveTo(20f, 19.6f, 17.6f, 21.5f, 14.2f, 21.5f)
                lineTo(11.8f, 21.5f)
                curveTo(9.6f, 21.5f, 8.2f, 20.5f, 7.2f, 19f)
                lineTo(4.6f, 15.2f)
                arcTo(1.45f, 1.45f, 0f, false, true, 7f, 13.5f)
                lineTo(9.5f, 15.6f)
            }
        }
    }

    val History: ImageVector by lazy {
        vec("History") {
            strokePath {
                moveTo(3f, 12f); arcTo(9f, 9f, 0f, true, true, 5.6f, 18.4f)
                moveTo(3f, 7f); lineTo(3f, 12f); lineTo(8f, 12f)
                moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
            }
        }
    }

    val Language: ImageVector by lazy {
        vec("Language") {
            strokePath {
                moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 12f, 21f); arcTo(9f, 9f, 0f, true, true, 12f, 3f); close()
                moveTo(3f, 12f); lineTo(21f, 12f)
                moveTo(12f, 3f); quadTo(16f, 12f, 12f, 21f)
                moveTo(12f, 3f); quadTo(8f, 12f, 12f, 21f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        vec("Warning") {
            strokePath {
                moveTo(12f, 3f); lineTo(21.5f, 20f); lineTo(2.5f, 20f); close()
                moveTo(12f, 9.5f); lineTo(12f, 14f)
                moveTo(12f, 17f); lineTo(12.01f, 17f)
            }
        }
    }

    /** Filled warning triangle with exclamation cutout (Material Symbols `warning` FILL=1). */
    val WarningFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "WarningFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
            ) {
                // Rounded triangle outer silhouette
                moveTo(10.8f, 3.6f)
                quadTo(12f, 1.8f, 13.2f, 3.6f)
                lineTo(22.0f, 18.8f)
                quadTo(23.0f, 20.6f, 21.0f, 20.6f)
                lineTo(3.0f, 20.6f)
                quadTo(1.0f, 20.6f, 2.0f, 18.8f)
                close()
                // Exclamation stem cutout
                moveTo(11.0f, 8.8f)
                lineTo(13.0f, 8.8f)
                lineTo(12.8f, 14.4f)
                lineTo(11.2f, 14.4f)
                close()
                // Exclamation dot cutout
                moveTo(12.0f, 16.0f)
                arcTo(1.2f, 1.2f, 0f, true, true, 12.0f, 18.4f)
                arcTo(1.2f, 1.2f, 0f, true, true, 12.0f, 16.0f)
                close()
            }
        }.build()
    }

    /** Shoe with diagonal prohibition slash (Material Symbols `do_not_step`). */
    val NoShoes: ImageVector by lazy {
        vec("NoShoes") {
            strokePath(1.9f) {
                // Diagonal slash
                moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
                // Upper shoe cuff & collar (top-right of slash)
                moveTo(10.0f, 6.6f)
                lineTo(12.4f, 4.4f)
                curveTo(13.0f, 3.8f, 13.9f, 4.0f, 14.3f, 4.7f)
                lineTo(15.4f, 6.9f)
                curveTo(16.1f, 8.2f, 17.5f, 9.2f, 19.3f, 9.7f)
                curveTo(20.6f, 10.1f, 21.2f, 11.2f, 21.0f, 12.6f)
                lineTo(20.8f, 13.8f)
                lineTo(17.8f, 13.8f)
                // Shoe tongue / laces accent
                moveTo(13.5f, 7.6f); lineTo(15.2f, 6.6f)
                moveTo(15.0f, 9.6f); lineTo(16.8f, 8.6f)
                // Shoe heel & flat sole (bottom-left of slash)
                moveTo(6.6f, 9.6f)
                lineTo(4.0f, 12.6f)
                curveTo(3.2f, 13.5f, 3.2f, 14.8f, 4.0f, 15.6f)
                lineTo(5.2f, 16.8f)
                lineTo(13.8f, 16.8f)
                // Sole line
                moveTo(3.6f, 19.4f); lineTo(16.4f, 19.4f)
            }
        }
    }

    /** Pair of bare footprints (Material Symbols `footprint`, left slightly higher than right). */
    val FootprintsPair: ImageVector by lazy {
        vec("FootprintsPair") {
            strokePath(1.75f) {
                // Left foot forefoot + heel
                moveTo(7.4f, 3.2f)
                curveTo(9.4f, 3.2f, 10.6f, 5.2f, 10.2f, 7.8f)
                curveTo(9.9f, 9.6f, 9.0f, 10.6f, 9.2f, 12.4f)
                curveTo(9.4f, 14.0f, 8.4f, 15.2f, 6.9f, 15.2f)
                curveTo(5.4f, 15.2f, 4.5f, 14.0f, 4.7f, 12.2f)
                curveTo(4.9f, 10.5f, 4.2f, 9.2f, 4.0f, 7.4f)
                curveTo(3.8f, 5.0f, 5.2f, 3.2f, 7.4f, 3.2f)
                close()
                // Left arch divider
                moveTo(4.7f, 11.4f); lineTo(9.1f, 11.4f)

                // Right foot forefoot + heel (offset lower-right)
                moveTo(16.6f, 8.6f)
                curveTo(18.8f, 8.6f, 20.2f, 10.4f, 20.0f, 12.8f)
                curveTo(19.8f, 14.6f, 19.1f, 15.9f, 19.3f, 17.6f)
                curveTo(19.5f, 19.4f, 18.6f, 20.6f, 17.1f, 20.6f)
                curveTo(15.6f, 20.6f, 14.6f, 19.4f, 14.8f, 17.8f)
                curveTo(15.0f, 16.0f, 14.1f, 15.0f, 13.8f, 13.2f)
                curveTo(13.4f, 10.6f, 14.6f, 8.6f, 16.6f, 8.6f)
                close()
                // Right arch divider
                moveTo(14.9f, 16.8f); lineTo(19.3f, 16.8f)
            }
        }
    }

    val Info: ImageVector by lazy {
        vec("Info") {
            strokePath {
                moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 12f, 21f); arcTo(9f, 9f, 0f, true, true, 12f, 3f); close()
                moveTo(12f, 8f); lineTo(12.01f, 8f)
                moveTo(12f, 11.5f); lineTo(12f, 16.5f)
            }
        }
    }

    val VolumeUp: ImageVector by lazy {
        vec("VolumeUp") {
            strokePath {
                moveTo(4f, 9f); lineTo(8f, 9f); lineTo(13f, 5f); lineTo(13f, 19f); lineTo(8f, 15f); lineTo(4f, 15f); close()
                moveTo(16.5f, 8.5f); quadTo(19f, 12f, 16.5f, 15.5f)
                moveTo(19f, 6f); quadTo(22.5f, 12f, 19f, 18f)
            }
        }
    }

    val Smartphone: ImageVector by lazy {
        vec("Smartphone") {
            strokePath {
                moveTo(7f, 2.5f); lineTo(17f, 2.5f); lineTo(17f, 21.5f); lineTo(7f, 21.5f); close()
                moveTo(11f, 18.5f); lineTo(13f, 18.5f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        vec("Backspace") {
            strokePath {
                moveTo(9f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(9f, 19f); lineTo(3f, 12f); close()
                moveTo(12f, 9f); lineTo(17f, 15f)
                moveTo(17f, 9f); lineTo(12f, 15f)
            }
        }
    }

    val ArrowForward: ImageVector by lazy {
        vec("ArrowForward") {
            strokePath {
                moveTo(5f, 12f); lineTo(19f, 12f)
                moveTo(13f, 6f); lineTo(19f, 12f); lineTo(13f, 18f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        vec("ArrowBack") {
            strokePath {
                moveTo(19f, 12f); lineTo(5f, 12f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        vec("ChevronDown") {
            strokePath(2.4f) {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    val Check: ImageVector by lazy {
        vec("Check") {
            strokePath(3.2f) {
                moveTo(4f, 12.5f); lineTo(9.5f, 18f); lineTo(20f, 6f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        vec("Edit") {
            strokePath {
                moveTo(4f, 20f); lineTo(8.5f, 19f); lineTo(19.5f, 8f); lineTo(16f, 4.5f); lineTo(5f, 15.5f); close()
            }
        }
    }

    val Minus: ImageVector by lazy {
        vec("Minus") {
            strokePath(2.4f) { moveTo(5f, 12f); lineTo(19f, 12f) }
        }
    }

    val Plus: ImageVector by lazy {
        vec("Plus") {
            strokePath(2.4f) { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
        }
    }

    val Female: ImageVector by lazy {
        vec("Female") {
            strokePath {
                moveTo(12f, 3f); arcTo(5f, 5f, 0f, true, true, 12f, 13f); arcTo(5f, 5f, 0f, true, true, 12f, 3f); close()
                moveTo(12f, 13f); lineTo(12f, 21f)
                moveTo(8.5f, 17.5f); lineTo(15.5f, 17.5f)
            }
        }
    }

    val Male: ImageVector by lazy {
        vec("Male") {
            strokePath {
                moveTo(10f, 8f); arcTo(5.5f, 5.5f, 0f, true, true, 10f, 19f); arcTo(5.5f, 5.5f, 0f, true, true, 10f, 8f); close()
                moveTo(14f, 10f); lineTo(20f, 4f)
                moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
            }
        }
    }

    val Scale: ImageVector by lazy {
        vec("Scale") {
            strokePath {
                moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
                moveTo(8f, 9f); quadTo(12f, 6.5f, 16f, 9f); lineTo(14.5f, 13f); lineTo(9.5f, 13f); close()
                moveTo(12f, 12.5f); lineTo(13.5f, 9.5f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        vec("Bolt") {
            strokePath {
                moveTo(13f, 2.5f); lineTo(5.5f, 13.5f); lineTo(11.5f, 13.5f); lineTo(10.5f, 21.5f); lineTo(18.5f, 10.5f); lineTo(12.5f, 10.5f); close()
            }
        }
    }

    val Insights: ImageVector by lazy {
        vec("Insights") {
            strokePath {
                moveTo(4f, 19f); lineTo(20f, 19f)
                moveTo(6f, 15f); lineTo(10f, 10.5f); lineTo(14f, 13.5f); lineTo(19f, 6.5f)
            }
        }
    }

    val Print: ImageVector by lazy {
        vec("Print") {
            strokePath {
                moveTo(6f, 9f); lineTo(6f, 4f); lineTo(18f, 4f); lineTo(18f, 9f)
                moveTo(4f, 9f); lineTo(20f, 9f); lineTo(20f, 16f); lineTo(4f, 16f); close()
                moveTo(7f, 14f); lineTo(17f, 14f); lineTo(17f, 20f); lineTo(7f, 20f); close()
            }
        }
    }

    val Receipt: ImageVector by lazy {
        vec("Receipt") {
            strokePath {
                moveTo(6f, 3f); lineTo(18f, 3f); lineTo(18f, 21f); lineTo(15f, 19f); lineTo(12f, 21f); lineTo(9f, 19f); lineTo(6f, 21f); close()
                moveTo(9f, 8f); lineTo(15f, 8f)
                moveTo(9f, 12f); lineTo(15f, 12f)
                moveTo(9f, 16f); lineTo(13f, 16f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        vec("Shield") {
            strokePath {
                moveTo(12f, 3f); lineTo(19f, 6f); lineTo(19f, 12f); quadTo(19f, 18f, 12f, 21f); quadTo(5f, 18f, 5f, 12f); lineTo(5f, 6f); close()
                moveTo(12f, 8.5f); lineTo(12f, 15.5f)
                moveTo(8.5f, 12f); lineTo(15.5f, 12f)
            }
        }
    }

    val Home: ImageVector by lazy {
        vec("Home") {
            strokePath {
                moveTo(3.5f, 11f); lineTo(12f, 3.5f); lineTo(20.5f, 11f)
                moveTo(6f, 9.5f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 9.5f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        vec("Lock") {
            strokePath {
                moveTo(8f, 11f); lineTo(8f, 7.5f); arcTo(4f, 4f, 0f, true, true, 16f, 7.5f); lineTo(16f, 11f)
                moveTo(5.5f, 11f); lineTo(18.5f, 11f); lineTo(18.5f, 20.5f); lineTo(5.5f, 20.5f); close()
            }
        }
    }

    val Admin: ImageVector by lazy {
        vec("Admin") {
            strokePath {
                moveTo(12f, 3f); lineTo(18.5f, 5.5f); lineTo(18.5f, 12f); quadTo(18.5f, 17f, 12f, 20.5f); quadTo(5.5f, 17f, 5.5f, 12f); lineTo(5.5f, 5.5f); close()
                moveTo(9.5f, 11.5f); lineTo(11.5f, 13.5f); lineTo(15f, 9.5f)
            }
        }
    }

    val Person: ImageVector by lazy {
        vec("Person") {
            strokePath {
                moveTo(12f, 4f); arcTo(3.5f, 3.5f, 0f, true, true, 12f, 11f); arcTo(3.5f, 3.5f, 0f, true, true, 12f, 4f); close()
                moveTo(5f, 20f); quadTo(5f, 14.5f, 12f, 14.5f); quadTo(19f, 14.5f, 19f, 20f)
            }
        }
    }

    val Timer: ImageVector by lazy {
        vec("Timer") {
            strokePath {
                moveTo(9.5f, 3f); lineTo(14.5f, 3f)
                moveTo(12f, 5f); arcTo(7.5f, 7.5f, 0f, true, true, 12f, 20f); arcTo(7.5f, 7.5f, 0f, true, true, 12f, 5f); close()
                moveTo(12f, 9f); lineTo(12f, 13f); lineTo(15f, 15f)
            }
        }
    }

    val TrendUp: ImageVector by lazy {
        vec("TrendUp") {
            strokePath {
                moveTo(4f, 17f); lineTo(10f, 11f); lineTo(14f, 14.5f); lineTo(20f, 7.5f)
                moveTo(15f, 7.5f); lineTo(20f, 7.5f); lineTo(20f, 12.5f)
            }
        }
    }

    val TrendDown: ImageVector by lazy {
        vec("TrendDown") {
            strokePath {
                moveTo(4f, 7f); lineTo(10f, 13f); lineTo(14f, 9.5f); lineTo(20f, 16.5f)
                moveTo(15f, 16.5f); lineTo(20f, 16.5f); lineTo(20f, 11.5f)
            }
        }
    }

    val Cloud: ImageVector by lazy {
        vec("Cloud") {
            strokePath {
                moveTo(7f, 18.5f); lineTo(17.5f, 18.5f); arcTo(4f, 4f, 0f, false, false, 18f, 10.6f); arcTo(5.5f, 5.5f, 0f, false, false, 7.5f, 9.5f); arcTo(4f, 4f, 0f, false, false, 7f, 18.5f); close()
            }
        }
    }

    val Database: ImageVector by lazy {
        vec("Database") {
            strokePath {
                moveTo(12f, 4f); arcTo(7f, 2.5f, 0f, true, true, 12f, 9f); arcTo(7f, 2.5f, 0f, true, true, 12f, 4f); close()
                moveTo(5f, 6.5f); lineTo(5f, 17.5f); arcTo(7f, 2.5f, 0f, false, false, 19f, 17.5f); lineTo(19f, 6.5f)
                moveTo(5f, 12f); arcTo(7f, 2.5f, 0f, false, false, 19f, 12f)
            }
        }
    }

    val Delete: ImageVector by lazy {
        vec("Delete") {
            strokePath {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9.5f, 4f); lineTo(14.5f, 4f); lineTo(15f, 7f); lineTo(9f, 7f); close()
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
            }
        }
    }

    val Usb: ImageVector by lazy {
        vec("Usb") {
            strokePath {
                moveTo(12f, 3f); lineTo(12f, 18f)
                moveTo(9.5f, 5.5f); lineTo(12f, 3f); lineTo(14.5f, 5.5f)
                moveTo(12f, 14f); lineTo(7.5f, 11f); lineTo(7.5f, 8.5f)
                moveTo(12f, 12.5f); lineTo(16.5f, 9.5f); lineTo(16.5f, 8f)
                moveTo(12f, 18f); arcTo(2f, 2f, 0f, true, true, 12f, 22f); arcTo(2f, 2f, 0f, true, true, 12f, 18f); close()
            }
        }
    }

    val Device: ImageVector by lazy {
        vec("Device") {
            strokePath {
                moveTo(6f, 6f); lineTo(18f, 6f); lineTo(18f, 18f); lineTo(6f, 18f); close()
                moveTo(9.5f, 9.5f); lineTo(14.5f, 9.5f); lineTo(14.5f, 14.5f); lineTo(9.5f, 14.5f); close()
                moveTo(9f, 3f); lineTo(9f, 6f); moveTo(15f, 3f); lineTo(15f, 6f)
                moveTo(9f, 18f); lineTo(9f, 21f); moveTo(15f, 18f); lineTo(15f, 21f)
            }
        }
    }

    val Reset: ImageVector by lazy {
        vec("Reset") {
            strokePath {
                moveTo(4f, 12f); arcTo(8f, 8f, 0f, true, true, 7f, 18.2f)
                moveTo(4f, 6.5f); lineTo(4f, 12f); lineTo(9.5f, 12f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        vec("Tune") {
            strokePath {
                moveTo(4f, 7f); lineTo(12f, 7f); moveTo(16f, 7f); lineTo(20f, 7f); moveTo(14f, 5f); lineTo(14f, 9f)
                moveTo(4f, 17f); lineTo(8f, 17f); moveTo(12f, 17f); lineTo(20f, 17f); moveTo(10f, 15f); lineTo(10f, 19f)
            }
        }
    }

    val ExitDoor: ImageVector by lazy {
        vec("ExitDoor") {
            strokePath(2.2f) {
                // Door frame on left
                moveTo(13f, 4f); lineTo(6f, 4f); lineTo(6f, 20f); lineTo(13f, 20f)
                // Exit arrow pointing right out of the door
                moveTo(11f, 12f); lineTo(20.5f, 12f)
                moveTo(16.5f, 8f); lineTo(20.5f, 12f); lineTo(16.5f, 16f)
            }
        }
    }

    val Hand: ImageVector by lazy {
        vec("Hand") {
            strokePath(1.9f) {
                // Raised open palm (front_hand style) for BIA handle grip cues
                moveTo(8f, 12f); lineTo(8f, 5.8f); arcTo(1.2f, 1.2f, 0f, false, true, 10.4f, 5.8f); lineTo(10.4f, 11f)
                moveTo(10.4f, 10.8f); lineTo(10.4f, 4.5f); arcTo(1.25f, 1.25f, 0f, false, true, 12.9f, 4.5f); lineTo(12.9f, 11f)
                moveTo(12.9f, 11f); lineTo(12.9f, 5.5f); arcTo(1.2f, 1.2f, 0f, false, true, 15.3f, 5.5f); lineTo(15.3f, 11.5f)
                moveTo(15.3f, 11.5f); lineTo(15.3f, 7.6f); arcTo(1.15f, 1.15f, 0f, false, true, 17.6f, 7.6f); lineTo(17.6f, 14.5f)
                curveTo(17.6f, 18.6f, 15.1f, 21f, 11.8f, 21f)
                curveTo(9.1f, 21f, 7.2f, 19.6f, 5.9f, 17.2f)
                lineTo(4.3f, 14.2f)
                arcTo(1.3f, 1.3f, 0f, false, true, 6.5f, 12.8f)
                lineTo(8f, 14.6f)
            }
        }
    }

    val Footprint: ImageVector by lazy {
        vec("Footprint") {
            strokePath(1.9f) {
                // Clean bare-foot sole + heel outline for footplate contact rows
                moveTo(12.2f, 7.2f)
                curveTo(15.3f, 7.2f, 16.7f, 9.8f, 16.0f, 12.8f)
                curveTo(15.4f, 15.2f, 14.2f, 16.2f, 14.5f, 18.3f)
                curveTo(14.7f, 19.9f, 13.6f, 21f, 11.9f, 21f)
                curveTo(10.2f, 21f, 9.1f, 19.8f, 9.3f, 18.1f)
                curveTo(9.5f, 16.2f, 8.7f, 14.6f, 8.4f, 12.5f)
                curveTo(8.0f, 9.5f, 9.4f, 7.2f, 12.2f, 7.2f)
                close()
            }
            fillPath {
                // 3 stylized toe dots above the forefoot
                moveTo(9.8f, 3.6f); arcTo(1.1f, 1.1f, 0f, true, true, 9.8f, 5.8f); arcTo(1.1f, 1.1f, 0f, true, true, 9.8f, 3.6f); close()
                moveTo(12.6f, 3.0f); arcTo(1.15f, 1.15f, 0f, true, true, 12.6f, 5.3f); arcTo(1.15f, 1.15f, 0f, true, true, 12.6f, 3.0f); close()
                moveTo(15.3f, 4.0f); arcTo(1.0f, 1.0f, 0f, true, true, 15.3f, 6.0f); arcTo(1.0f, 1.0f, 0f, true, true, 15.3f, 4.0f); close()
            }
        }
    }
}
