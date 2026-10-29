package app.pulse.core.watch.fit

import org.junit.Assert.assertTrue
import org.junit.Test

class FitParserTest {
    @Test
    fun parsesMonitoringSample() {
        val bytes = javaClass.classLoader!!.getResourceAsStream("monitor_sample.fit")!!.readBytes()
        val messages = FitParser.parse(bytes)
        assertTrue(messages.isNotEmpty())
        messages.groupBy { it.globalNumber }.toSortedMap().forEach { (number, group) ->
            println("FITDUMP global=$number count=${group.size}")
            val fieldNumbers = group.flatMap { it.fields.keys }.toSortedSet()
            fieldNumbers.forEach { f ->
                val longs = group.mapNotNull { it.long(f) }
                if (longs.isNotEmpty()) {
                    println("FITDUMP   f$f n=${longs.size} min=${longs.min()} max=${longs.max()} distinct=${longs.toSet().size}")
                }
            }
        }
        println("FITDUMP --- message 55 rows")
        messages.filter { it.globalNumber == 55 }.take(14).forEach { m ->
            println("FITDUMP   " + m.fields.entries.sortedBy { it.key }.joinToString(" ") { (k, v) -> "$k=" + if (v is LongArray) v.toList() else v })
        }
        println("FITDUMP --- message 227 rows")
        messages.filter { it.globalNumber == 227 }.filterIndexed { i, _ -> i % 40 == 0 }.forEach { m ->
            println("FITDUMP   " + m.fields.entries.sortedBy { it.key }.joinToString(" ") { (k, v) -> "$k=" + if (v is LongArray) v.toList() else v })
        }
    }
}
