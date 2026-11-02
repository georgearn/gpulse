package app.pulse.feature.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.appLocale
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun GarminConnectionRoute(onBack: () -> Unit, onDisconnected: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: ConnectionViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader(stringResource(R.string.conn_title), onBack = onBack)
        PulseCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val statusText = when {
                    !state.hasKey -> R.string.conn_status_none
                    state.rejected -> R.string.conn_status_rejected
                    else -> R.string.conn_status_ok
                }
                Text(stringResource(statusText), style = MaterialTheme.typography.titleLarge)
                state.expiresOn?.let { date ->
                    val formatted = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(appLocale()))
                    Text(stringResource(R.string.conn_expires_on, formatted), style = MaterialTheme.typography.bodyMedium)
                    val left = state.daysLeft ?: 0
                    Text(
                        if (left < 0) stringResource(R.string.conn_expired) else stringResource(R.string.conn_days_left, left),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (left <= EXPIRY_WARNING_DAYS) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(progress = { state.keyLifeLeft }, modifier = Modifier.fillMaxWidth(), strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {})
                }
            }
        }
        SectionLabel(stringResource(R.string.conn_replace))
        Text(stringResource(R.string.conn_replace_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        KeyEntryForm(
            key = state.key,
            onKeyChange = viewModel::onKeyChange,
            expiryDays = state.expiryDays,
            onExpiryChange = viewModel::onExpiryChange,
            problem = state.problem,
            enabled = !state.busy,
            submitLabel = stringResource(if (state.saved) R.string.conn_saved else R.string.conn_replace),
            onSubmit = viewModel::onReplace,
        )
        if (state.hasKey) {
            TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.conn_disconnect), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.conn_disconnect_title)) },
            text = { Text(stringResource(R.string.conn_disconnect_body)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; viewModel.onDisconnect(onDisconnected) }) { Text(stringResource(R.string.conn_disconnect_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.conn_cancel)) } },
        )
    }
}

internal const val EXPIRY_WARNING_DAYS = 14
