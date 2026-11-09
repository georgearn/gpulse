package app.pulse.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextLayoutResult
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
    xLabels: List<String>? = null,
    yFormat: (@Composable (Float) -> String)? = null,
) {
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val topValue = max(values.filterNotNull().maxOrNull() ?: 0f, goal ?: 0f).coerceAtLeast(1f)
    val topLayout: TextLayoutResult? = yFormat?.let { measurer.measure(it(topValue), labelStyle) }
    val zeroLayout: TextLayoutResult? = yFormat?.let { measurer.measure(it(0f), labelStyle) }
    val xIndices = if (xLabels == null || values.size <= 1) emptyList() else listOf(0, values.lastIndex / 2, values.lastIndex).distinct()
    val xLayouts = xIndices.map { measurer.measure(xLabels!!.getOrElse(it) { "" }, labelStyle) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val tapModifier = if (onSelect == null) {
        Modifier
    } else {
        Modifier.pointerInput(values.size) {
            detectTapGestures { offset ->
                val left = if (topLayout != null) maxOf(topLayout.size.width, zeroLayout!!.size.width) + LABEL_GAP.toPx() else 0f
                onSelect(((offset.x - left) / (size.width - left) * values.size).toInt().coerceIn(0, values.lastIndex))
            }
        }
    }
    val bottomMargin = if (xLayouts.isEmpty()) 0.dp else X_LABEL_HEIGHT
    Canvas(modifier.fillMaxWidth().height(height + bottomMargin).then(tapModifier)) {
        if (values.isEmpty()) return@Canvas
        val top = topValue
        val left = if (topLayout != null) maxOf(topLayout.size.width, zeroLayout!!.size.width) + LABEL_GAP.toPx() else 0f
        val plotHeight = size.height - bottomMargin.toPx()
        if (topLayout != null) {
            drawLine(gridColor, Offset(left, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            drawText(topLayout, topLeft = Offset(0f, 0f))
            drawLine(gridColor, Offset(left, plotHeight), Offset(size.width, plotHeight), strokeWidth = 1.dp.toPx())
            drawText(zeroLayout!!, topLeft = Offset(0f, plotHeight - zeroLayout.size.height))
        }
        val slot = (size.width - left) / values.size
        val barWidth = (slot * 0.6f).coerceAtMost(28.dp.toPx())
        val radius = CornerRadius(0f)
        values.forEachIndexed { index, value ->
            val barLeft = left + slot * index + (slot - barWidth) / 2
            if (value == null) {
                drawRoundRect(mutedColor, Offset(barLeft, plotHeight - 2.dp.toPx()), Size(barWidth, 2.dp.toPx()), radius)
                return@forEachIndexed
            }
            val barHeight = (plotHeight * value / top).coerceAtLeast(2.dp.toPx())
            drawRoundRect(if (index == selectedIndex) color else mutedColor, Offset(barLeft, plotHeight - barHeight), Size(barWidth, barHeight), radius)
        }
        xIndices.forEachIndexed { i, index ->
            val layout = xLayouts[i]
            val x = (left + slot * index + slot / 2 - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
            drawText(layout, topLeft = Offset(x, plotHeight + 4.dp.toPx()))
        }
        if (goal != null) {
            val y = plotHeight * (1f - goal / top)
            drawLine(goalColor, Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
    }
}

private val LABEL_GAP = 8.dp
private val X_LABEL_HEIGHT = 20.dp
private val Y_PAD = 10.dp

/**
 * A readable trend: values on a labelled scale (highest, middle and lowest line on the left), a dot for every reading,
 * dashed links across days without one, dates under the first, middle and last day, and a tap to select a day.
 * Higher values are always higher on the chart.
 */
@Composable
fun TrendChart(
    values: List<Float?>,
    xLabels: List<String>,
    yFormat: @Composable (Float) -> String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 180.dp,
    selectedIndex: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    val present = values.filterNotNull()
    if (present.isEmpty()) return
    var lo = present.min()
    var hi = present.max()
    if (hi - lo < 0.0001f) {
        lo -= 1f
        hi += 1f
    }
    val ticks = listOf(hi, (hi + lo) / 2f, lo)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val yTexts = ticks.map { yFormat(it) }
    val yLayouts = yTexts.map { measurer.measure(it, labelStyle) }
    val xIndices = if (values.size <= 1) listOf(0) else listOf(0, values.lastIndex / 2, values.lastIndex).distinct()
    val xLayouts = xIndices.map { measurer.measure(xLabels.getOrElse(it) { "" }, labelStyle) }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val tapModifier = if (onSelect == null) Modifier else Modifier.pointerInput(values.size) {
        detectTapGestures { offset -> onSelect(trendIndexAt(offset.x, size.width.toFloat(), values.size, yLayouts.maxOf { it.size.width } + LABEL_GAP.toPx())) }
    }
    Canvas(modifier.fillMaxWidth().height(height).then(tapModifier)) {
        val left = yLayouts.maxOf { it.size.width } + LABEL_GAP.toPx()
        val plotWidth = size.width - left
        val top = Y_PAD.toPx()
        val bottom = size.height - X_LABEL_HEIGHT.toPx() - Y_PAD.toPx()
        fun xOf(index: Int) = if (values.size == 1) left + plotWidth / 2 else left + plotWidth * index / (values.size - 1)
        fun yOf(value: Float) = top + (bottom - top) * (1f - (value - lo) / (hi - lo))
        ticks.forEachIndexed { i, tick ->
            val y = yOf(tick)
            drawLine(grid, Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            val layout = yLayouts[i]
            drawText(layout, topLeft = Offset(0f, y - layout.size.height / 2f))
        }
        xIndices.forEachIndexed { i, index ->
            val layout = xLayouts[i]
            val x = (xOf(index) - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
            drawText(layout, topLeft = Offset(x, size.height - X_LABEL_HEIGHT.toPx() + 4.dp.toPx()))
        }
        var previous = -1
        values.forEachIndexed { index, value ->
            if (value == null) return@forEachIndexed
            if (previous >= 0) {
                val effect = if (index - previous > 1) PathEffect.dashPathEffect(floatArrayOf(10f, 10f)) else null
                drawLine(color, Offset(xOf(previous), yOf(values[previous]!!)), Offset(xOf(index), yOf(value)), strokeWidth = 2.5.dp.toPx(), pathEffect = effect)
            }
            previous = index
        }
        val marked = selectedIndex?.takeIf { it in values.indices }
        if (marked != null) drawLine(color.copy(alpha = 0.4f), Offset(xOf(marked), top), Offset(xOf(marked), bottom), strokeWidth = 1.dp.toPx())
        values.forEachIndexed { index, value ->
            if (value == null) return@forEachIndexed
            val half = (if (index == marked) 5 else 3).dp.toPx()
            drawRect(color, Offset(xOf(index) - half, yOf(value) - half), Size(half * 2, half * 2))
        }
    }
}

private fun trendIndexAt(x: Float, width: Float, count: Int, left: Float): Int {
    if (count <= 1) return 0
    val share = ((x - left) / (width - left)).coerceIn(0f, 1f)
    return (share * (count - 1) + 0.5f).toInt().coerceIn(0, count - 1)
}
