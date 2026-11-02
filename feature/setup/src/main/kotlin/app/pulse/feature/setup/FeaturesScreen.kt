package app.pulse.feature.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.ScreenHeader

@Composable
fun FeaturesRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: FeaturesViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader(stringResource(R.string.features_title), onBack = onBack)
        FeaturePicker(
            health = state.health,
            sports = state.sports,
            dataFound = state.dataFound,
            workoutCounts = state.workoutCounts,
            onHealth = viewModel::onHealth,
            onSport = viewModel::onSport,
        )
    }
}
