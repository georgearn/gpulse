package app.pulse.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One ring of [ConcentricRings]: how far it is filled (0..1, may exceed 1) and its colour. */
data class RingSpec(val progress: Float, val color: Color)

/** Rings drawn one inside the other, first spec outermost, like an activity card. */
@Composable
fun ConcentricRings(
    rings: List<RingSpec>,
    trackColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    strokeWidth: Dp = 12.dp,
    gap: Dp = 4.dp,
) {
    Canvas(modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        rings.forEachIndexed { index, ring ->
            val inset = index * (strokePx + gap.toPx()) + strokePx / 2
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            if (arcSize.width <= 0f) return@forEachIndexed
            val topLeft = Offset(inset, inset)
            drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = stroke)
            val fraction = ring.progress.coerceIn(0f, 1f)
            if (fraction > 0f) drawArc(ring.color, -90f, 360f * fraction, false, topLeft, arcSize, style = stroke)
        }
    }
}
