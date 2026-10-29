package app.pulse.sync

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pulse.R
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.NotificationActionBridge
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * What the original app's "Calibrate Treadmill Distance" screen does: the watch measured a treadmill workout, the user
 * says what the treadmill showed, and the watch adjusts its stride for later runs. The answer is refused when it is
 * half or less, or double or more, of what the watch measured, as in the original.
 */
class CalibrationActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requestId = intent.getIntExtra(EXTRA_ID, -1)
        val measuredMeters = intent.getIntExtra(EXTRA_MEASURED, -1)
        if (requestId < 0 || measuredMeters <= 0) {
            finish()
            return
        }
        setContent {
            PulseTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var text by remember { mutableStateOf(String.format(Locale.US, "%.2f", measuredMeters / METERS_PER_KM)) }
                    var failed by remember { mutableStateOf(false) }
                    val scope = rememberCoroutineScope()
                    val entered = text.replace(',', '.').toDoubleOrNull()?.let { (it * METERS_PER_KM).roundToInt() }
                    val valid = entered != null && entered > measuredMeters / 2 && entered < measuredMeters * 2
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.calibrate_title), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.calibrate_message), style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it; failed = false },
                            label = { Text(stringResource(R.string.calibrate_distance_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = entered != null && !valid,
                            supportingText = {
                                if (entered != null && !valid) Text(stringResource(R.string.calibrate_error))
                                else if (failed) Text(stringResource(R.string.calibrate_not_sent))
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                enabled = valid,
                                onClick = {
                                    scope.launch {
                                        val sent = NotificationActionBridge.sendDistanceCalibration?.invoke(requestId, checkNotNull(entered)) == true
                                        if (sent) {
                                            dismissNotifications(this@CalibrationActivity)
                                            finish()
                                        } else {
                                            failed = true
                                        }
                                    }
                                },
                            ) { Text(stringResource(R.string.calibrate_save)) }
                            TextButton(onClick = { finish() }) { Text(stringResource(R.string.calibrate_later)) }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_ID = "extra.request.id"
        const val EXTRA_MEASURED = "extra.distance.meters"
        const val NOTIFICATION_ID = 8
        private const val METERS_PER_KM = 1_000.0

        fun intent(context: Context, requestId: Int, measuredMeters: Int): Intent =
            Intent(context, CalibrationActivity::class.java)
                .putExtra(EXTRA_ID, requestId)
                .putExtra(EXTRA_MEASURED, measuredMeters)

        fun dismissNotifications(context: Context) {
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
    }
}
