package app.pulse.core.watch.ble

import android.bluetooth.BluetoothGattCharacteristic
import android.util.Log
import app.pulse.core.watch.protocol.ByteReader
import app.pulse.core.watch.protocol.ByteWriter
import app.pulse.core.watch.protocol.Cobs
import app.pulse.core.watch.protocol.CobsFrameReader
import app.pulse.core.watch.protocol.GfdiCodec
import app.pulse.core.watch.protocol.GfdiPacket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.UUID

/** Garmin multi-link: one GATT characteristic pair shared by several services, each addressed by a handle byte. */
internal class MultiLinkTransport(
    private val link: GattLink,
    private val scope: CoroutineScope,
) {
    private lateinit var sendCharacteristic: BluetoothGattCharacteristic
    private lateinit var receiveUuid: UUID
    private var gfdiHandle = 0
    private val frames = CobsFrameReader()
    private var registered = false
    private var registerResult = CompletableDeferred<Int>()

    val packets = Channel<GfdiPacket>(Channel.UNLIMITED)

    /** Frames from the real-time services (service id and payload), once those are registered. */
    val realtime = Channel<Pair<Int, ByteArray>>(Channel.UNLIMITED)
    private val realtimeHandles = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    /** Asks the watch to open the given real-time services on this link, as the original does for the live data it shows. */
    suspend fun registerRealtime(services: List<Int>) {
        for (service in services) {
            link.write(sendCharacteristic, managementRequest(REQUEST_REGISTER, service))
            kotlinx.coroutines.delay(REGISTER_GAP_MS)
        }
    }

    /** Returns false when the watch exposes no multi-link characteristic pair. */
    suspend fun open(characteristics: List<BluetoothGattCharacteristic>): Boolean {
        val byUuid = characteristics.associateBy { it.uuid }
        scope.launch { link.notifications.collect { (uuid, value) -> if (uuid == receiveUuid) onNotification(value) } }
        val tried = mutableSetOf<Int>()
        val queue = ArrayDeque(RECEIVE_RANGE.toList())
        while (queue.isNotEmpty()) {
            val receive = queue.removeFirst()
            if (!tried.add(receive)) continue
            val receiveCharacteristic = byUuid[uuidOf(receive)]
            val sendCandidate = byUuid[uuidOf(receive + SEND_OFFSET)]
            if (receiveCharacteristic == null || sendCandidate == null) continue
            receiveUuid = receiveCharacteristic.uuid
            sendCharacteristic = sendCandidate
            registerResult = CompletableDeferred()
            Log.d(TAG, "Using characteristics receive=${receive.toString(HEX)} send=${(receive + SEND_OFFSET).toString(HEX)}")
            link.enableNotifications(receiveCharacteristic)
            link.write(sendCharacteristic, managementRequest(REQUEST_CLOSE_ALL))
            val result = withTimeout(REGISTER_TIMEOUT_MS) { registerResult.await() }
            if (result == REGISTER_OK) return true
            if (result in RECEIVE_RANGE) queue.addFirst(result)
        }
        return false
    }

    /** A message goes out in several Bluetooth writes; two senders at once would interleave them and corrupt both. */
    private val sendLock = Mutex()

    suspend fun send(message: ByteArray) = sendLock.withLock {
        check(gfdiHandle != 0) { "GFDI handle not registered" }
        val payload = Cobs.encode(message)
        val chunk = (link.mtu - ATT_OVERHEAD - 1).coerceAtLeast(MIN_CHUNK)
        var position = 0
        while (position < payload.size) {
            val end = minOf(payload.size, position + chunk)
            link.write(sendCharacteristic, byteArrayOf(gfdiHandle.toByte()) + payload.copyOfRange(position, end))
            position = end
        }
    }

    private suspend fun onNotification(value: ByteArray) {
        if (value.isEmpty()) return
        val handle = value[0].toInt() and 0xFF
        if (handle != 0) Log.d(TAG, "Data raw=" + value.joinToString("") { "%02x".format(it) })
        val body = value.copyOfRange(1, value.size)
        when {
            handle == 0 -> onManagement(body)
            realtimeHandles.containsKey(handle) -> realtime.trySend(realtimeHandles.getValue(handle) to body)
            registered -> frames.feed(body).forEach { frame ->
                val packet = GfdiCodec.decode(frame)
                Log.d(TAG, "RX type=${packet?.type} size=${frame.size}")
                if (packet != null) packets.trySend(packet) else Log.w(TAG, "Dropped invalid GFDI frame (${frame.size} bytes)")
            }
            else -> Log.d(TAG, "Ignoring data for handle $handle")
        }
    }

    private suspend fun onManagement(body: ByteArray) {
        Log.d(TAG, "Management raw=" + body.joinToString("") { "%02x".format(it) })
        val reader = ByteReader(body)
        val type = reader.u8()
        when (type) {
            RESPONSE_CLOSE_ALL -> link.write(sendCharacteristic, managementRequest(REQUEST_REGISTER, SERVICE_GFDI))
            RESPONSE_REGISTER -> {
                reader.skip(CLIENT_ID_SIZE)
                val service = reader.u16()
                val status = reader.u8()
                if (service != SERVICE_GFDI) {
                    // A real-time data service the original also opens: steps, floors, heart rate and so on.
                    if (status == STATUS_SUCCESS) {
                        val handle = reader.u8()
                        realtimeHandles[handle] = service
                        Log.d(TAG, "Registered real-time service $service handle=$handle")
                    } else {
                        Log.d(TAG, "Real-time service $service not available, status=$status")
                    }
                    return
                }
                when (status) {
                    STATUS_SUCCESS -> {
                        gfdiHandle = reader.u8()
                        registered = true
                        Log.d(TAG, "Registered GFDI handle=$gfdiHandle")
                        registerResult.complete(REGISTER_OK)
                    }
                    STATUS_ALREADY_IN_USE -> {
                        val pair = reader.u16()
                        Log.d(TAG, "GFDI already in use, owner pair=${pair.toString(HEX)}")
                        registerResult.complete(pair)
                    }
                    else -> registerResult.completeExceptionally(IllegalStateException("Register failed status=$status"))
                }
            }
            else -> Log.d(TAG, "Management message type=$type")
        }
    }

    private fun managementRequest(type: Int, service: Int = 0): ByteArray {
        val writer = ByteWriter().u8(0).u8(type).u32(CLIENT_ID).u32(0).u16(service)
        if (type == REQUEST_REGISTER) writer.u8(0)
        return writer.toByteArray()
    }

    private fun uuidOf(code: Int): UUID = UUID.fromString(String.format(BASE_UUID, code))

    private companion object {
        const val TAG = "PulseWatch"
        const val BASE_UUID = "6A4E%04X-667B-11E3-949A-0800200C9A66"
        val RECEIVE_RANGE = 0x2810..0x2814
        const val SEND_OFFSET = 0x10
        const val HEX = 16
        const val REGISTER_OK = -1
        const val STATUS_SUCCESS = 0
        const val STATUS_ALREADY_IN_USE = 3
        const val CLIENT_ID = 2L
        const val CLIENT_ID_SIZE = 8
        const val REQUEST_REGISTER = 0
        const val REQUEST_CLOSE_ALL = 5
        const val RESPONSE_REGISTER = 1
        const val RESPONSE_CLOSE_ALL = 6
        const val SERVICE_GFDI = 1
        const val ATT_OVERHEAD = 3
        const val MIN_CHUNK = 19
        const val REGISTER_TIMEOUT_MS = 10_000L
        const val REGISTER_GAP_MS = 150L
    }
}
