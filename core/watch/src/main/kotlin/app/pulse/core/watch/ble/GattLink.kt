package app.pulse.core.watch.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.UUID

internal sealed interface GattEvent {
    data class Connected(val status: Int) : GattEvent
    data class Disconnected(val status: Int) : GattEvent
    data class ServicesDiscovered(val status: Int) : GattEvent
    data class MtuChanged(val mtu: Int, val status: Int) : GattEvent
    data class DescriptorWritten(val status: Int) : GattEvent
    data class CharacteristicWritten(val status: Int) : GattEvent
}

/** Thin coroutine wrapper over one BluetoothGatt connection to a Garmin watch. */
@SuppressLint("MissingPermission")
internal class GattLink(private val context: Context, private val device: BluetoothDevice) {

    private var gatt: BluetoothGatt? = null
    private val events = Channel<GattEvent>(Channel.UNLIMITED)
    private val writeLock = Mutex()
    private val _notifications = MutableSharedFlow<Pair<UUID, ByteArray>>(extraBufferCapacity = NOTIFICATION_BUFFER)

    val notifications: SharedFlow<Pair<UUID, ByteArray>> = _notifications
    var mtu: Int = DEFAULT_MTU
        private set
    val disconnects: Channel<Int> = Channel(Channel.CONFLATED)

