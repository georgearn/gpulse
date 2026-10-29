package app.pulse.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.pulse.core.model.MapConfig
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pulse.core.model.GeoPoint
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

@Composable
fun LineChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    invert: Boolean = false,
    height: Dp = 120.dp,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(height)) {
        val pad = 8.dp.toPx()
        for (i in 1..3) {
            val y = size.height * i / 4f
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        if (values.size < 2) return@Canvas
        val lo = values.min()
        val span = max(values.max() - lo, 0.0001f)
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = size.width * index / (values.size - 1)
            val norm = (value - lo) / span
            val y = pad + (size.height - 2 * pad) * (if (invert) norm else 1f - norm)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun RouteMap(
    route: List<GeoPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 210.dp,
) {
    val background = MaterialTheme.colorScheme.surfaceContainer
    val casing = MaterialTheme.colorScheme.surfaceContainerLowest
    val line = MaterialTheme.colorScheme.primary
    val startColor = MaterialTheme.colorScheme.tertiary
    val endColor = MaterialTheme.colorScheme.onSurface
    // With a map token the route is shown on a Mapbox map, as in the original app; without one, or while the map
    // is loading or offline, the route is drawn on its own below.
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val map by produceState<ImageBitmap?>(null, route, dark) {
        value = MapBackground.load(context, MapConfig.token, route, dark)
    }
    map?.let { image ->
        Box(modifier.fillMaxWidth().height(height)) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Text(
                "© Mapbox © OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = Color.DarkGray,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
            )
        }
        return
    }
    Canvas(modifier.fillMaxWidth().height(height)) {
        drawRect(background)
        if (route.size < 2) return@Canvas
        val latScale = cos(Math.toRadians(route.map { it.latitude }.average()))
        val xs = route.map { it.longitude * latScale }
        val ys = route.map { it.latitude }
        val pad = 24.dp.toPx()
        val spanX = max(xs.max() - xs.min(), 1e-9)
        val spanY = max(ys.max() - ys.min(), 1e-9)
        val scale = min((size.width - 2 * pad) / spanX, (size.height - 2 * pad) / spanY)
        val offsetX = (size.width - spanX * scale) / 2
        val offsetY = (size.height - spanY * scale) / 2
        fun point(i: Int) = Offset(
            (offsetX + (xs[i] - xs.min()) * scale).toFloat(),
            (size.height - offsetY - (ys[i] - ys.min()) * scale).toFloat(),
        )
        val path = Path().apply {
            moveTo(point(0).x, point(0).y)
            for (i in 1 until route.size) lineTo(point(i).x, point(i).y)
        }
        drawPath(path, casing, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, line, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(casing, 9.dp.toPx(), point(0))
        drawCircle(startColor, 6.dp.toPx(), point(0))
        drawCircle(casing, 9.dp.toPx(), point(route.lastIndex))
        drawCircle(endColor, 6.dp.toPx(), point(route.lastIndex))
    }
}
