package app.pulse.core.watch.sync

import android.util.Log
import app.pulse.core.watch.ble.MultiLinkTransport
import app.pulse.core.watch.notify.CannedReplies
import app.pulse.core.watch.notify.CalendarEvents
import app.pulse.core.watch.notify.DataTransfers
import app.pulse.core.watch.notify.NotificationHost
import app.pulse.core.watch.notify.MusicControl
import app.pulse.core.watch.notify.WatchAlerts
import app.pulse.core.watch.fit.FitProbe
import app.pulse.core.watch.proxy.HttpProxy
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.model.WeatherReport
import app.pulse.core.watch.protocol.ByteReader
import app.pulse.core.watch.protocol.ByteWriter
import app.pulse.core.watch.weather.WeatherFit
import app.pulse.core.watch.protocol.Crc
import app.pulse.core.watch.protocol.GfdiCodec
import app.pulse.core.watch.protocol.Status
import app.pulse.core.watch.protocol.DeviceInformation
import app.pulse.core.watch.protocol.DirectoryEntry
import app.pulse.core.watch.protocol.FileKind
import app.pulse.core.watch.protocol.GfdiMessages
import app.pulse.core.watch.protocol.GfdiPacket
import app.pulse.core.watch.protocol.GfdiParsers
import app.pulse.core.watch.protocol.MessageType
import app.pulse.core.watch.protocol.PbWriter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.TimeZone

internal data class SyncSummary(val downloaded: Int, val skipped: Int, val device: DeviceInformation)

