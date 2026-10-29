package app.pulse.core.watch.fit

/** One decoded FIT data message: global message number plus field values keyed by field number. */
class FitMessage(val globalNumber: Int, val fields: Map<Int, Any>) {
    fun long(field: Int): Long? = when (val value = fields[field]) {
        is Long -> value
        is LongArray -> value.firstOrNull()
        else -> null
    }

    fun int(field: Int): Int? = long(field)?.toInt()

    fun double(field: Int): Double? = when (val value = fields[field]) {
        is Double -> value
        is Long -> value.toDouble()
        else -> null
    }

    fun text(field: Int): String? = fields[field] as? String

    fun array(field: Int): LongArray? = fields[field] as? LongArray

    /** Seconds since the Garmin epoch (1989-12-31T00:00Z), the FIT timestamp field. */
    val timestamp: Long? get() = long(FIELD_TIMESTAMP)

    companion object {
        const val FIELD_TIMESTAMP = 253
    }
}

/** Minimal FIT decoder: definitions, compressed timestamps, all base types; developer fields are skipped. */
object FitParser {

    fun parse(bytes: ByteArray): List<FitMessage> {
        if (bytes.size < MIN_HEADER) return emptyList()
        val headerSize = bytes[0].toInt() and 0xFF
        if (headerSize < MIN_HEADER || bytes.size < headerSize) return emptyList()
        val dataSize = readUnsigned(bytes, 4, 4, littleEndian = true).toInt()
        val end = minOf(bytes.size, headerSize + dataSize)
        val definitions = arrayOfNulls<Definition>(LOCAL_TYPES)
        val messages = ArrayList<FitMessage>()
        var position = headerSize
        var lastTimestamp = 0L
        while (position < end) {
            val header = bytes[position++].toInt() and 0xFF
            if (header and COMPRESSED_FLAG != 0) {
                val definition = definitions[(header shr 5) and 0x03] ?: break
                val offset = (header and 0x1F).toLong()
                var timestamp = (lastTimestamp and 0x1FL.inv()) + offset
                if (offset < (lastTimestamp and 0x1F)) timestamp += 0x20
                lastTimestamp = timestamp
                val parsed = readData(bytes, position, definition) ?: break
                position = parsed.second
                messages += FitMessage(definition.global, parsed.first + (FitMessage.FIELD_TIMESTAMP to timestamp))
            } else if (header and DEFINITION_FLAG != 0) {
                val hasDeveloper = header and DEVELOPER_FLAG != 0
                val parsed = readDefinition(bytes, position, hasDeveloper) ?: break
                definitions[header and 0x0F] = parsed.first
                position = parsed.second
            } else {
                val definition = definitions[header and 0x0F] ?: break
                val parsed = readData(bytes, position, definition) ?: break
                position = parsed.second
                val message = FitMessage(definition.global, parsed.first)
                message.timestamp?.let { lastTimestamp = it }
                messages += message
            }
        }
        return messages
    }

    private class FieldDef(val number: Int, val size: Int, val baseType: Int)

    private class Definition(
        val global: Int,
        val littleEndian: Boolean,
        val fields: List<FieldDef>,
        val developerBytes: Int,
    )

    private fun readDefinition(bytes: ByteArray, start: Int, hasDeveloper: Boolean): Pair<Definition, Int>? {
        var p = start
        if (p + DEFINITION_FIXED > bytes.size) return null
        p++ // reserved
        val littleEndian = bytes[p++].toInt() == 0
        val global = readUnsigned(bytes, p, 2, littleEndian).toInt()
        p += 2
        val count = bytes[p++].toInt() and 0xFF
        if (p + count * 3 > bytes.size) return null
        val fields = ArrayList<FieldDef>(count)
        repeat(count) {
            fields += FieldDef(bytes[p].toInt() and 0xFF, bytes[p + 1].toInt() and 0xFF, bytes[p + 2].toInt() and 0x1F)
            p += 3
        }
        var developerBytes = 0
        if (hasDeveloper) {
            if (p >= bytes.size) return null
            val developerCount = bytes[p++].toInt() and 0xFF
            if (p + developerCount * 3 > bytes.size) return null
            repeat(developerCount) {
                developerBytes += bytes[p + 1].toInt() and 0xFF
                p += 3
            }
        }
        return Definition(global, littleEndian, fields, developerBytes) to p
    }

