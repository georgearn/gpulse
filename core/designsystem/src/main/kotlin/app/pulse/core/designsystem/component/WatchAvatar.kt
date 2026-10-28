package app.pulse.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.R

/** Picture of the user's watch, the same product image the original Garmin app shows. */
@Composable
fun WatchAvatar(modifier: Modifier = Modifier, size: Dp = 160.dp) {
    Image(
        painter = painterResource(R.drawable.watch_venu4),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}
