package app.pulse.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * A line through the values, scaled to their own range; null values break the line. A tap selects a point, marked with a
 * dot and a vertical rule.
 */
@Composable
fun LineChart(
    values: List<Float?>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    invert: Boolean = false,
    height: Dp = 120.dp,
    selectedIndex: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    showGrid: Boolean = true,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val tapModifier = if (onSelect == null || values.isEmpty()) {
        Modifier
    } else {
        Modifier.pointerInput(values.size) {
            detectTapGestures { offset -> onSelect((offset.x / size.width * values.size).toInt().coerceIn(0, values.lastIndex)) }
        }
    }
    Canvas(modifier.fillMaxWidth().height(height).then(tapModifier)) {
        val pad = 8.dp.toPx()
        if (showGrid) {
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
        }
        val present = values.filterNotNull()
        if (present.isEmpty()) return@Canvas
        val lo = present.min()
        val span = max(present.max() - lo, 0.0001f)
        fun xOf(index: Int) = if (values.size == 1) size.width / 2 else size.width * index / (values.size - 1)
        fun yOf(value: Float): Float {
            val norm = (value - lo) / span
            return pad + (size.height - 2 * pad) * (if (invert) norm else 1f - norm)
        }
        val path = Path()
        var open = false
        values.forEachIndexed { index, value ->
            if (value == null) {
                open = false
                return@forEachIndexed
            }
            if (open) path.lineTo(xOf(index), yOf(value)) else path.moveTo(xOf(index), yOf(value))
            open = true
        }
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Miter))
        val marked = selectedIndex?.takeIf { it in values.indices }
        if (marked != null) {
            drawLine(color.copy(alpha = 0.4f), Offset(xOf(marked), 0f), Offset(xOf(marked), size.height), strokeWidth = 1.dp.toPx())
            values[marked]?.let { drawRect(color, Offset(xOf(marked) - 4.dp.toPx(), yOf(it) - 4.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx())) }
        }
        // Single readings are drawn as blocks, since a line needs two.
        values.forEachIndexed { index, value ->
            if (value != null && values.getOrNull(index - 1) == null && values.getOrNull(index + 1) == null) {
                drawRect(color, Offset(xOf(index) - 3.dp.toPx(), yOf(value) - 3.dp.toPx()), Size(6.dp.toPx(), 6.dp.toPx()))
            }
        }
    }
}

/**
 * One bar per value from zero, with an optional dashed goal line. A null value leaves a small tick so a missing day reads
 * as missing and not as zero. A tap selects a bar; the selected bar is drawn in [color], the others in [mutedColor].
 */
@Composable
fun BarChart(
    values: List<Float?>,
    modifier: Modifier = Modifier,
    goal: Float? = null,
    selectedIndex: Int = values.lastIndex,
    onSelect: ((Int) -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    mutedColor: Color = MaterialTheme.colorScheme.outlineVariant,
    height: Dp = 140.dp,
) {
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val tapModifier = if (onSelect == null) {
        Modifier
    } else {
        Modifier.pointerInput(values.size) {
            detectTapGestures { offset -> onSelect((offset.x / size.width * values.size).toInt().coerceIn(0, values.lastIndex)) }
        }
    }
    Canvas(modifier.fillMaxWidth().height(height).then(tapModifier)) {
        if (values.isEmpty()) return@Canvas
        val top = max(values.filterNotNull().maxOrNull() ?: 0f, goal ?: 0f).coerceAtLeast(1f)
        val slot = size.width / values.size
        val barWidth = (slot * 0.6f).coerceAtMost(28.dp.toPx())
        val radius = CornerRadius(0f)
        values.forEachIndexed { index, value ->
            val left = slot * index + (slot - barWidth) / 2
            if (value == null) {
                drawRoundRect(mutedColor, Offset(left, size.height - 2.dp.toPx()), Size(barWidth, 2.dp.toPx()), radius)
                return@forEachIndexed
            }
            val barHeight = (size.height * value / top).coerceAtLeast(2.dp.toPx())
            drawRoundRect(if (index == selectedIndex) color else mutedColor, Offset(left, size.height - barHeight), Size(barWidth, barHeight), radius)
        }
        if (goal != null) {
            val y = size.height * (1f - goal / top)
            drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
    }
}
