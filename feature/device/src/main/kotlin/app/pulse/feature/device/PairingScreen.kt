package app.pulse.feature.device

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.permission.rememberBluetoothPermissionRequest
import app.pulse.core.model.PairingStage
import app.pulse.core.model.PairingState

@Composable
fun PairingRoute(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: PairingViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val requestScan = rememberBluetoothPermissionRequest(viewModel::startScan)
    LaunchedEffect(Unit) { requestScan() }
    DisposableEffect(Unit) { onDispose { viewModel.reset() } }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        PairingHeader(state, onClose)
        Spacer(Modifier.height(16.dp))
        when (state.stage) {
            PairingStage.Bonding -> BondingStep()
            PairingStage.Connected -> DoneStep(state, onClose)
            else -> FindStep(state, onSelect = viewModel::onWatchSelected, onRetry = requestScan)
        }
    }
}

@Composable
private fun PairingHeader(state: PairingState, onClose: () -> Unit) {
    val step = when (state.stage) {
        PairingStage.Bonding -> 2
        PairingStage.Connected -> 3
        else -> 1
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.device_close)) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..3).forEach { index ->
                val color = if (index <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                Box(Modifier.width(28.dp).height(6.dp).background(color, CircleShape))
            }
        }
        Spacer(Modifier.width(48.dp))
    }
}
