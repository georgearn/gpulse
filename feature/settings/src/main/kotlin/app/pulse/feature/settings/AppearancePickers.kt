package app.pulse.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PreviewTile
import app.pulse.core.designsystem.component.PreviewTileRow
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode

private val LightBg = Color(0xFFF2F2F2)
private val LightCard = Color(0xFFFFFFFF)
private val LightInk = Color(0xFF000000)
private val DarkBg = Color(0xFF000000)
private val DarkCard = Color(0xFF1C1C1C)
private val DarkInk = Color(0xFFFFFFFF)
private val Blue = Color(0xFF6DCFF6)

@Composable
internal fun ThemeModePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
    PickerBlock(stringResource(R.string.settings_theme), modifier) {
        PreviewTileRow(
            ThemeMode.entries.map { mode ->
                PreviewTile(stringResource(themeLabel(mode)), mode == selected, { onSelect(mode) }) { MiniScreen(mode) }
            },
        )
    }
}

@Composable
internal fun PalettePicker(selected: ColorPalette, onSelect: (ColorPalette) -> Unit, modifier: Modifier = Modifier) {
    PickerBlock(stringResource(R.string.settings_palette), modifier, divider = true) {
        PreviewTileRow(
            ColorPalette.entries.map { palette ->
                PreviewTile(stringResource(paletteLabel(palette)), palette == selected, { onSelect(palette) }) {
                    when (palette) {
                        ColorPalette.GConnect -> Swatches(listOf(Color.Black, Color.White, Blue))
                        ColorPalette.Pulse -> Swatches(listOf(Color(0xFF00695C), Color(0xFF9CF2E1), Color(0xFFCCE5FF)))
                        ColorPalette.MaterialYou -> WallpaperSwatch()
                    }
                }
            },
            tileHeight = 42.dp,
        )
    }
}

private fun paletteLabel(palette: ColorPalette): Int = when (palette) {
    ColorPalette.GConnect -> R.string.settings_palette_gconnect
    ColorPalette.Pulse -> R.string.settings_palette_pulse
    ColorPalette.MaterialYou -> R.string.settings_palette_material_you
}

@Composable
private fun PickerBlock(title: String, modifier: Modifier, divider: Boolean = false, content: @Composable () -> Unit) {
    Column(modifier) {
        if (divider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            content()
        }
    }
}

@Composable
private fun BoxScope.MiniScreen(mode: ThemeMode) {
    Canvas(Modifier.fillMaxSize()) {
        when (mode) {
            ThemeMode.Light -> drawMini(LightBg, LightCard, LightInk)
            ThemeMode.Dark -> drawMini(DarkBg, DarkCard, DarkInk)
            ThemeMode.System -> {
                clipRect(right = size.width / 2) { drawMini(LightBg, LightCard, LightInk) }
                clipRect(left = size.width / 2) { drawMini(DarkBg, DarkCard, DarkInk) }
            }
        }
    }
}

private fun DrawScope.drawMini(bg: Color, card: Color, ink: Color) {
    drawRect(bg)
    val pad = 10.dp.toPx()
    val r = CornerRadius(3.dp.toPx())
    drawRoundRect(ink, Offset(pad, pad), Size(size.width * 0.38f, 5.dp.toPx()), r)
    drawRoundRect(Blue, Offset(pad, pad + 10.dp.toPx()), Size(18.dp.toPx(), 3.dp.toPx()), CornerRadius(1.dp.toPx()))
    drawRoundRect(card, Offset(pad, size.height * 0.52f), Size(size.width - pad * 2, size.height * 0.36f), r)
    drawRoundRect(ink.copy(alpha = 0.55f), Offset(pad * 1.6f, size.height * 0.52f + 8.dp.toPx()), Size(size.width * 0.3f, 4.dp.toPx()), r)
}

@Composable
private fun BoxScope.WallpaperSwatch() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.linearGradient(listOf(Color(0xFF7C9EF7), Color(0xFFE59BD1), Color(0xFFF4C58A))))
        drawCircle(Color.White.copy(alpha = 0.85f), radius = size.minDimension * 0.16f, center = Offset(size.width * 0.5f, size.height * 0.5f))
    }
}

@Composable
private fun BoxScope.Swatches(colors: List<Color>) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width / colors.size
        colors.forEachIndexed { i, c -> drawRect(c, Offset(w * i, 0f), Size(w + 1f, size.height)) }
    }
}