    private fun readData(bytes: ByteArray, start: Int, definition: Definition): Pair<Map<Int, Any>, Int>? {
        var p = start
        val values = HashMap<Int, Any>(definition.fields.size * 2)
        for (field in definition.fields) {
            if (p + field.size > bytes.size) return null
            decode(bytes, p, field, definition.littleEndian)?.let { values[field.number] = it }
            p += field.size
        }
        p += definition.developerBytes
        return if (p > bytes.size) null else values to p
    }

    private fun decode(bytes: ByteArray, offset: Int, field: FieldDef, littleEndian: Boolean): Any? {
        val type = baseTypes[field.baseType] ?: return null
        if (type.kind == Kind.Text) {
            var length = 0
            while (length < field.size && bytes[offset + length].toInt() != 0) length++
            return if (length == 0) null else String(bytes, offset, length, Charsets.UTF_8)
        }
        if (field.size < type.size) return null
        val count = field.size / type.size
        val decoded = ArrayList<Long>(count)
        for (index in 0 until count) {
            val raw = readUnsigned(bytes, offset + index * type.size, type.size, littleEndian)
            if (raw == type.invalid) continue
            decoded += if (type.kind == Kind.Signed) signExtend(raw, type.size) else raw
        }
        if (decoded.isEmpty()) return null
        if (type.kind == Kind.Float32 && count == 1) return Float.fromBits(decoded[0].toInt()).toDouble()
        return if (count == 1) decoded[0] else decoded.toLongArray()
    }

    private fun signExtend(raw: Long, size: Int): Long {
        val shift = 64 - size * 8
        return (raw shl shift) shr shift
    }

    private fun readUnsigned(bytes: ByteArray, offset: Int, size: Int, littleEndian: Boolean): Long {
        var value = 0L
        if (littleEndian) {
            for (i in size - 1 downTo 0) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        } else {
            for (i in 0 until size) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        }
        return value
    }

    private enum class Kind { Unsigned, Signed, Float32, Text }

    private class BaseType(val size: Int, val kind: Kind, val invalid: Long)

    private val baseTypes = mapOf(
        0x00 to BaseType(1, Kind.Unsigned, 0xFF),
        0x01 to BaseType(1, Kind.Signed, 0x7F),
        0x02 to BaseType(1, Kind.Unsigned, 0xFF),
        0x03 to BaseType(2, Kind.Signed, 0x7FFF),
        0x04 to BaseType(2, Kind.Unsigned, 0xFFFF),
        0x05 to BaseType(4, Kind.Signed, 0x7FFFFFFFL),
        0x06 to BaseType(4, Kind.Unsigned, 0xFFFFFFFFL),
        0x07 to BaseType(1, Kind.Text, 0),
        0x08 to BaseType(4, Kind.Float32, 0xFFFFFFFFL),
        0x0A to BaseType(1, Kind.Unsigned, 0),
        0x0B to BaseType(2, Kind.Unsigned, 0),
        0x0C to BaseType(4, Kind.Unsigned, 0),
        0x0D to BaseType(1, Kind.Unsigned, 0xFF),
    )

    private const val MIN_HEADER = 12
    private const val LOCAL_TYPES = 16
    private const val DEFINITION_FIXED = 5
    private const val COMPRESSED_FLAG = 0x80
    private const val DEFINITION_FLAG = 0x40
    private const val DEVELOPER_FLAG = 0x20
}
