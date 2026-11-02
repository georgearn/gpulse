package app.pulse.feature.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private const val KEY_PAGE = "https://connect.garmin.com/app/settings/personalApiToken"

@Composable
fun SetupRoute(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: SetupViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        when (state.step) {
            SetupStep.Welcome -> {
                Text(stringResource(R.string.setup_welcome_title), style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.setup_welcome_body), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.setup_welcome_steps),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { uriHandler.openUri(KEY_PAGE) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setup_open_garmin))
                }
                Button(shape = MaterialTheme.shapes.small, onClick = viewModel::onContinue, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_have_key)) }
            }
            SetupStep.Key, SetupStep.Connecting -> {
                val busy = state.step == SetupStep.Connecting
                Text(stringResource(R.string.setup_key_title), style = MaterialTheme.typography.headlineLarge)
                KeyEntryForm(
                    key = state.key,
                    onKeyChange = viewModel::onKeyChange,
                    expiryDays = state.expiryDays,
                    onExpiryChange = viewModel::onExpiryChange,
                    problem = state.problem,
                    enabled = !busy,
                    submitLabel = stringResource(R.string.setup_connect),
                    onSubmit = viewModel::onConnect,
                )
                if (busy) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text(stringResource(R.string.setup_connecting), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    TextButton(onClick = viewModel::onBack) { Text(stringResource(R.string.setup_back)) }
                }
            }
            SetupStep.Features -> {
                Text(stringResource(R.string.setup_features_title), style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.setup_features_body), style = MaterialTheme.typography.bodyMedium)
                FeaturePicker(
                    health = state.health,
                    sports = state.sports,
                    dataFound = state.dataFound,
                    workoutCounts = state.workoutCounts,
                    onHealth = viewModel::onHealth,
                    onSport = viewModel::onSport,
                )
                Button(shape = MaterialTheme.shapes.small, onClick = { viewModel.onFinish(onFinished) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setup_finish))
                }
            }
        }
    }
}
