package app.pulse.core.watch.protocol

import java.io.ByteArrayOutputStream

internal class ByteReader(private val data: ByteArray, private var position: Int = 0, private val limit: Int = data.size) {
    val remaining: Int get() = limit - position

    fun u8(): Int = data[position++].toInt() and 0xFF

    fun u16(): Int = u8() or (u8() shl 8)

    fun u32(): Long = (u16().toLong()) or (u16().toLong() shl 16)

    fun i32(): Int = u32().toInt()

    fun bytes(count: Int): ByteArray = data.copyOfRange(position, position + count).also { position += count }

    fun rest(): ByteArray = bytes(remaining)

    fun string(): String {
        val length = u8()
        return String(bytes(length), Charsets.UTF_8)
    }

    /** UTF-8 text up to a zero byte or the end of the data, or null when nothing is left. */
    fun nullTerminatedText(): String? {
        if (remaining <= 0) return null
        var end = position
        while (end < limit && data[end].toInt() != 0) end++
        return String(data, position, end - position, Charsets.UTF_8).also { position = minOf(limit, end + 1) }
    }

    fun skip(count: Int) {
        position += count
    }
}

internal class ByteWriter {
    private val out = ByteArrayOutputStream()

    fun u8(value: Int) = apply { out.write(value and 0xFF) }

    fun u16(value: Int) = apply { u8(value); u8(value shr 8) }

    fun u32(value: Long) = apply { u16(value.toInt()); u16((value shr 16).toInt()) }

    fun bytes(value: ByteArray) = apply { out.write(value) }

    fun string(value: String) = apply {
        val encoded = value.toByteArray(Charsets.UTF_8).take(MAX_STRING).toByteArray()
        u8(encoded.size)
        bytes(encoded)
    }

    fun toByteArray(): ByteArray = out.toByteArray()

    private companion object {
        const val MAX_STRING = 255
    }
}