/** Drives one GFDI conversation: handshake, file directory, file downloads. */
internal class GfdiSession(
    private val transport: MultiLinkTransport,
    private val storage: FitStorage,
    private val scope: CoroutineScope,
    private val phoneName: String,
    /** Whether a stored file is marked as archived on the watch, which is how the original app tells it a file was synced. */
    private val archiveSyncedFiles: () -> Boolean = { false },
    private val onProgress: (SyncStep, Int, Int) -> Unit,
) {
    private val music = MusicControl { type, payload -> transport.send(GfdiCodec.encode(type, payload)) }
    private val deviceInfo = CompletableDeferred<DeviceInformation>()
    private val configured = CompletableDeferred<Unit>()
    private var download: Download? = null
    private var filterAnswered = CompletableDeferred<Int>()
    private val probedSubTypes = HashSet<Int>()

    private class Download(val index: Int) {
        val reply = CompletableDeferred<Long>()
        val finished = CompletableDeferred<ByteArray>()
        val data = ByteArrayOutputStream()
        var crc = 0
        var expectedSize = 0L
    }

    private var started = false
    private var nextRequestId = 1
    /** Complete protobuf messages from the watch, whichever way it chose to send them (as a reply or on its own). */
    private val protobufInbox = Channel<ByteArray>(Channel.UNLIMITED)
    private val protobufParts = HashMap<Int, ByteArrayOutputStream>()

    private fun start() {
        if (started) return
        started = true
        scope.launch { for (packet in transport.packets) handle(packet) }
    }

    /** Introductions only: leaves the link open for protobuf requests such as the settings menu. */
    suspend fun handshake(): DeviceInformation {
        start()
        val device = withTimeout(HANDSHAKE_TIMEOUT_MS) { deviceInfo.await() }
        withTimeout(HANDSHAKE_TIMEOUT_MS) { configured.await() }
        maxPacketSize = device.maxPacketSize
        return device
    }

    /**
     * Sends one protobuf message to the watch and returns the first message from it that [accept] recognises as the
     * answer. The watch does not echo our request id on every answer, so replies are matched by content.
     */
    suspend fun requestProtobuf(data: ByteArray, accept: (ByteArray) -> Boolean): ByteArray =
        requestProtobufs(listOf(data to accept)).first()

    /** Sends several requests back to back and returns one answer for each, in request order. */
    suspend fun requestProtobufs(requests: List<Pair<ByteArray, (ByteArray) -> Boolean>>): List<ByteArray> {
        while (protobufInbox.tryReceive().isSuccess) Unit
        requests.forEach { (data, _) ->
            val id = synchronized(this) { nextRequestId++ and REQUEST_ID_MASK }
            transport.send(GfdiMessages.protobufRequest(id, data))
        }
        val answers = arrayOfNulls<ByteArray>(requests.size)
        withTimeout(PROTOBUF_TIMEOUT_MS) {
            while (answers.any { it == null }) {
                val message = protobufInbox.receive()
                val index = requests.indices.firstOrNull { answers[it] == null && requests[it].second(message) }
                if (index != null) answers[index] = message else Log.d(TAG, "Skipping unrelated protobuf message (${message.size} bytes)")
            }
        }
        return answers.map { checkNotNull(it) }
    }

    /**
     * Answers the watch's treadmill calibration request [id] with the distance the user read off the treadmill. The original
     * sends it as a distance calibration notification (limited UI service, field 12) carrying the same id.
     */
    suspend fun sendDistanceCalibration(id: Int, meters: Int) {
        val data = PbWriter().message(LIMITED_UI_SERVICE) {
            message(DISTANCE_CALIBRATION) {
                int(CALIBRATION_ID, id)
                int(CALIBRATION_DISTANCE, meters)
            }
        }.toByteArray()
        val requestId = synchronized(this) { nextRequestId++ and REQUEST_ID_MASK }
        transport.send(GfdiMessages.protobufRequest(requestId, data))
        Log.d(TAG, "Sent treadmill distance $meters m for calibration request $id")
    }

    /** Receives the watch's notification requests; set by whoever keeps the link open. */
    var notificationHost: NotificationHost? = null

    /** Things offered to the watch to pull in chunks (notification pictures, web answers); shared by the services that need it. */
    val transfers = DataTransfers()
    private val httpProxy = HttpProxy(transfers)
    private val protobufAcks = Channel<Int>(Channel.UNLIMITED)

    /** Several web answers can be ready at once; they go out one after another so each waits for its own acknowledgements. */
    private val responseLock = kotlinx.coroutines.sync.Mutex()

    /** Sends [data] as the answer to the watch's request [requestId], in pieces that fit its packet size, waiting for each to be acknowledged. */
    private suspend fun sendProtobufResponse(requestId: Int, data: ByteArray) = responseLock.withLock {
        val pieceSize = (maxPacketSize - PROTOBUF_OVERHEAD).coerceAtLeast(MIN_PROTOBUF_PIECE)
        var offset = 0
        do {
            val end = minOf(data.size, offset + pieceSize)
            while (protobufAcks.tryReceive().isSuccess) Unit
            Log.d(TAG, "Replying to request $requestId: bytes $offset-$end of ${data.size}")
            transport.send(GfdiMessages.protobufResponseChunk(requestId, offset, data.size, data.copyOfRange(offset, end)))
            // A missing acknowledgement is not fatal; the next piece goes out regardless.
            kotlinx.coroutines.withTimeoutOrNull(PROTOBUF_ACK_MS) { protobufAcks.receive() }
            offset = end
        } while (offset < data.size)
    }

    /** Called when the watch asks for weather, with the position it sent if that was usable. */
    var weatherRequested: ((latitude: Double?, longitude: Double?) -> Unit)? = null

    /** Delivers weather the way the watch expects: the record layout first, then the records in small batches. */
    suspend fun sendWeather(report: WeatherReport) {
        val records = WeatherFit.records(report, System.currentTimeMillis() / MILLIS)
        transport.send(GfdiCodec.encode(MessageType.FIT_DEFINITION, WeatherFit.definition()))
        records.chunked(WEATHER_RECORDS_PER_MESSAGE).forEach { batch ->
            val payload = ByteWriter().also { out -> batch.forEach { out.bytes(it) } }.toByteArray()
            transport.send(GfdiCodec.encode(MessageType.FIT_DATA, payload))
        }
        Log.d(TAG, "Sent weather for ${report.place}: ${records.size} records")
    }

    private fun semicircles(data: ByteArray, offset: Int): Double? {
        if (data.size < offset + 4) return null
        val raw = ByteReader(data, offset).i32()
        return if (raw == Int.MAX_VALUE || raw == 0) null else raw * DEGREES_PER_SEMICIRCLE
    }

    /** Called when the watch says it has new data; set by whoever keeps the link open. */
    var syncRequested: (() -> Unit)? = null

    /** Answers the watch's requests for notification pictures; null when the message is not one of those. */
    var mediaHandler: ((ByteArray) -> ByteArray?)? = null

    /** The biggest packet the watch accepts, learned in the handshake. */
    var maxPacketSize = DEFAULT_MAX_PACKET
        private set

    private val notificationDataAcks = Channel<Int>(Channel.UNLIMITED)

    suspend fun sendNotificationUpdate(payload: ByteArray) {
        transport.send(GfdiCodec.encode(MessageType.NOTIFICATION_UPDATE, payload))
    }

    /**
     * Sends [content] as the data source of a notification, split into numbered chunks the way the watch expects,
     * waiting for it to acknowledge each one.
     */
    suspend fun sendNotificationData(content: ByteArray) {
        val chunkSize = (maxPacketSize - NOTIFICATION_OVERHEAD).coerceAtLeast(MIN_NOTIFICATION_CHUNK)
        var offset = 0
        var crc = 0
        while (offset < content.size) {
            val end = minOf(content.size, offset + chunkSize)
            val chunk = content.copyOfRange(offset, end)
            crc = Crc.compute(chunk, seed = crc)
            val payload = ByteWriter().u16(content.size).u16(crc).u16(offset).bytes(chunk).toByteArray()
            while (notificationDataAcks.tryReceive().isSuccess) Unit
            transport.send(GfdiCodec.encode(MessageType.NOTIFICATION_DATA, payload))
            withTimeout(REPLY_TIMEOUT_MS) { notificationDataAcks.receive() }
            offset = end
        }
    }

    suspend fun send(message: ByteArray) = transport.send(message)

    /** Told the flags of each music request the watch makes, so the caller can keep them. */
    var musicFlagsChanged: ((Int) -> Unit)?
        get() = music.onFlags
        set(value) {
            music.onFlags = value
        }

    /** Starts telling the watch what is playing again, from the flags it asked for before the app restarted. */
    fun resumeMusic(savedFlags: Int) = music.resume(savedFlags) { work -> scope.launch { work() } }

    /** Ends what the session keeps registered outside itself; called when the link is dropped. */
    fun close() = music.stop()

    suspend fun run(): SyncSummary {
        onProgress(SyncStep.Handshake, 0, 0)
        val device = handshake()
        return synchronize(device)
    }

    /** Downloads whatever the watch has not yet handed over; the link must already be through its handshake. */
    suspend fun synchronize(device: DeviceInformation): SyncSummary {
        transport.send(GfdiMessages.systemEvent(GfdiMessages.SYNC_READY))
        transport.send(GfdiMessages.supportedFileTypesRequest())
        // By default the watch leaves out files another app (the original Garmin app) has already synced. The original
        // asks for the unfiltered list when it wants everything, so this does too; what is already stored is skipped below.
        filterAnswered = CompletableDeferred()
        transport.send(GfdiCodec.encode(MessageType.DIRECTORY_FILTER, byteArrayOf(DIRECTORY_NO_FILTER)))
        val filterStatus = withTimeoutOrNull(FILTER_TIMEOUT_MS) { filterAnswered.await() }
        Log.d(TAG, "Directory filter answered: $filterStatus")

        onProgress(SyncStep.ListingFiles, 0, 0)
        // Right after a workout the watch is busy saving it and turns the request down; it is ready a moment later.
        var directory: ByteArray? = null
        for (attempt in 1..DIRECTORY_ATTEMPTS) {
            directory = fetch(DIRECTORY_INDEX)
            if (directory != null) break
            Log.w(TAG, "The file list was not ready (attempt $attempt of $DIRECTORY_ATTEMPTS)")
            if (attempt < DIRECTORY_ATTEMPTS) kotlinx.coroutines.delay(DIRECTORY_RETRY_MS)
        }
        checkNotNull(directory) { "Could not read the watch file list" }
        val listed = GfdiParsers.directory(directory)
        listed.forEach { Log.d(TAG, "Directory entry #${it.index} type=${it.dataType}/${it.subType} size=${it.size} kind=${it.kind}") }
        val wanted = listed.filter { it.kind in SYNCED_KINDS && it.size > 0 }
        Log.d(TAG, "Directory has ${wanted.size} files to consider")

        var downloaded = 0
        var skipped = 0
        wanted.forEachIndexed { position, entry ->
            onProgress(SyncStep.Downloading, position, wanted.size)
            val name = fileName(entry)
            if (storage.has(name)) {
                skipped++
                archive(entry)
            } else {
                val bytes = fetch(entry.index)
                if (bytes != null) {
                    storage.save(name, bytes)
                    downloaded++
                    archive(entry)
                    // The metrics files hold values (fitness age, VO2 max...) the app does not read yet; show what they carry.
                    if (entry.kind == FileKind.Metrics) Log.d(TAG, "Metrics file ${entry.index}: ${FitProbe.describe(bytes)}")
                } else {
                    Log.w(TAG, "Download failed for ${entry.index}")
                }
            }
        }
        // One sample of each file type the app does not use, read once and thrown away, to learn what it contains.
        // Sleep and HRV files are not touched: the app does not track either.
        listed.filter { it.isFit && it.kind == FileKind.Other && it.size > 0 && it.subType !in SKIPPED_SUBTYPES }
            .groupBy { it.subType }
            .forEach { (subType, files) ->
                val sample = files.maxByOrNull { it.garminTimestamp } ?: return@forEach
                if (subType in probedSubTypes) return@forEach
                probedSubTypes += subType
                fetch(sample.index)?.let { Log.d(TAG, "Unused file type 128/$subType (#${sample.index}, ${it.size} bytes): ${FitProbe.describe(it)}") }
            }
        transport.send(GfdiMessages.systemEvent(GfdiMessages.SYNC_COMPLETE))
        return SyncSummary(downloaded, skipped, device)
    }

    /** Only called for a file that is stored on the phone; the watch is free to drop it from its own storage afterwards. */
    private suspend fun archive(entry: DirectoryEntry) {
        if (!archiveSyncedFiles()) return
        transport.send(GfdiMessages.archiveFile(entry.index))
    }

    private fun fileName(entry: DirectoryEntry) = "${entry.kind.name}_${entry.garminTimestamp}_${entry.index}.fit"

    private suspend fun fetch(index: Int): ByteArray? {
        val current = Download(index)
        download = current
        transport.send(GfdiMessages.downloadRequest(index))
        val size = withTimeout(REPLY_TIMEOUT_MS) { current.reply.await() }
        if (size < 0) return null
        current.expectedSize = size
        if (size == 0L) return ByteArray(0)
        return try {
            withTimeout(TRANSFER_TIMEOUT_MS) { current.finished.await() }
        } finally {
            download = null
        }
    }

    private suspend fun handle(packet: GfdiPacket) {
        when (packet.type) {
            MessageType.RESPONSE -> onStatus(packet)
            MessageType.DEVICE_INFORMATION -> {
                val info = GfdiParsers.deviceInformation(packet.payload)
                Log.d(TAG, "Watch: ${info.deviceModel} firmware ${info.firmware} maxPacket=${info.maxPacketSize}")
                transport.send(GfdiMessages.ack(packet.type))
                transport.send(GfdiMessages.deviceInformationReply(phoneName, MANUFACTURER, DEVICE, info.protocolVersion))
                deviceInfo.complete(info)
            }
            MessageType.CONFIGURATION -> {
                transport.send(GfdiMessages.ack(packet.type))
                transport.send(GfdiMessages.configuration())
                configured.complete(Unit)
            }
            MessageType.CURRENT_TIME_REQUEST -> {
                val reference = GfdiParsers.currentTimeReference(packet.payload)
                val now = System.currentTimeMillis()
                val garmin = now / MILLIS - GARMIN_EPOCH_OFFSET
                val offset = TimeZone.getDefault().getOffset(now) / MILLIS.toInt()
                transport.send(GfdiMessages.currentTimeReply(reference, garmin, offset))
            }
            MessageType.FILE_TRANSFER_DATA -> onChunk(packet)
            MessageType.PROTOBUF_RESPONSE, MessageType.PROTOBUF_REQUEST -> onProtobuf(packet)
            MessageType.NOTIFICATION_SUBSCRIPTION -> {
                val subscribe = packet.payload.firstOrNull()?.toInt() == 1
                Log.d(TAG, "Watch ${if (subscribe) "subscribed to" else "unsubscribed from"} phone notifications")
                transport.send(GfdiMessages.subscriptionReply(subscribe))
                notificationHost?.onSubscription(subscribe)
            }
            MessageType.WEATHER_REQUEST -> {
                val data = packet.payload
                val hours = data.getOrNull(WEATHER_HOURS_OFFSET)?.toInt() ?: 0
                val latitude = semicircles(data, WEATHER_LATITUDE_OFFSET)
                val longitude = semicircles(data, WEATHER_LONGITUDE_OFFSET)
                Log.d(TAG, "Watch asked for weather: $hours hours, position known=${latitude != null && longitude != null}")
                // Same answer as the original: accepted, whether a forecast was asked for, and a retry time of 300 s.
                transport.send(
                    GfdiMessages.ack(packet.type, Status.ACK, byteArrayOf(WEATHER_ACK_MARK, if (hours > 0) 2 else 1, 0x2C, 0x01)),
                )
                weatherRequested?.invoke(latitude, longitude)
            }
            MusicControl.MUSIC_CAPABILITIES -> {
                // The reply lists the commands the phone can run; only then does it start saying what is playing.
                val commands = music.capabilities(packet.payload)
                transport.send(GfdiMessages.ack(packet.type, Status.ACK, commands))
                music.start { work -> scope.launch { work() } }
            }
            MusicControl.MUSIC_CONTROL -> {
                val understood = music.command(packet.payload)
                transport.send(GfdiMessages.ack(packet.type, if (understood) Status.ACK else Status.NAK))
            }
            MessageType.FIND_MY_PHONE_REQUEST -> {
                transport.send(GfdiMessages.ack(packet.type))
                val seconds = packet.payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                Log.d(TAG, "Watch asked the phone to ring for $seconds s")
                NotificationActionBridge.findPhone?.invoke(seconds)
            }
            MessageType.FIND_MY_PHONE_CANCEL -> {
                transport.send(GfdiMessages.ack(packet.type))
                Log.d(TAG, "Watch asked the phone to stop ringing")
                NotificationActionBridge.stopFindingPhone?.invoke()
            }
            MessageType.SYNC_REQUEST -> {
                transport.send(GfdiMessages.ack(packet.type))
                Log.d(TAG, "Watch asked for a sync (kind ${packet.payload.firstOrNull()?.toInt()})")
                syncRequested?.invoke()
            }
            MessageType.NOTIFICATION_CONTROL -> {
                transport.send(GfdiMessages.ack(packet.type, Status.ACK, byteArrayOf(0)))
                scope.launch { notificationHost?.onControl(packet.payload) }
            }
            else -> {
                Log.d(TAG, "Acknowledging unhandled message type ${packet.type}")
                transport.send(GfdiMessages.ack(packet.type))
            }
        }
    }

    private suspend fun onStatus(packet: GfdiPacket) {
        val status = GfdiParsers.status(packet.payload)
        Log.d(TAG, "Status for ${status.originalType}: ${status.status}")
        if (status.originalType == MessageType.SET_FILE_FLAG && status.status != 0) {
            Log.w(TAG, "The watch did not accept the archive flag: status ${status.status}")
        }
        if (status.originalType == MessageType.DIRECTORY_FILTER) filterAnswered.complete(status.status)
        if (status.originalType == MessageType.NOTIFICATION_DATA) notificationDataAcks.trySend(status.status)
        if (status.originalType == MessageType.PROTOBUF_RESPONSE) {
            protobufAcks.trySend(status.status)
            if (status.status != 0) Log.w(TAG, "Watch rejected a protobuf reply: status ${status.status}, details ${status.extra.joinToString("") { "%02x".format(it) }}")
        }
        if (status.originalType == MessageType.DOWNLOAD_REQUEST) {
            val current = download ?: return
            if (status.status != 0) {
                Log.w(TAG, "The watch refused file ${current.index}: status ${status.status}")
                current.reply.complete(-1)
                return
            }
            val reply = GfdiParsers.downloadReply(status.extra)
            if (reply.downloadStatus != 0) Log.w(TAG, "The watch could not give file ${current.index} yet: download status ${reply.downloadStatus}")
            current.reply.complete(if (reply.downloadStatus == 0) reply.fileSize else -1)
        }
    }

    private suspend fun onProtobuf(packet: GfdiPacket) {
        val chunk = GfdiParsers.protobufChunk(packet.payload)
        transport.send(GfdiMessages.protobufAck(packet.type, chunk.requestId, chunk.offset))
        val complete = synchronized(protobufParts) {
            val buffer = protobufParts.getOrPut(chunk.requestId) { ByteArrayOutputStream() }
            if (chunk.offset == buffer.size().toLong()) buffer.write(chunk.data)
            if (buffer.size().toLong() >= chunk.totalLength) protobufParts.remove(chunk.requestId)?.toByteArray() else null
        }
        if (complete != null) {
            Log.d(TAG, "Protobuf message ${chunk.requestId} (type ${packet.type}): ${complete.size} bytes")
            CalendarEvents.answerFor(complete)?.let { reply ->
                // The events can fill several packets, so they go out in pieces without holding up the incoming messages.
                scope.launch { sendProtobufResponse(chunk.requestId, reply) }
                return
            }
            if (WatchAlerts.handle(complete)) return
            if (httpProxy.isRequest(complete)) {
                // Web requests take a while, so the link keeps working meanwhile and the answer follows when ready.
                scope.launch { sendProtobufResponse(chunk.requestId, httpProxy.handle(complete)) }
                return
            }
            val answer = CannedReplies.answerFor(complete) ?: mediaHandler?.invoke(complete)
            if (answer != null) {
                Log.d(TAG, "Answering the watch's request for quick replies")
                transport.send(GfdiMessages.protobufResponse(chunk.requestId, answer))
            } else {
                // Debug aid: shows what the watch asks for that nothing here answers yet.
                Log.d(TAG, "Unanswered protobuf ${chunk.requestId}: ${complete.take(PROTOBUF_PREVIEW).joinToString("") { "%02x".format(it) }}")
                protobufInbox.trySend(complete)
            }
        }
    }

    private suspend fun onChunk(packet: GfdiPacket) {
        val current = download ?: return
        val chunk = GfdiParsers.fileChunk(packet.payload)
        val crc = Crc.compute(chunk.data, seed = current.crc)
        if (chunk.offset != current.data.size().toLong() || crc != chunk.crc) {
            Log.w(TAG, "Bad chunk offset=${chunk.offset} expected=${current.data.size()} crc=$crc vs ${chunk.crc}")
            return
        }
        current.crc = crc
        current.data.write(chunk.data)
        transport.send(GfdiMessages.fileChunkAck(chunk.offset))
        if (current.data.size().toLong() >= current.expectedSize) current.finished.complete(current.data.toByteArray())
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val MANUFACTURER = "Pulse"
        const val DEVICE = "android"
        const val PROTOBUF_PREVIEW = 160
        const val DIRECTORY_NO_FILTER: Byte = 0
        const val FILTER_TIMEOUT_MS = 3_000L
        const val PROTOBUF_OVERHEAD = 40
        const val MIN_PROTOBUF_PIECE = 100
        const val PROTOBUF_ACK_MS = 3_000L
        const val WEATHER_LATITUDE_OFFSET = 1
        const val WEATHER_LONGITUDE_OFFSET = 5
        const val WEATHER_HOURS_OFFSET = 9
        const val WEATHER_RECORDS_PER_MESSAGE = 5
        const val WEATHER_ACK_MARK: Byte = 0x80.toByte()
        const val DEGREES_PER_SEMICIRCLE = 180.0 / 2_147_483_648.0
        const val DIRECTORY_INDEX = 0
        const val MILLIS = 1_000L
        const val GARMIN_EPOCH_OFFSET = 631_065_600L
        const val HANDSHAKE_TIMEOUT_MS = 30_000L
        const val DIRECTORY_ATTEMPTS = 5
        const val DIRECTORY_RETRY_MS = 3_000L
        const val REPLY_TIMEOUT_MS = 20_000L
        const val TRANSFER_TIMEOUT_MS = 120_000L
        const val PROTOBUF_TIMEOUT_MS = 20_000L
        const val DEFAULT_MAX_PACKET = 400
        const val NOTIFICATION_OVERHEAD = 24
        const val MIN_NOTIFICATION_CHUNK = 128
        const val REQUEST_ID_MASK = 0xFFFF
        const val LIMITED_UI_SERVICE = 86
        const val DISTANCE_CALIBRATION = 12
        const val CALIBRATION_ID = 1
        const val CALIBRATION_DISTANCE = 3
        val SKIPPED_SUBTYPES = setOf(FileKind.Sleep.subType, FileKind.HrvStatus.subType)
        // Sleep and HRV files are left on the watch on purpose: the app does not track either.
        val SYNCED_KINDS = setOf(FileKind.Activity, FileKind.Monitor, FileKind.Metrics)
    }
}
