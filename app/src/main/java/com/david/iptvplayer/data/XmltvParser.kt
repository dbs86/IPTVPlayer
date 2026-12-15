package com.david.iptvplayer.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/**
 * Streams an XMLTV guide and keeps only the programmes that matter: channels we actually have,
 * ending after [from] and starting before [until] (epoch seconds). Descriptions are dropped to
 * keep memory small; the focused channel's "on now" panel uses the per-channel EPG call instead.
 */
internal fun parseXmltv(
    stream: InputStream,
    wanted: Set<String>,
    from: Long,
    until: Long,
): Map<String, List<Programme>> {
    val out = HashMap<String, MutableList<Programme>>()
    val parser = Xml.newPullParser()
    parser.setInput(stream, null)

    var keep = false
    var channel = ""
    var start = 0L
    var stop = 0L
    var title: String? = null

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
            when (parser.name) {
                "programme" -> {
                    val ch = parser.getAttributeValue(null, "channel")?.trim()?.lowercase()
                    val s = parseXmltvTime(parser.getAttributeValue(null, "start"))
                    val e = parseXmltvTime(parser.getAttributeValue(null, "stop"))
                    keep = ch != null && s != null && e != null &&
                        ch in wanted && e >= from && s <= until
                    if (keep) {
                        channel = ch!!
                        start = s!!
                        stop = e!!
                    }
                    title = null
                }

                "title" -> if (keep && title == null) title = parser.nextText()
            }
        } else if (event == XmlPullParser.END_TAG && parser.name == "programme") {
            val t = title
            if (keep && !t.isNullOrBlank()) {
                val list = out.getOrPut(channel) { ArrayList() }
                if (list.size < MAX_PER_CHANNEL) list.add(Programme(t.trim(), null, start, stop))
            }
            keep = false
        }
        event = parser.next()
    }
    return out.mapValues { (_, list) -> list.sortedBy { it.start } }
}

private const val MAX_PER_CHANNEL = 60

/** XMLTV times look like "20261215140000 +0000". Returns epoch seconds. */
private fun parseXmltvTime(raw: String?): Long? {
    val s = raw?.trim() ?: return null
    if (s.length < 14) return null
    val year = s.substring(0, 4).toIntOrNull() ?: return null
    val month = s.substring(4, 6).toIntOrNull() ?: return null
    val day = s.substring(6, 8).toIntOrNull() ?: return null
    val hour = s.substring(8, 10).toIntOrNull() ?: return null
    val minute = s.substring(10, 12).toIntOrNull() ?: return null
    val second = s.substring(12, 14).toIntOrNull() ?: return null

    var offset = 0
    val tz = s.substring(14).trim()
    if (tz.length >= 5 && (tz[0] == '+' || tz[0] == '-')) {
        val oh = tz.substring(1, 3).toIntOrNull() ?: 0
        val om = tz.substring(3, 5).toIntOrNull() ?: 0
        offset = (oh * 3600 + om * 60) * (if (tz[0] == '-') -1 else 1)
    }
    return daysFromCivil(year, month, day) * 86400L + hour * 3600L + minute * 60L + second - offset
}

/** Days since 1970-01-01 for a calendar date (no java.time on API 23). */
private fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
    val y = if (m <= 2) y0 - 1 else y0
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era.toLong() * 146097 + doe - 719468
}
