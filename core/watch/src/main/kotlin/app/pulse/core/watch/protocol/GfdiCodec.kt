package app.pulse.core.watch.protocol

internal object MessageType {
    const val RESPONSE = 5000
    const val DOWNLOAD_REQUEST = 5002
    const val FILE_TRANSFER_DATA = 5004
    const val SET_FILE_FLAG = 5008
    const val DEVICE_INFORMATION = 5024
    const val NOTIFICATION_UPDATE = 5033
    const val NOTIFICATION_CONTROL = 5034
    const val NOTIFICATION_DATA = 5035
    const val NOTIFICATION_SUBSCRIPTION = 5036
    /** The watch telling the phone it has data to hand over (the original app's "5037 sync request"). */
    const val SYNC_REQUEST = 5037
    /** The watch asking the phone to ring (payload: seconds to keep going) and to stop. */
    const val FIND_MY_PHONE_REQUEST = 5039
    const val FIND_MY_PHONE_CANCEL = 5040
    /** Chooses which files the watch's directory lists: 0 everything, 1 the default (hides files already synced), 3 only pending uploads. */
    const val DIRECTORY_FILTER = 5007
    /** Sets flags on one file of the watch's directory; the original app and Gadgetbridge archive a file once it is safely stored. */
    const val SET_FILE_FLAG = 5008
    /** The watch asking for weather: format, latitude and longitude in semicircles, hours of forecast. */
    const val WEATHER_REQUEST = 5014
    /** FIT record layout and FIT data records, the two messages weather is delivered in. */
    const val FIT_DEFINITION = 5011
    const val FIT_DATA = 5012
    const val SYSTEM_EVENT = 5030
    const val SUPPORTED_FILE_TYPES = 5031
    const val PROTOBUF_REQUEST = 5043
    const val PROTOBUF_RESPONSE = 5044
    const val CONFIGURATION = 5050
    const val CURRENT_TIME_REQUEST = 5052
    const val AUTH_NEGOTIATION = 5101
}

internal object Status {
    const val ACK = 0
    const val NAK = 1
    const val UNSUPPORTED = 2
}

internal class GfdiPacket(val type: Int, val payload: ByteArray)

/** Packet layout: length (u16, includes CRC), type (u16), payload, CRC-16 (u16), all little endian. */
internal object GfdiCodec {
    fun encode(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val total = HEADER_SIZE + payload.size + CRC_SIZE
        val body = ByteWriter().u16(total).u16(type).bytes(payload).toByteArray()
        val crc = Crc.compute(body)
        return ByteWriter().bytes(body).u16(crc).toByteArray()
    }

    fun decode(frame: ByteArray): GfdiPacket? {
        if (frame.size < HEADER_SIZE + CRC_SIZE) return null
        val reader = ByteReader(frame)
        val length = reader.u16()
        if (length != frame.size) return null
        val rawType = reader.u16()
        val type = if (rawType and COMPRESSED_FLAG != 0) (rawType and TYPE_MASK) + MessageType.RESPONSE else rawType
        val expected = Crc.compute(frame, 0, frame.size - CRC_SIZE)
        val actual = ByteReader(frame, frame.size - CRC_SIZE).u16()
        if (expected != actual) return null
        return GfdiPacket(type, frame.copyOfRange(HEADER_SIZE, frame.size - CRC_SIZE))
    }

    private const val COMPRESSED_FLAG = 0x8000
    private const val TYPE_MASK = 0xFF
    private const val HEADER_SIZE = 4
    private const val CRC_SIZE = 2
}

internal object GfdiMessages {
    fun ack(originalType: Int, status: Int = Status.ACK, extra: ByteArray = ByteArray(0)): ByteArray =
        GfdiCodec.encode(MessageType.RESPONSE, ByteWriter().u16(originalType).u8(status).bytes(extra).toByteArray())

    fun deviceInformationReply(bluetoothName: String, manufacturer: String, device: String, watchProtocol: Int): ByteArray {
        val extra = ByteWriter()
            .u16(OUR_PROTOCOL_VERSION).u16(UNKNOWN_16).u32(UNKNOWN_32).u16(OUR_SOFTWARE_VERSION).u16(UNKNOWN_16)
            .string(bluetoothName).string(manufacturer).string(device)
            .u8(if (watchProtocol / 100 == 1) 1 else 0)
            .toByteArray()
        return ack(MessageType.DEVICE_INFORMATION, Status.ACK, extra)
    }

