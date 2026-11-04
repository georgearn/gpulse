package app.pulse.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import androidx.compose.material3.Switch
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.format.labelRes

@Composable
fun HomeEditRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: HomeEditViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(stringResource(R.string.edit_title), onBack = onBack)
        Text(stringResource(R.string.edit_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.blocks.forEachIndexed { index, key ->
            val visible = key !in state.hidden
            PulseCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        blockLabel(key),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.onMove(key, -1) }, enabled = index > 0) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.edit_move_up))
                    }
                    IconButton(onClick = { viewModel.onMove(key, 1) }, enabled = index < state.blocks.lastIndex) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = stringResource(R.string.edit_move_down))
                    }
                    Row(
                        Modifier.toggleable(value = visible, role = Role.Switch, onValueChange = { viewModel.onVisible(key, it) }).padding(horizontal = 8.dp, vertical = 12.dp),
                    ) { Switch(checked = visible, onCheckedChange = null) }
                }
            }
        }
    }
}

@Composable
private fun blockLabel(key: String): String = when (key) {
    BLOCK_HERO -> stringResource(R.string.edit_block_hero)
    BLOCK_WEEK -> stringResource(R.string.edit_block_week)
    BLOCK_RECENT -> stringResource(R.string.edit_block_recent)
    else -> featureOfBlock(key)?.let { stringResource(it.labelRes) } ?: key
}
