package app.pulse.core.watch.protocol

/** CRC-16 used by Garmin FIT files and the GFDI transport. */
internal object Crc {
    private val table = intArrayOf(
        0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
        0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400,
    )

    fun compute(data: ByteArray, offset: Int = 0, length: Int = data.size - offset, seed: Int = 0): Int {
        var crc = seed
        for (i in offset until offset + length) {
            val b = data[i].toInt()
            crc = ((crc shr 4) and 0x0FFF) xor table[crc and 0x0F] xor table[b and 0x0F]
            crc = ((crc shr 4) and 0x0FFF) xor table[crc and 0x0F] xor table[(b shr 4) and 0x0F]
        }
        return crc and 0xFFFF
    }
}
