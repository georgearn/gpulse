package app.pulse.core.watch.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CobsTest {

    private fun roundTrip(data: ByteArray) {
        val framed = Cobs.encode(data)
        assertEquals(0, framed.first().toInt())
        assertEquals(0, framed.last().toInt())
        val inner = framed.copyOfRange(1, framed.size - 1)
        assertArrayEquals(data, Cobs.decodeFrame(inner))
    }

    @Test
    fun roundTripsAssortedPayloads() {
        roundTrip(byteArrayOf(1, 2, 3))
        roundTrip(byteArrayOf(0))
        roundTrip(byteArrayOf(1, 0, 2, 0))
        roundTrip(byteArrayOf(0, 0, 0))
        roundTrip(ByteArray(254) { 7 })
        roundTrip(ByteArray(255) { 7 })
        roundTrip(ByteArray(508) { 9 })
        roundTrip(ByteArray(300) { (it % 3).toByte() })
    }

    @Test
    fun readerHandlesFragmentedFrames() {
        val a = Cobs.encode(byteArrayOf(1, 2, 0, 3))
        val b = Cobs.encode(byteArrayOf(9, 9))
        val stream = a + b
        val reader = CobsFrameReader()
        val frames = mutableListOf<ByteArray>()
        stream.toList().chunked(3).forEach { frames += reader.feed(it.toByteArray()) }
        assertEquals(2, frames.size)
        assertArrayEquals(byteArrayOf(1, 2, 0, 3), frames[0])
        assertArrayEquals(byteArrayOf(9, 9), frames[1])
    }

    @Test
    fun crcMatchesKnownFitVector() {
        val data = "123456789".toByteArray()
        assertEquals(0xBB3D, Crc.compute(data))
    }
}
