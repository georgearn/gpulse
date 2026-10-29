package app.pulse.core.watch.protocol

import java.io.ByteArrayOutputStream

/** Just enough protobuf for the watch's settings service: varints, length-delimited fields and floats. */
internal class PbWriter {
    private val out = ByteArrayOutputStream()

    fun uint(field: Int, value: Long): PbWriter = apply {
        tag(field, WIRE_VARINT)
        varint(value)
    }

    fun uint(field: Int, value: Int): PbWriter = uint(field, value.toLong() and UNSIGNED_INT)

    /** Negative int32 values go out as 10-byte varints, as protobuf specifies. */
    fun int(field: Int, value: Int): PbWriter = uint(field, value.toLong())

    fun bool(field: Int, value: Boolean): PbWriter = uint(field, if (value) 1L else 0L)

    fun float(field: Int, value: Float): PbWriter = apply {
        tag(field, WIRE_FIXED32)
        val bits = java.lang.Float.floatToIntBits(value)
        repeat(FLOAT_BYTES) { out.write((bits ushr (it * BYTE_BITS)) and BYTE_MASK) }
    }

    fun string(field: Int, value: String): PbWriter = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun bytes(field: Int, value: ByteArray): PbWriter = apply {
        tag(field, WIRE_LENGTH)
        varint(value.size.toLong())
        out.write(value)
    }

    fun message(field: Int, build: PbWriter.() -> Unit): PbWriter = bytes(field, PbWriter().apply(build).toByteArray())

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun tag(field: Int, wire: Int) = varint(((field shl TAG_SHIFT) or wire).toLong())

    private fun varint(value: Long) {
        var remaining = value
        while (true) {
            if (remaining and LOW_BITS.inv() == 0L) {
                out.write(remaining.toInt())
                return
            }
            out.write(((remaining and LOW_BITS) or VARINT_MORE).toInt())
            remaining = remaining ushr VARINT_BITS
        }
    }

    private companion object {
        const val WIRE_VARINT = 0
        const val WIRE_FIXED32 = 5
        const val WIRE_LENGTH = 2
        const val TAG_SHIFT = 3
        const val LOW_BITS = 0x7FL
        const val VARINT_MORE = 0x80L
        const val VARINT_BITS = 7
        const val UNSIGNED_INT = 0xFFFFFFFFL
        const val FLOAT_BYTES = 4
        const val BYTE_BITS = 8
        const val BYTE_MASK = 0xFF
    }
}

/** One decoded protobuf message: every field kept in order so repeated fields work. */
internal class PbMessage(private val entries: List<Entry>) {
    class Entry(val field: Int, val varint: Long, val bytes: ByteArray?, val fixed32: Int)

    fun long(field: Int): Long? = entries.firstOrNull { it.field == field && it.bytes == null }?.varint

    fun int(field: Int): Int? = long(field)?.toInt()

    fun bool(field: Int): Boolean? = long(field)?.let { it != 0L }

    fun float(field: Int): Float? =
        entries.firstOrNull { it.field == field && it.bytes == null }?.let { java.lang.Float.intBitsToFloat(it.fixed32) }

    fun string(field: Int): String? = entries.firstOrNull { it.field == field && it.bytes != null }?.bytes?.toString(Charsets.UTF_8)

    fun bytes(field: Int): ByteArray? = entries.firstOrNull { it.field == field && it.bytes != null }?.bytes

    fun message(field: Int): PbMessage? = bytes(field)?.let(::parse)

    fun messages(field: Int): List<PbMessage> = entries.filter { it.field == field && it.bytes != null }.map { parse(it.bytes!!) }

    fun strings(field: Int): List<String> = entries.filter { it.field == field && it.bytes != null }.map { it.bytes!!.toString(Charsets.UTF_8) }

    fun longs(field: Int): List<Long> = entries.filter { it.field == field && it.bytes == null }.map { it.varint }

    fun has(field: Int): Boolean = entries.any { it.field == field }

    companion object {
        fun parse(data: ByteArray): PbMessage {
            val entries = ArrayList<Entry>()
            var pos = 0
            fun varint(): Long {
                var value = 0L
                var shift = 0
                while (pos < data.size) {
                    val b = data[pos++].toInt() and 0xFF
                    value = value or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) return value
                    shift += 7
                }
                return value
            }
            while (pos < data.size) {
                val tag = varint().toInt()
                val field = tag ushr 3
                when (tag and 7) {
                    0 -> entries += Entry(field, varint(), null, 0)
                    1 -> pos += 8
                    2 -> {
                        val length = varint().toInt().coerceIn(0, data.size - pos)
                        entries += Entry(field, 0, data.copyOfRange(pos, pos + length), 0)
                        pos += length
                    }
                    5 -> {
                        if (pos + 4 > data.size) return PbMessage(entries)
                        var bits = 0
                        repeat(4) { bits = bits or ((data[pos + it].toInt() and 0xFF) shl (it * 8)) }
                        entries += Entry(field, bits.toLong(), null, bits)
                        pos += 4
                    }
                    else -> return PbMessage(entries)
                }
            }
            return PbMessage(entries)
        }
    }
}