    fun configuration(): ByteArray =
        GfdiCodec.encode(MessageType.CONFIGURATION, ByteWriter().u8(CAPABILITY_BYTES).bytes(ByteArray(CAPABILITY_BYTES) { 0xFF.toByte() }).toByteArray())

    fun systemEvent(eventType: Int, value: Int = 0): ByteArray =
        GfdiCodec.encode(MessageType.SYSTEM_EVENT, ByteWriter().u8(eventType).u8(value).toByteArray())

    fun supportedFileTypesRequest(): ByteArray = GfdiCodec.encode(MessageType.SUPPORTED_FILE_TYPES)

    /** Marks a stored file as archived: the watch treats it as synced, closes it out and may free its space. */
    fun archiveFile(fileIndex: Int): ByteArray =
        GfdiCodec.encode(MessageType.SET_FILE_FLAG, ByteWriter().u16(fileIndex).u8(FILE_FLAG_ARCHIVE).toByteArray())

    fun downloadRequest(fileIndex: Int, dataOffset: Long = 0, crcSeed: Int = 0, dataSize: Long = 0): ByteArray =
        GfdiCodec.encode(
            MessageType.DOWNLOAD_REQUEST,
            ByteWriter().u16(fileIndex).u32(dataOffset).u8(REQUEST_NEW).u16(crcSeed).u32(dataSize).toByteArray(),
        )

    fun fileChunkAck(offset: Long): ByteArray =
        ack(MessageType.FILE_TRANSFER_DATA, Status.ACK, ByteWriter().u8(TRANSFER_OK).u32(offset).toByteArray())

    /** PROTOBUF_REQUEST: request id, offset, total length, chunk length, then the protobuf bytes (a single chunk here). */
    fun protobufRequest(requestId: Int, data: ByteArray): ByteArray = GfdiCodec.encode(
        MessageType.PROTOBUF_REQUEST,
        ByteWriter().u16(requestId).u32(0).u32(data.size.toLong()).u32(data.size.toLong()).bytes(data).toByteArray(),
    )

    /** Our answer to a protobuf request the watch started: same request id, sent as a response message. */
    fun protobufResponse(requestId: Int, data: ByteArray): ByteArray = GfdiCodec.encode(
        MessageType.PROTOBUF_RESPONSE,
        ByteWriter().u16(requestId).u32(0).u32(data.size.toLong()).u32(data.size.toLong()).bytes(data).toByteArray(),
    )

    /** One piece of a long answer: the same request id on every piece, with where this piece starts and the full length. */
    fun protobufResponseChunk(requestId: Int, offset: Int, total: Int, data: ByteArray): ByteArray = GfdiCodec.encode(
        MessageType.PROTOBUF_RESPONSE,
        ByteWriter().u16(requestId).u32(offset.toLong()).u32(total.toLong()).u32(data.size.toLong()).bytes(data).toByteArray(),
    )

    /** Answer to the watch's subscribe/unsubscribe request: response (0 = success), the intent echoed, feature flags. */
    fun subscriptionReply(subscribe: Boolean): ByteArray =
        ack(MessageType.NOTIFICATION_SUBSCRIPTION, Status.ACK, byteArrayOf(0, if (subscribe) 1 else 0, 0))

    fun protobufAck(originalType: Int, requestId: Int, offset: Long): ByteArray =
        ack(originalType, Status.ACK, ByteWriter().u16(requestId).u32(offset).u8(0).u8(0).toByteArray())

    fun currentTimeReply(referenceId: Long, garminTimestamp: Long, utcOffsetSeconds: Int): ByteArray {
        val extra = ByteWriter().u32(referenceId).u32(garminTimestamp).u32(utcOffsetSeconds.toLong() and MASK_32).u32(0).u32(0).toByteArray()
        return ack(MessageType.CURRENT_TIME_REQUEST, Status.ACK, extra)
    }

    const val SYNC_COMPLETE = 0
    const val SYNC_READY = 8

    private const val OUR_PROTOCOL_VERSION = 150
    private const val OUR_SOFTWARE_VERSION = 7791
    private const val UNKNOWN_16 = 0xFFFF
    private const val UNKNOWN_32 = 0xFFFFFFFFL
    // The original advertises every capability its handlers register, up to number 129 for the limited UI service (the
    // treadmill calibration prompt and the fitness age alerts). Thirteen bytes stopped at 103, so the watch never sent those.
    private const val CAPABILITY_BYTES = 20
    private const val REQUEST_NEW = 1
    private const val FILE_FLAG_ARCHIVE = 0x10
    private const val TRANSFER_OK = 0
    private const val MASK_32 = 0xFFFFFFFFL
}
