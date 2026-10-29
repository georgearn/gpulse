package app.pulse.core.watch.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelUuid
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class ScannedWatch(val address: String, val name: String)

@Singleton
@SuppressLint("MissingPermission")
class WatchScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val adapter: BluetoothAdapter? get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun scan(): Flow<ScannedWatch> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name
                val garminService = result.scanRecord?.serviceUuids?.contains(GARMIN_SERVICE) == true
                if (garminService || (name != null && GARMIN_NAME.containsMatchIn(name))) {
                    trySend(ScannedWatch(result.device.address, name ?: "Garmin watch"))
                }
            }
        }
        scanner?.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        awaitClose { scanner?.stopScan(callback) }
    }

    /** Starts system bonding and waits until it finishes. The system shows its own pairing prompt. */
    suspend fun bond(address: String): Boolean {
        val device = adapter?.getRemoteDevice(address) ?: return false
        if (device.bondState == BluetoothDevice.BOND_BONDED) return true
        return withTimeoutOrNull(BOND_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val changed = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        if (changed?.address != address) return
                        when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)) {
                            BluetoothDevice.BOND_BONDED -> finish(true)
                            BluetoothDevice.BOND_NONE -> finish(false)
                        }
                    }

                    private fun finish(result: Boolean) {
                        runCatching { context.unregisterReceiver(this) }
                        if (continuation.isActive) continuation.resume(result)
                    }
                }
                context.registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
                continuation.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
                if (!device.createBond()) continuation.resume(false)
            }
        } ?: false
    }

    private companion object {
        val GARMIN_SERVICE: ParcelUuid = ParcelUuid(UUID.fromString("0000FE1F-0000-1000-8000-00805f9b34fb"))
        val GARMIN_NAME = Regex("garmin|venu|forerunner|fenix|vivo|instinct|epix|enduro|edge|lily|approach|descent|tactix", RegexOption.IGNORE_CASE)
        const val BOND_TIMEOUT_MS = 90_000L
    }
}