    /** The status the system gave with the last disconnect; 133 is the stack's generic failure the original retries once. */
    @Volatile
    var lastDisconnectStatus: Int = -1
        private set

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                events.trySend(GattEvent.Connected(status))
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                lastDisconnectStatus = status
                events.trySend(GattEvent.Disconnected(status))
                disconnects.trySend(status)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            events.trySend(GattEvent.ServicesDiscovered(status))
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            events.trySend(GattEvent.MtuChanged(mtu, status))
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            events.trySend(GattEvent.DescriptorWritten(status))
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            events.trySend(GattEvent.CharacteristicWritten(status))
        }

        @Deprecated("Used below API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            deliver(characteristic.uuid, characteristic.value ?: ByteArray(0))
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            deliver(characteristic.uuid, value)
        }

        private fun deliver(uuid: UUID, value: ByteArray) {
            if (uuid == SERVICE_CHANGED) {
                Log.d(TAG, "The watch's services changed; rebuilding the link")
                disconnects.trySend(SERVICES_CHANGED)
            } else {
                _notifications.tryEmit(uuid to value)
            }
        }
    }

    private suspend inline fun <reified T : GattEvent> await(timeoutMs: Long): T = withTimeout(timeoutMs) {
        var event = events.receive()
        while (event !is T) {
            if (event is GattEvent.Disconnected) error("Disconnected, status ${event.status}")
            event = events.receive()
        }
        event
    }

    /**
     * With [autoConnect] the system keeps the request pending and links up as soon as the watch starts advertising
     * again; the original app waits 90 s for that and then starts over. A direct connect gives up after 30 s.
     * Any status other than success on the connect is a failed attempt, as in the original.
     */
    suspend fun connect(autoConnect: Boolean = false, connectTimeoutMs: Long = if (autoConnect) AUTO_CONNECT_TIMEOUT_MS else DIRECT_CONNECT_TIMEOUT_MS): List<BluetoothGattCharacteristic> {
        gatt = guarded { device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE) }
        checkNotNull(gatt) { "connectGatt returned no handle" }
        val connected = await<GattEvent.Connected>(connectTimeoutMs)
        check(connected.status == BluetoothGatt.GATT_SUCCESS) { "Bad connect status ${connected.status}" }
        val connection = checkNotNull(gatt)
        if (connection.requestMtu(REQUESTED_MTU)) {
            runCatching { mtu = await<GattEvent.MtuChanged>(STEP_TIMEOUT_MS).mtu }
        }
        check(connection.discoverServices()) { "discoverServices failed" }
        val discovered = await<GattEvent.ServicesDiscovered>(DISCOVER_TIMEOUT_MS)
        check(discovered.status == BluetoothGatt.GATT_SUCCESS) { "Service discovery status ${discovered.status}" }
        watchServiceChanges(connection)
        return connection.services.flatMap { it.characteristics }
    }

    /**
     * Like the original app, asks the watch to say when its list of services changes (after a firmware update, say).
     * Our copy of that list is then stale, so the link is dropped and rebuilt, which also clears Android's cache.
     * Nothing depends on this working, so a watch that refuses it is simply left alone.
     */
    private suspend fun watchServiceChanges(connection: BluetoothGatt) {
        val indicator = connection.getService(GENERIC_ATTRIBUTE)?.getCharacteristic(SERVICE_CHANGED) ?: return
        val descriptor = indicator.getDescriptor(CCCD) ?: return
        try {
            connection.setCharacteristicNotification(indicator, true)
            guarded { writeDescriptor(connection, descriptor, BluetoothGattDescriptor.ENABLE_INDICATION_VALUE) }
            await<GattEvent.DescriptorWritten>(STEP_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            Log.d(TAG, "The watch did not take the service-changed subscription")
        } catch (e: IllegalStateException) {
            // A cancelled coroutine is also an IllegalStateException; that must keep propagating.
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.d(TAG, "Service-changed subscription not possible: ${e.message}")
        }
    }

    suspend fun enableNotifications(characteristic: BluetoothGattCharacteristic) {
        val connection = checkNotNull(gatt)
        connection.setCharacteristicNotification(characteristic, true)
        val descriptor = checkNotNull(characteristic.getDescriptor(CCCD)) { "No CCCD" }
        guarded { writeDescriptor(connection, descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
        val result = await<GattEvent.DescriptorWritten>(STEP_TIMEOUT_MS)
        check(result.status == BluetoothGatt.GATT_SUCCESS) { "CCCD write status ${result.status}" }
    }

    suspend fun write(characteristic: BluetoothGattCharacteristic, value: ByteArray) = writeLock.withLock {
        val connection = checkNotNull(gatt)
        guarded { writeCharacteristic(connection, characteristic, value) }
        val result = await<GattEvent.CharacteristicWritten>(STEP_TIMEOUT_MS)
        check(result.status == BluetoothGatt.GATT_SUCCESS) { "Write status ${result.status}" }
    }

    /**
     * The phone's Bluetooth service can restart under a live link; every call into it then throws a dead-object
     * error. Like the original app, that counts as the link being lost: whoever waits on [disconnects] is told, so it
     * reconnects, and the caller still sees the failure.
     */
    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        if (generateSequence<Throwable>(e) { it.cause }.any { it is android.os.DeadObjectException }) disconnects.trySend(LINK_DEAD)
        throw e
    }

    /**
     * Ends the link the way the original app does: ask for the disconnect, give the stack 1.5 s to finish it while
     * Bluetooth is on, then clear the cached service list and release the handle. Closing at once leaves the stack
     * with a half-finished link, which then keeps the watch from connecting again.
     */
    suspend fun close(bluetoothOn: Boolean = true) {
        val connection = gatt ?: return
        gatt = null
        // Each step may throw if the Bluetooth service died; the link is being thrown away anyway.
        runCatching { connection.disconnect() }
        if (bluetoothOn) withContext(NonCancellable) { delay(DISCONNECT_GRACE_MS) }
        runCatching { connection.javaClass.getMethod("refresh").invoke(connection) }
        runCatching { connection.close() }
    }

    /** For callers that cannot wait: releases the handle straight away. */
    fun closeNow() {
        val connection = gatt ?: return
        gatt = null
        runCatching { connection.disconnect() }
        runCatching { connection.close() }
    }

    @Suppress("DEPRECATION")
    private fun writeDescriptor(connection: BluetoothGatt, descriptor: BluetoothGattDescriptor, value: ByteArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            connection.writeDescriptor(descriptor, value)
        } else {
            descriptor.value = value
            connection.writeDescriptor(descriptor)
        }
    }

    @Suppress("DEPRECATION")
    private fun writeCharacteristic(connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        val writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            connection.writeCharacteristic(characteristic, value, writeType)
        } else {
            characteristic.writeType = writeType
            characteristic.value = value
            connection.writeCharacteristic(characteristic)
        }
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val SERVICES_CHANGED = -2
        val GENERIC_ATTRIBUTE: UUID = UUID.fromString("00001801-0000-1000-8000-00805f9b34fb")
        val SERVICE_CHANGED: UUID = UUID.fromString("00002a05-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val NOTIFICATION_BUFFER = 256
        const val DEFAULT_MTU = 23
        const val REQUESTED_MTU = 515
        const val LINK_DEAD = -1
        const val DIRECT_CONNECT_TIMEOUT_MS = 30_000L
        const val AUTO_CONNECT_TIMEOUT_MS = 90_000L
        const val DISCOVER_TIMEOUT_MS = 15_000L
        const val DISCONNECT_GRACE_MS = 1_500L
        const val STEP_TIMEOUT_MS = 8_000L
    }
}
