package app.pulse.core.watch.protocol

internal data class DeviceInformation(
    val protocolVersion: Int,
    val productNumber: Int,
    val unitNumber: Long,
    val softwareVersion: Int,
    val maxPacketSize: Int,
    val bluetoothName: String,
    val deviceName: String,
    val deviceModel: String,
) {
    val firmware: String get() = "%d.%02d".format(softwareVersion / 100, softwareVersion % 100)
}

internal data class StatusReply(val originalType: Int, val status: Int, val extra: ByteArray)

internal data class DownloadReply(val status: Int, val downloadStatus: Int, val fileSize: Long)

internal class ProtobufChunk(val requestId: Int, val offset: Long, val totalLength: Long, val data: ByteArray)

internal data class FileChunk(val crc: Int, val offset: Long, val data: ByteArray)

internal data class DirectoryEntry(
    val index: Int,
    val dataType: Int,
    val subType: Int,
    val fileNumber: Int,
    val size: Long,
    val garminTimestamp: Long,
) {
    val isFit: Boolean get() = dataType == FIT_DATA_TYPE

    val kind: FileKind get() = FileKind.from(dataType, subType)

    companion object {
        const val FIT_DATA_TYPE = 128
    }
}

internal enum class FileKind(val dataType: Int, val subType: Int) {
    Directory(0, 0),
    Activity(128, 4),
    Monitor(128, 32),
    Metrics(128, 44),
    Sleep(128, 49),
    HrvStatus(128, 68),
    Other(-1, -1),
    ;

    companion object {
        fun from(dataType: Int, subType: Int): FileKind =
            entries.firstOrNull { it.dataType == dataType && it.subType == subType } ?: Other
    }
}

internal object GfdiParsers {
    fun deviceInformation(payload: ByteArray): DeviceInformation {
        val reader = ByteReader(payload)
        return DeviceInformation(
            protocolVersion = reader.u16(),
            productNumber = reader.u16(),
            unitNumber = reader.u32(),
            softwareVersion = reader.u16(),
            maxPacketSize = reader.u16(),
            bluetoothName = reader.string(),
            deviceName = reader.string(),
            deviceModel = reader.string(),
        )
    }

    fun status(payload: ByteArray): StatusReply {
        val reader = ByteReader(payload)
        return StatusReply(reader.u16(), reader.u8(), reader.rest())
    }

    fun downloadReply(extra: ByteArray): DownloadReply {
        val reader = ByteReader(extra)
        return DownloadReply(status = Status.ACK, downloadStatus = reader.u8(), fileSize = reader.u32())
    }

    fun fileChunk(payload: ByteArray): FileChunk {
        val reader = ByteReader(payload)
        reader.u8()
        val crc = reader.u16()
        val offset = reader.u32()
        return FileChunk(crc, offset, reader.rest())
    }

    fun protobufChunk(payload: ByteArray): ProtobufChunk {
        val reader = ByteReader(payload)
        val requestId = reader.u16()
        val offset = reader.u32()
        val total = reader.u32()
        val length = reader.u32().toInt()
        val data = reader.rest()
        return ProtobufChunk(requestId, offset, total, data.copyOf(minOf(length, data.size)))
    }

    fun currentTimeReference(payload: ByteArray): Long = ByteReader(payload).u32()

    fun directory(data: ByteArray): List<DirectoryEntry> {
        val entries = mutableListOf<DirectoryEntry>()
        val reader = ByteReader(data)
        while (reader.remaining >= ENTRY_SIZE) {
            val index = reader.u16()
            val dataType = reader.u8()
            val subType = reader.u8()
            val number = reader.u16()
            reader.skip(2)
            val size = reader.u32()
            val timestamp = reader.u32()
            entries += DirectoryEntry(index, dataType, subType, number, size, timestamp)
        }
        return entries
    }

    private const val ENTRY_SIZE = 16
}
