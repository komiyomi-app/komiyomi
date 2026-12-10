package komiyomi.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A soft "cookie" shape: a circle whose edge waves in and out [lobes] times.
 * Stands in for Material 3 Expressive's MaterialShapes, which our Material version lacks.
 */
class CookieShape(private val lobes: Int = 9, private val depth: Float = 0.08f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f
        val base = radius * (1f - depth)
        val path = Path()
        val steps = 180
        for (i in 0..steps) {
            val angle = 2.0 * PI * i / steps - PI / 2
            val r = base + radius * depth * cos(lobes * (angle + PI / 2)).toFloat()
            val x = center.x + r * cos(angle).toFloat()
            val y = center.y + r * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}
