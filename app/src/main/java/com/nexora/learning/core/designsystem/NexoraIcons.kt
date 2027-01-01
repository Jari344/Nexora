package com.nexora.learning.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom minimal geometric icon set for NEXORA.
 * Built directly with ImageVector to maintain consistent 1.75dp stroke geometry
 * and avoid pulling in the multi-megabyte material-icons-extended artifact.
 */
object NexoraIcons {

    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.75f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    private fun filledIcon(
        name: String,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathBuilder = block,
        )
    }.build()

    // --- Navigation ---
    val Home: ImageVector by lazy {
        strokeIcon("Home") {
            moveTo(3.5f, 10.5f); lineTo(12f, 3.5f); lineTo(20.5f, 10.5f)
            moveTo(5.5f, 9.5f); lineTo(5.5f, 20f); lineTo(10f, 20f); lineTo(10f, 14.5f)
            lineTo(14f, 14.5f); lineTo(14f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.5f)
        }
    }

    val Explore: ImageVector by lazy {
        strokeIcon("Explore") {
            moveTo(12f, 3f)
            curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
            curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
            curveTo(7.03f, 21f, 3f, 16.97f, 3f, 12f)
            curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f); close()
            moveTo(15.6f, 8.4f); lineTo(13.8f, 13.8f); lineTo(8.4f, 15.6f); lineTo(10.2f, 10.2f); close()
        }
    }

    val Practice: ImageVector by lazy {
        strokeIcon("Practice") {
            moveTo(9f, 4f); lineTo(15f, 4f)
            moveTo(10f, 4f); lineTo(10f, 9.5f); lineTo(5.2f, 17.8f)
            curveTo(4.6f, 18.8f, 5.3f, 20f, 6.5f, 20f)
            lineTo(17.5f, 20f)
            curveTo(18.7f, 20f, 19.4f, 18.8f, 18.8f, 17.8f)
            lineTo(14f, 9.5f); lineTo(14f, 4f)
            moveTo(7.5f, 14.5f); lineTo(16.5f, 14.5f)
        }
    }

    val Career: ImageVector by lazy {
        strokeIcon("Career") {
            moveTo(4f, 19f); lineTo(9f, 14f); lineTo(13f, 16.5f); lineTo(20f, 7.5f)
            moveTo(15.5f, 7.5f); lineTo(20f, 7.5f); lineTo(20f, 12f)
            moveTo(4f, 20f); lineTo(20f, 20f)
        }
    }

    val Profile: ImageVector by lazy {
        strokeIcon("Profile") {
            moveTo(12f, 11.5f)
            curveTo(14.07f, 11.5f, 15.75f, 9.82f, 15.75f, 7.75f)
            curveTo(15.75f, 5.68f, 14.07f, 4f, 12f, 4f)
            curveTo(9.93f, 4f, 8.25f, 5.68f, 8.25f, 7.75f)
            curveTo(8.25f, 9.82f, 9.93f, 11.5f, 12f, 11.5f); close()
            moveTo(5f, 20f)
            curveTo(5f, 16.4f, 8.1f, 14.2f, 12f, 14.2f)
            curveTo(15.9f, 14.2f, 19f, 16.4f, 19f, 20f)
        }
    }

    // --- Common actions ---
    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            moveTo(11f, 4.5f)
            curveTo(14.59f, 4.5f, 17.5f, 7.41f, 17.5f, 11f)
            curveTo(17.5f, 14.59f, 14.59f, 17.5f, 11f, 17.5f)
            curveTo(7.41f, 17.5f, 4.5f, 14.59f, 4.5f, 11f)
            curveTo(4.5f, 7.41f, 7.41f, 4.5f, 11f, 4.5f); close()
            moveTo(15.8f, 15.8f); lineTo(20f, 20f)
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
        }
    }

    val ArrowRight: ImageVector by lazy {
        strokeIcon("ArrowRight") {
            moveTo(5f, 12f); lineTo(19f, 12f)
            moveTo(13f, 6f); lineTo(19f, 12f); lineTo(13f, 18f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            moveTo(9f, 5.5f); lineTo(15.5f, 12f); lineTo(9f, 18.5f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
        }
    }

    val ChevronUp: ImageVector by lazy {
        strokeIcon("ChevronUp") {
            moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle") {
            moveTo(12f, 3f)
            curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
            curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
            curveTo(7.03f, 21f, 3f, 16.97f, 3f, 12f)
            curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f); close()
            moveTo(8.3f, 12.2f); lineTo(10.8f, 14.7f); lineTo(15.8f, 9.5f)
        }
    }

    val Bookmark: ImageVector by lazy {
        strokeIcon("Bookmark") {
            moveTo(6.5f, 4f); lineTo(17.5f, 4f); lineTo(17.5f, 20f)
            lineTo(12f, 16f); lineTo(6.5f, 20f); close()
        }
    }

    val BookmarkFilled: ImageVector by lazy {
        filledIcon("BookmarkFilled") {
            moveTo(6.5f, 4f); lineTo(17.5f, 4f); lineTo(17.5f, 20f)
            lineTo(12f, 16f); lineTo(6.5f, 20f); close()
        }
    }

    val Note: ImageVector by lazy {
        strokeIcon("Note") {
            moveTo(5.5f, 4f); lineTo(15.5f, 4f); lineTo(19f, 7.5f); lineTo(19f, 20f); lineTo(5.5f, 20f); close()
            moveTo(9f, 10f); lineTo(15.5f, 10f)
            moveTo(9f, 14f); lineTo(15.5f, 14f)
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            moveTo(4f, 20f); lineTo(8f, 19.2f); lineTo(19f, 8.2f); lineTo(15.8f, 5f); lineTo(4.8f, 16f); close()
            moveTo(13.5f, 7.3f); lineTo(16.7f, 10.5f)
        }
    }

    val Delete: ImageVector by lazy {
        strokeIcon("Delete") {
            moveTo(5f, 7f); lineTo(19f, 7f)
            moveTo(9.5f, 7f); lineTo(9.5f, 4.5f); lineTo(14.5f, 4.5f); lineTo(14.5f, 7f)
            moveTo(7f, 7f); lineTo(8f, 20f); lineTo(16f, 20f); lineTo(17f, 7f)
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("Play") {
            moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(14.3f, 5f, 16.3f, 6.1f, 17.6f, 7.8f)
            moveTo(18f, 4f); lineTo(18f, 8f); lineTo(14f, 8f)
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            moveTo(12f, 9f)
            curveTo(13.66f, 9f, 15f, 10.34f, 15f, 12f)
            curveTo(15f, 13.66f, 13.66f, 15f, 12f, 15f)
            curveTo(10.34f, 15f, 9f, 13.66f, 9f, 12f)
            curveTo(9f, 10.34f, 10.34f, 9f, 12f, 9f); close()
            moveTo(12f, 3.5f); lineTo(12f, 6f)
            moveTo(12f, 18f); lineTo(12f, 20.5f)
            moveTo(3.5f, 12f); lineTo(6f, 12f)
            moveTo(18f, 12f); lineTo(20.5f, 12f)
            moveTo(6f, 6f); lineTo(7.8f, 7.8f)
            moveTo(16.2f, 16.2f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(16.2f, 7.8f)
            moveTo(7.8f, 16.2f); lineTo(6f, 18f)
        }
    }

    val Spark: ImageVector by lazy {
        strokeIcon("Spark") {
            moveTo(12f, 3.5f); lineTo(14.1f, 9.9f); lineTo(20.5f, 12f); lineTo(14.1f, 14.1f)
            lineTo(12f, 20.5f); lineTo(9.9f, 14.1f); lineTo(3.5f, 12f); lineTo(9.9f, 9.9f); close()
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("Send") {
            moveTo(20f, 4f); lineTo(10.5f, 13.5f)
            moveTo(20f, 4f); lineTo(14f, 20f); lineTo(10.5f, 13.5f); lineTo(4f, 10f); close()
        }
    }

    val Lightbulb: ImageVector by lazy {
        strokeIcon("Lightbulb") {
            moveTo(9f, 17f); lineTo(15f, 17f)
            moveTo(9.8f, 20f); lineTo(14.2f, 20f)
            moveTo(9f, 14.2f)
            curveTo(7.1f, 13f, 6f, 11.1f, 6f, 9f)
            curveTo(6f, 5.7f, 8.7f, 3f, 12f, 3f)
            curveTo(15.3f, 3f, 18f, 5.7f, 18f, 9f)
            curveTo(18f, 11.1f, 16.9f, 13f, 15f, 14.2f)
            lineTo(14.5f, 17f); lineTo(9.5f, 17f); close()
        }
    }

    val Flame: ImageVector by lazy {
        strokeIcon("Flame") {
            moveTo(12f, 3f)
            curveTo(14.5f, 6.2f, 18f, 8.6f, 18f, 13.2f)
            curveTo(18f, 16.8f, 15.3f, 20f, 12f, 20f)
            curveTo(8.7f, 20f, 6f, 16.8f, 6f, 13.2f)
            curveTo(6f, 10.6f, 7.6f, 8.5f, 9.2f, 7f)
            curveTo(9.3f, 8.9f, 10.5f, 9.8f, 11.2f, 9.8f)
            curveTo(11f, 7.5f, 11.6f, 4.9f, 12f, 3f); close()
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("Clock") {
            moveTo(12f, 3.5f)
            curveTo(16.69f, 3.5f, 20.5f, 7.31f, 20.5f, 12f)
            curveTo(20.5f, 16.69f, 16.69f, 20.5f, 12f, 20.5f)
            curveTo(7.31f, 20.5f, 3.5f, 16.69f, 3.5f, 12f)
            curveTo(3.5f, 7.31f, 7.31f, 3.5f, 12f, 3.5f); close()
            moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15.2f, 14f)
        }
    }

    val Trophy: ImageVector by lazy {
        strokeIcon("Trophy") {
            moveTo(7.5f, 4.5f); lineTo(16.5f, 4.5f); lineTo(16f, 11f)
            curveTo(16f, 13.3f, 14.2f, 15f, 12f, 15f)
            curveTo(9.8f, 15f, 8f, 13.3f, 8f, 11f); close()
            moveTo(12f, 15f); lineTo(12f, 19f)
            moveTo(8.5f, 19.5f); lineTo(15.5f, 19.5f)
            moveTo(7.5f, 6.5f); lineTo(4.5f, 6.5f)
            curveTo(4.5f, 9.5f, 5.8f, 10.8f, 7.8f, 11f)
            moveTo(16.5f, 6.5f); lineTo(19.5f, 6.5f)
            curveTo(19.5f, 9.5f, 18.2f, 10.8f, 16.2f, 11f)
        }
    }

    val Target: ImageVector by lazy {
        strokeIcon("Target") {
            moveTo(12f, 3.5f)
            curveTo(16.69f, 3.5f, 20.5f, 7.31f, 20.5f, 12f)
            curveTo(20.5f, 16.69f, 16.69f, 20.5f, 12f, 20.5f)
            curveTo(7.31f, 20.5f, 3.5f, 16.69f, 3.5f, 12f)
            curveTo(3.5f, 7.31f, 7.31f, 3.5f, 12f, 3.5f); close()
            moveTo(12f, 8f)
            curveTo(14.21f, 8f, 16f, 9.79f, 16f, 12f)
            curveTo(16f, 14.21f, 14.21f, 16f, 12f, 16f)
            curveTo(9.79f, 16f, 8f, 14.21f, 8f, 12f)
            curveTo(8f, 9.79f, 9.79f, 8f, 12f, 8f); close()
        }
    }

    val Code: ImageVector by lazy {
        strokeIcon("Code") {
            moveTo(8.5f, 7.5f); lineTo(3.5f, 12f); lineTo(8.5f, 16.5f)
            moveTo(15.5f, 7.5f); lineTo(20.5f, 12f); lineTo(15.5f, 16.5f)
            moveTo(13.5f, 5f); lineTo(10.5f, 19f)
        }
    }

    val BookOpen: ImageVector by lazy {
        strokeIcon("BookOpen") {
            moveTo(3.5f, 5.5f); lineTo(9.5f, 5.5f)
            curveTo(10.9f, 5.5f, 12f, 6.6f, 12f, 8f)
            lineTo(12f, 19f); curveTo(11.1f, 18.2f, 10.2f, 18f, 9f, 18f)
            lineTo(3.5f, 18f); close()
            moveTo(20.5f, 5.5f); lineTo(14.5f, 5.5f)
            curveTo(13.1f, 5.5f, 12f, 6.6f, 12f, 8f)
            lineTo(12f, 19f); curveTo(12.9f, 18.2f, 13.8f, 18f, 15f, 18f)
            lineTo(20.5f, 18f); close()
        }
    }

    val Cards: ImageVector by lazy {
        strokeIcon("Cards") {
            moveTo(4f, 8f); lineTo(16f, 8f); lineTo(16f, 19f); lineTo(4f, 19f); close()
            moveTo(8f, 8f); lineTo(8f, 5f); lineTo(20f, 5f); lineTo(20f, 15.5f); lineTo(16f, 15.5f)
        }
    }

    val Layers: ImageVector by lazy {
        strokeIcon("Layers") {
            moveTo(12f, 3.5f); lineTo(20.5f, 8f); lineTo(12f, 12.5f); lineTo(3.5f, 8f); close()
            moveTo(3.5f, 12.5f); lineTo(12f, 17f); lineTo(20.5f, 12.5f)
            moveTo(3.5f, 16.5f); lineTo(12f, 20.5f); lineTo(20.5f, 16.5f)
        }
    }

    val Cpu: ImageVector by lazy {
        strokeIcon("Cpu") {
            moveTo(7f, 7f); lineTo(17f, 7f); lineTo(17f, 17f); lineTo(7f, 17f); close()
            moveTo(10f, 10f); lineTo(14f, 10f); lineTo(14f, 14f); lineTo(10f, 14f); close()
            moveTo(10f, 4f); lineTo(10f, 7f); moveTo(14f, 4f); lineTo(14f, 7f)
            moveTo(10f, 17f); lineTo(10f, 20f); moveTo(14f, 17f); lineTo(14f, 20f)
            moveTo(4f, 10f); lineTo(7f, 10f); moveTo(4f, 14f); lineTo(7f, 14f)
            moveTo(17f, 10f); lineTo(20f, 10f); moveTo(17f, 14f); lineTo(20f, 14f)
        }
    }

    val Atom: ImageVector by lazy {
        strokeIcon("Atom") {
            moveTo(12f, 11.2f)
            curveTo(12.44f, 11.2f, 12.8f, 11.56f, 12.8f, 12f)
            curveTo(12.8f, 12.44f, 12.44f, 12.8f, 12f, 12.8f)
            curveTo(11.56f, 12.8f, 11.2f, 12.44f, 11.2f, 12f)
            curveTo(11.2f, 11.56f, 11.56f, 11.2f, 12f, 11.2f); close()
            moveTo(4f, 12f)
            curveTo(4f, 9.2f, 7.6f, 7.5f, 12f, 7.5f)
            curveTo(16.4f, 7.5f, 20f, 9.2f, 20f, 12f)
            curveTo(20f, 14.8f, 16.4f, 16.5f, 12f, 16.5f)
            curveTo(7.6f, 16.5f, 4f, 14.8f, 4f, 12f); close()
            moveTo(7.8f, 5.2f)
            curveTo(10f, 3.8f, 13.7f, 6.2f, 16f, 10f)
            curveTo(18.2f, 13.8f, 18.4f, 17.6f, 16.2f, 18.8f)
            curveTo(14f, 20.1f, 10.3f, 17.8f, 8f, 14f)
            curveTo(5.8f, 10.2f, 5.6f, 6.4f, 7.8f, 5.2f); close()
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            moveTo(12f, 3.5f); lineTo(19f, 6.2f); lineTo(19f, 11.6f)
            curveTo(19f, 16f, 15.8f, 19.2f, 12f, 20.8f)
            curveTo(8.2f, 19.2f, 5f, 16f, 5f, 11.6f); lineTo(5f, 6.2f); close()
        }
    }

    val Scale: ImageVector by lazy {
        strokeIcon("Scale") {
            moveTo(12f, 4f); lineTo(12f, 20f)
            moveTo(8f, 20f); lineTo(16f, 20f)
            moveTo(5f, 7f); lineTo(19f, 7f)
            moveTo(6.5f, 7f); lineTo(4f, 13f); lineTo(9f, 13f); close()
            moveTo(17.5f, 7f); lineTo(15f, 13f); lineTo(20f, 13f); close()
        }
    }

    val Briefcase: ImageVector by lazy {
        strokeIcon("Briefcase") {
            moveTo(4f, 8f); lineTo(20f, 8f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(9f, 8f); lineTo(9f, 5.5f); lineTo(15f, 5.5f); lineTo(15f, 8f)
            moveTo(4f, 13f); lineTo(20f, 13f)
        }
    }

    val Calculator: ImageVector by lazy {
        strokeIcon("Calculator") {
            moveTo(6f, 3.5f); lineTo(18f, 3.5f); lineTo(18f, 20.5f); lineTo(6f, 20.5f); close()
            moveTo(8.5f, 6.5f); lineTo(15.5f, 6.5f); lineTo(15.5f, 9.5f); lineTo(8.5f, 9.5f); close()
            moveTo(9f, 13f); lineTo(9.5f, 13f); moveTo(12f, 13f); lineTo(12.5f, 13f); moveTo(15f, 13f); lineTo(15.5f, 13f)
            moveTo(9f, 16.5f); lineTo(9.5f, 16.5f); moveTo(12f, 16.5f); lineTo(12.5f, 16.5f); moveTo(15f, 16.5f); lineTo(15.5f, 16.5f)
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            moveTo(18f, 16f); lineTo(6f, 16f)
            lineTo(7.5f, 14f); lineTo(7.5f, 9.5f)
            curveTo(7.5f, 7f, 9.5f, 5f, 12f, 5f)
            curveTo(14.5f, 5f, 16.5f, 7f, 16.5f, 9.5f)
            lineTo(16.5f, 14f); close()
            moveTo(10f, 18.8f); curveTo(10.6f, 19.6f, 11.3f, 20f, 12f, 20f)
            curveTo(12.7f, 20f, 13.4f, 19.6f, 14f, 18.8f)
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("Moon") {
            moveTo(19f, 14.5f)
            curveTo(17.8f, 15.1f, 16.5f, 15.4f, 15.1f, 15.4f)
            curveTo(11f, 15.4f, 7.6f, 12f, 7.6f, 7.9f)
            curveTo(7.6f, 6.5f, 8f, 5.2f, 8.6f, 4f)
            curveTo(5.6f, 5.3f, 3.6f, 8.4f, 3.6f, 12f)
            curveTo(3.6f, 16.7f, 7.4f, 20.5f, 12.1f, 20.5f)
            curveTo(15.6f, 20.5f, 18.6f, 18.1f, 19.8f, 14.9f); close()
        }
    }

    val Sun: ImageVector by lazy {
        strokeIcon("Sun") {
            moveTo(12f, 8.2f)
            curveTo(14.1f, 8.2f, 15.8f, 9.9f, 15.8f, 12f)
            curveTo(15.8f, 14.1f, 14.1f, 15.8f, 12f, 15.8f)
            curveTo(9.9f, 15.8f, 8.2f, 14.1f, 8.2f, 12f)
            curveTo(8.2f, 9.9f, 9.9f, 8.2f, 12f, 8.2f); close()
            moveTo(12f, 3f); lineTo(12f, 5.2f)
            moveTo(12f, 18.8f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(5.2f, 12f)
            moveTo(18.8f, 12f); lineTo(21f, 12f)
            moveTo(5.6f, 5.6f); lineTo(7.2f, 7.2f)
            moveTo(16.8f, 16.8f); lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f); lineTo(16.8f, 7.2f)
            moveTo(7.2f, 16.8f); lineTo(5.6f, 18.4f)
        }
    }

    val Chart: ImageVector by lazy {
        strokeIcon("Chart") {
            moveTo(4f, 20f); lineTo(20f, 20f)
            moveTo(6.5f, 17f); lineTo(6.5f, 12.5f)
            moveTo(12f, 17f); lineTo(12f, 7.5f)
            moveTo(17.5f, 17f); lineTo(17.5f, 10f)
        }
    }

    val WifiOff: ImageVector by lazy {
        strokeIcon("WifiOff") {
            moveTo(4f, 4f); lineTo(20f, 20f)
            moveTo(12f, 18.5f); lineTo(12.2f, 18.5f)
            moveTo(8.5f, 14.5f); curveTo(10.4f, 12.8f, 13.1f, 12.6f, 15.1f, 14f)
            moveTo(5f, 11f); curveTo(6.4f, 9.8f, 8f, 9f, 9.8f, 8.7f)
            moveTo(14.5f, 8.8f); curveTo(16.2f, 9.2f, 17.7f, 10f, 19f, 11f)
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close()
            moveTo(8.5f, 11f); lineTo(8.5f, 7.5f)
            curveTo(8.5f, 5.57f, 10.07f, 4f, 12f, 4f)
            curveTo(13.93f, 4f, 15.5f, 5.57f, 15.5f, 7.5f); lineTo(15.5f, 11f)
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info") {
            moveTo(12f, 3.5f)
            curveTo(16.69f, 3.5f, 20.5f, 7.31f, 20.5f, 12f)
            curveTo(20.5f, 16.69f, 16.69f, 20.5f, 12f, 20.5f)
            curveTo(7.31f, 20.5f, 3.5f, 16.69f, 3.5f, 12f)
            curveTo(3.5f, 7.31f, 7.31f, 3.5f, 12f, 3.5f); close()
            moveTo(12f, 11f); lineTo(12f, 16f)
            moveTo(12f, 8f); lineTo(12.05f, 8f)
        }
    }

    val Warning: ImageVector by lazy {
        strokeIcon("Warning") {
            moveTo(12f, 4f); lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
            moveTo(12f, 10f); lineTo(12f, 14f)
            moveTo(12f, 16.5f); lineTo(12.05f, 16.5f)
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("Globe") {
            moveTo(12f, 3.5f)
            curveTo(16.69f, 3.5f, 20.5f, 7.31f, 20.5f, 12f)
            curveTo(20.5f, 16.69f, 16.69f, 20.5f, 12f, 20.5f)
            curveTo(7.31f, 20.5f, 3.5f, 16.69f, 3.5f, 12f)
            curveTo(3.5f, 7.31f, 7.31f, 3.5f, 12f, 3.5f); close()
            moveTo(3.5f, 12f); lineTo(20.5f, 12f)
            moveTo(12f, 3.5f)
            curveTo(14.5f, 6.2f, 15.6f, 9f, 15.6f, 12f)
            curveTo(15.6f, 15f, 14.5f, 17.8f, 12f, 20.5f)
            curveTo(9.5f, 17.8f, 8.4f, 15f, 8.4f, 12f)
            curveTo(8.4f, 9f, 9.5f, 6.2f, 12f, 3.5f)
        }
    }

    val Filter: ImageVector by lazy {
        strokeIcon("Filter") {
            moveTo(4f, 6f); lineTo(20f, 6f)
            moveTo(7f, 12f); lineTo(17f, 12f)
            moveTo(10f, 18f); lineTo(14f, 18f)
        }
    }

    val Mic: ImageVector by lazy {
        strokeIcon("Mic") {
            moveTo(12f, 3.5f)
            curveTo(13.66f, 3.5f, 15f, 4.84f, 15f, 6.5f)
            lineTo(15f, 11.5f)
            curveTo(15f, 13.16f, 13.66f, 14.5f, 12f, 14.5f)
            curveTo(10.34f, 14.5f, 9f, 13.16f, 9f, 11.5f)
            lineTo(9f, 6.5f)
            curveTo(9f, 4.84f, 10.34f, 3.5f, 12f, 3.5f); close()
            moveTo(5.5f, 11.5f)
            curveTo(5.5f, 15.09f, 8.41f, 18f, 12f, 18f)
            curveTo(15.59f, 18f, 18.5f, 15.09f, 18.5f, 11.5f)
            moveTo(12f, 18f); lineTo(12f, 21f)
            moveTo(9f, 21f); lineTo(15f, 21f)
        }
    }

    val Volume: ImageVector by lazy {
        strokeIcon("Volume") {
            moveTo(4f, 9.5f); lineTo(8.2f, 9.5f); lineTo(13f, 5.5f); lineTo(13f, 18.5f); lineTo(8.2f, 14.5f); lineTo(4f, 14.5f); close()
            moveTo(16.2f, 9f); curveTo(17.4f, 10.6f, 17.4f, 13.4f, 16.2f, 15f)
            moveTo(18.8f, 6.8f); curveTo(21.1f, 9.6f, 21.1f, 14.4f, 18.8f, 17.2f)
        }
    }

    val Pause: ImageVector by lazy {
        strokeIcon("Pause") {
            moveTo(8f, 5f); lineTo(8f, 19f)
            moveTo(16f, 5f); lineTo(16f, 19f)
        }
    }

    val Stop: ImageVector by lazy {
        filledIcon("Stop") {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 17.5f); lineTo(6.5f, 17.5f); close()
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            moveTo(9f, 9f); lineTo(19f, 9f); lineTo(19f, 20f); lineTo(9f, 20f); close()
            moveTo(5f, 15f); lineTo(5f, 4f); lineTo(15f, 4f)
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            moveTo(4f, 12f)
            curveTo(4f, 16.42f, 7.58f, 20f, 12f, 20f)
            curveTo(16.42f, 20f, 20f, 16.42f, 20f, 12f)
            curveTo(20f, 7.58f, 16.42f, 4f, 12f, 4f)
            curveTo(9.1f, 4f, 6.6f, 5.5f, 5.2f, 7.8f)
            moveTo(4f, 4.5f); lineTo(4.8f, 8.2f); lineTo(8.5f, 7.4f)
            moveTo(12f, 8f); lineTo(12f, 12.2f); lineTo(15f, 14f)
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            moveTo(12f, 4f); lineTo(12f, 15f)
            moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
            moveTo(4.5f, 19.5f); lineTo(19.5f, 19.5f)
        }
    }

    val Folder: ImageVector by lazy {
        strokeIcon("Folder") {
            moveTo(3.5f, 6.5f); lineTo(9.5f, 6.5f); lineTo(11.5f, 8.8f); lineTo(20.5f, 8.8f)
            lineTo(20.5f, 18.5f); lineTo(3.5f, 18.5f); close()
        }
    }

    val Document: ImageVector by lazy {
        strokeIcon("Document") {
            moveTo(6f, 3.5f); lineTo(15f, 3.5f); lineTo(18.5f, 7f); lineTo(18.5f, 20.5f); lineTo(6f, 20.5f); close()
            moveTo(14.5f, 3.5f); lineTo(14.5f, 7.5f); lineTo(18.5f, 7.5f)
            moveTo(9f, 12f); lineTo(15.5f, 12f); moveTo(9f, 15.5f); lineTo(14f, 15.5f)
        }
    }

    val Users: ImageVector by lazy {
        strokeIcon("Users") {
            moveTo(9f, 11f)
            curveTo(10.9f, 11f, 12.5f, 9.4f, 12.5f, 7.5f)
            curveTo(12.5f, 5.6f, 10.9f, 4f, 9f, 4f)
            curveTo(7.1f, 4f, 5.5f, 5.6f, 5.5f, 7.5f)
            curveTo(5.5f, 9.4f, 7.1f, 11f, 9f, 11f); close()
            moveTo(3.5f, 19.5f); curveTo(3.5f, 16.2f, 5.9f, 14f, 9f, 14f); curveTo(12.1f, 14f, 14.5f, 16.2f, 14.5f, 19.5f)
            moveTo(16f, 5.5f); curveTo(17.5f, 5.8f, 18.6f, 7f, 18.6f, 8.4f); curveTo(18.6f, 9.8f, 17.5f, 11f, 16f, 11.2f)
            moveTo(16.8f, 14.4f); curveTo(19f, 14.9f, 20.5f, 16.8f, 20.5f, 19.5f)
        }
    }

    val Grid: ImageVector by lazy {
        strokeIcon("Grid") {
            moveTo(4f, 4f); lineTo(10.5f, 4f); lineTo(10.5f, 10.5f); lineTo(4f, 10.5f); close()
            moveTo(13.5f, 4f); lineTo(20f, 4f); lineTo(20f, 10.5f); lineTo(13.5f, 10.5f); close()
            moveTo(4f, 13.5f); lineTo(10.5f, 13.5f); lineTo(10.5f, 20f); lineTo(4f, 20f); close()
            moveTo(13.5f, 13.5f); lineTo(20f, 13.5f); lineTo(20f, 20f); lineTo(13.5f, 20f); close()
        }
    }

    val Menu: ImageVector by lazy {
        strokeIcon("Menu") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(15f, 17f)
        }
    }

    val Flag: ImageVector by lazy {
        strokeIcon("Flag") {
            moveTo(5.5f, 20.5f); lineTo(5.5f, 4f); lineTo(18.5f, 4f); lineTo(15.5f, 8.5f); lineTo(18.5f, 13f); lineTo(5.5f, 13f)
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("Upload") {
            moveTo(12f, 16f); lineTo(12f, 5f)
            moveTo(7.5f, 9.5f); lineTo(12f, 5f); lineTo(16.5f, 9.5f)
            moveTo(4.5f, 19.5f); lineTo(19.5f, 19.5f)
        }
    }

    val Nodes: ImageVector by lazy {
        strokeIcon("Nodes") {
            moveTo(6f, 6f); lineTo(18f, 6f)
            moveTo(6f, 6f); lineTo(12f, 18f)
            moveTo(18f, 6f); lineTo(12f, 18f)
            moveTo(6f, 4f); lineTo(8f, 6f); lineTo(6f, 8f); lineTo(4f, 6f); close()
            moveTo(18f, 4f); lineTo(20f, 6f); lineTo(18f, 8f); lineTo(16f, 6f); close()
            moveTo(12f, 16f); lineTo(14f, 18f); lineTo(12f, 20f); lineTo(10f, 18f); close()
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            moveTo(2.5f, 12f)
            curveTo(5f, 7f, 8.2f, 5f, 12f, 5f)
            curveTo(15.8f, 5f, 19f, 7f, 21.5f, 12f)
            curveTo(19f, 17f, 15.8f, 19f, 12f, 19f)
            curveTo(8.2f, 19f, 5f, 17f, 2.5f, 12f); close()
            moveTo(12f, 9.2f)
            curveTo(13.55f, 9.2f, 14.8f, 10.45f, 14.8f, 12f)
            curveTo(14.8f, 13.55f, 13.55f, 14.8f, 12f, 14.8f)
            curveTo(10.45f, 14.8f, 9.2f, 13.55f, 9.2f, 12f)
            curveTo(9.2f, 10.45f, 10.45f, 9.2f, 12f, 9.2f); close()
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            moveTo(3f, 3f); lineTo(21f, 21f)
            moveTo(9.9f, 5.2f)
            curveTo(10.6f, 5.07f, 11.3f, 5f, 12f, 5f)
            curveTo(15.8f, 5f, 19f, 7f, 21.5f, 12f)
            curveTo(20.6f, 13.8f, 19.5f, 15.3f, 18.2f, 16.4f)
            moveTo(6.2f, 7.2f)
            curveTo(4.7f, 8.4f, 3.5f, 10f, 2.5f, 12f)
            curveTo(5f, 17f, 8.2f, 19f, 12f, 19f)
            curveTo(13.4f, 19f, 14.8f, 18.7f, 16f, 18.1f)
        }
    }

    val Key: ImageVector by lazy {
        strokeIcon("Key") {
            moveTo(8.5f, 8f)
            curveTo(11f, 8f, 13f, 10f, 13f, 12.5f)
            curveTo(13f, 15f, 11f, 17f, 8.5f, 17f)
            curveTo(6f, 17f, 4f, 15f, 4f, 12.5f)
            curveTo(4f, 10f, 6f, 8f, 8.5f, 8f); close()
            moveTo(13f, 12.5f); lineTo(21f, 12.5f)
            moveTo(18f, 12.5f); lineTo(18f, 16f)
            moveTo(20.5f, 12.5f); lineTo(20.5f, 15f)
        }
    }

    val Image: ImageVector by lazy {
        strokeIcon("Image") {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(4f, 15.5f); lineTo(9f, 10.5f); lineTo(14.5f, 16f); lineTo(17f, 13.5f); lineTo(20f, 16.5f)
            moveTo(15.5f, 8.3f)
            curveTo(16.1f, 8.3f, 16.6f, 8.8f, 16.6f, 9.4f)
            curveTo(16.6f, 10f, 16.1f, 10.5f, 15.5f, 10.5f)
            curveTo(14.9f, 10.5f, 14.4f, 10f, 14.4f, 9.4f)
            curveTo(14.4f, 8.8f, 14.9f, 8.3f, 15.5f, 8.3f); close()
        }
    }

    fun forCategory(categoryId: String): ImageVector = when (categoryId.uppercase()) {
        "TECHNOLOGY" -> Code
        "AI", "ARTIFICIAL_INTELLIGENCE" -> Cpu
        "SCIENCE" -> Atom
        "OTHER", "OTHER_FIELDS" -> Layers
        else -> BookOpen
    }

    fun forSubject(subjectId: String): ImageVector = when (subjectId) {
        "cybersecurity" -> Shield
        "law" -> Scale
        "business", "finance", "economics" -> Briefcase
        "mathematics" -> Calculator
        "physics", "chemistry", "astronomy", "biology" -> Atom
        "languages", "history", "psychology" -> Globe
        "ai-fundamentals", "machine-learning", "deep-learning", "neural-networks",
        "llms", "transformers", "rag", "ai-agents", "ai-engineering", "ml-engineering",
        "prompt-engineering" -> Cpu
        "python", "java", "cpp", "javascript", "web-dev", "app-dev", "dsa", "git" -> Code
        else -> BookOpen
    }
}
