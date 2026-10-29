package app.pulse.core.watch.fit

import java.time.Instant
import java.util.Locale

/** A GPS workout as a GPX 1.1 file, which other apps and sites read. Points without a position are left out. */
object GpxWriter {
    fun write(activity: ParsedActivity, name: String): String? {
        val points = activity.records.filter { it.latitude != null && it.longitude != null }
        if (points.size < 2) return null
        val out = StringBuilder()
        out.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        out.append("""<gpx version="1.1" creator="GPulse" xmlns="http://www.topografix.com/GPX/1/1" """)
        out.append("""xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">""").append('\n')
        out.append("<metadata><time>").append(Instant.ofEpochSecond(activity.startEpochSeconds)).append("</time></metadata>\n")
        out.append("<trk><name>").append(escape(name)).append("</name><trkseg>\n")
        for (point in points) {
            out.append(String.format(Locale.US, """<trkpt lat="%.7f" lon="%.7f">""", point.latitude!!, point.longitude!!))
            point.altitudeMeters?.let { out.append(String.format(Locale.US, "<ele>%.1f</ele>", it)) }
            out.append("<time>").append(Instant.ofEpochSecond(point.epochSeconds)).append("</time>")
            point.heartRate?.let { out.append("<extensions><gpxtpx:TrackPointExtension><gpxtpx:hr>").append(it).append("</gpxtpx:hr></gpxtpx:TrackPointExtension></extensions>") }
            out.append("</trkpt>\n")
        }
        out.append("</trkseg></trk></gpx>\n")
        return out.toString()
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
