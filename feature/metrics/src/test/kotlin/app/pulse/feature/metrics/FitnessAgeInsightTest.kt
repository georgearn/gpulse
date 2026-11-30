package app.pulse.feature.metrics

import app.pulse.core.model.FitnessAge
import app.pulse.core.model.FitnessAgeFactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FitnessAgeInsightTest {
    private fun reading(day: Int, age: Double, vararg factors: FitnessAgeFactor) =
        FitnessAge(LocalDate.of(2026, 11, day), age, 32, 25.0, null, factors.toList())

    @Test
    fun `needs two readings`() {
        assertNull(fitnessAgeChange(listOf(reading(1, 32.0))))
    }

    @Test
    fun `less vigorous time is a cost that rose`() {
        val before = reading(1, 31.0, FitnessAgeFactor("vigorousMinutesAvg", 31.0, 75.0, 29.5))
        val now = reading(8, 31.9, FitnessAgeFactor("vigorousMinutesAvg", 19.0, 75.0, 29.5))
        val change = fitnessAgeChange(listOf(before, now))!!
        val driver = change.drivers.single()
        assertEquals("vigorousMinutesAvg", driver.key)
        assertEquals(0.9, driver.effect, 0.001)
        assertEquals(0.9, change.delta, 0.001)
        assertEquals(0.0, change.other, 0.001)
    }

    @Test
    fun `an improvement is negative and the rest is other`() {
        val before = reading(1, 32.0, FitnessAgeFactor("rhr", 70.0, 65.0, 31.0), FitnessAgeFactor("bmi", 27.0, 21.0, 29.0))
        val now = reading(8, 31.0, FitnessAgeFactor("rhr", 66.0, 65.0, 30.9), FitnessAgeFactor("bmi", 27.0, 21.0, 28.5))
        val change = fitnessAgeChange(listOf(now, before))!!
        assertTrue(change.drivers.first { it.key == "rhr" }.effect < 0)
        assertEquals(-1.0, change.delta, 0.001)
        assertEquals(change.delta, change.drivers.sumOf { it.effect } + change.other, 0.001)
    }
}
