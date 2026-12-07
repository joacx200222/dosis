package app.dosis.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.dosis.core.ui.LucideIcon
import app.dosis.core.ui.LucideIcons

/** The design's Lucide icons as Compose vectors (same paths as the Android app). */
object WebIcons {
    private fun LucideIcon.toVector(): ImageVector =
        ImageVector.Builder(name, viewport.dp, viewport.dp, viewport, viewport).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Ajustes = LucideIcons.Settings2.toVector()
    val Editar = LucideIcons.SquarePen.toVector()
}
