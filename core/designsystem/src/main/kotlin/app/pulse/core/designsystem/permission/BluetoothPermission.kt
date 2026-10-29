package app.pulse.core.designsystem.permission

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/** Returns a function that runs [onGranted] once the Bluetooth permissions the watch needs are available. */
@Composable
fun rememberBluetoothPermissionRequest(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest = rememberUpdatedState(onGranted)
    val permissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) latest.value()
    }
    return {
        val granted = permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (granted) latest.value() else launcher.launch(permissions)
    }
}
