package app.pulse.core.watch.protocol

import java.io.ByteArrayOutputStream

/**
 * COBS framing as used by Garmin: every frame is 0x00, COBS-encoded bytes, 0x00.
 */
internal object Cobs {
    fun encode(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size + data.size / MAX_BLOCK + FRAME_OVERHEAD)
        out.write(0)
        var start = 0
        while (true) {
            var end = start
            while (end < data.size && data[end].toInt() != 0 && end - start < MAX_BLOCK) end++
            val length = end - start
            out.write(length + 1)
            out.write(data, start, length)
            if (length == MAX_BLOCK) {
                start = end
                if (end >= data.size) break
                continue
            }
            if (end >= data.size) break
            start = end + 1
            if (start == data.size) {
                out.write(1)
                break
            }
        }
        out.write(0)
        return out.toByteArray()
    }

    /** Decodes the bytes between the two delimiters of one frame. Returns null on malformed input. */
    fun decodeFrame(encoded: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream(encoded.size)
        var position = 0
        while (position < encoded.size) {
            val code = encoded[position].toInt() and 0xFF
            if (code == 0) return null
            val length = code - 1
            if (position + 1 + length > encoded.size) return null
            out.write(encoded, position + 1, length)
            position += 1 + length
            if (code != 0xFF && position < encoded.size) out.write(0)
        }
        return out.toByteArray()
    }

    private const val MAX_BLOCK = 0xFE
    private const val FRAME_OVERHEAD = 4
}

/** Collects notification fragments and yields complete decoded frames. */
internal class CobsFrameReader {
    private val buffer = ByteArrayOutputStream()

    fun feed(fragment: ByteArray): List<ByteArray> {
        buffer.write(fragment)
        val frames = mutableListOf<ByteArray>()
        var bytes = buffer.toByteArray()
        while (true) {
            val start = bytes.indexOfFirst { it.toInt() != 0 }
            if (start < 0) {
                bytes = ByteArray(0)
                break
            }
            val end = (start until bytes.size).firstOrNull { bytes[it].toInt() == 0 } ?: break
            Cobs.decodeFrame(bytes.copyOfRange(start, end))?.let { frames += it }
            bytes = bytes.copyOfRange(end, bytes.size)
        }
        buffer.reset()
        buffer.write(bytes)
        return frames
    }

    fun reset() = buffer.reset()
}
