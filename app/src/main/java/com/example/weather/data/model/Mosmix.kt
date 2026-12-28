package com.example.weather.data.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.time.Instant
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

private const val MAX_KML_BYTES = 4 * 1024 * 1024
private const val MAX_ISSUE_AGE_MILLIS = 18 * 60 * 60 * 1000L
private const val KELVIN_OFFSET = 273.15
private val NeededElements = setOf("TTT", "RR1c", "R101", "ww", "N")

/**
 * One MOSMIX time step. The temperature is the value at that time; rain amount and chance
 * are for the PRECEDING hour.
 */
internal data class MosmixStep(
    val temperatureC: Double? = null,
    val rainMm: Double? = null,
    /** Chance of more than 0.1 mm (R101). wwP is deliberately not read: it is far too high. */
    val rainChancePercent: Double? = null,
    val weatherCode: Int? = null,
    val cloudPercent: Double? = null,
)

/** DWD's statistically corrected forecast for one station, keyed by time in epoch milliseconds. */
internal data class MosmixForecast(val issuedAtMillis: Long, val steps: Map<Long, MosmixStep>) {
    fun isRecent(nowMillis: Long): Boolean = nowMillis - issuedAtMillis <= MAX_ISSUE_AGE_MILLIS
}

/** Reads a MOSMIX_L station file (a zip holding one KML). Throws when it is unusable. */
internal fun parseMosmixKmz(bytes: ByteArray): MosmixForecast {
    val kml = unzipKml(bytes)
    // MOSMIX has no DTD. Refusing one keeps entity expansion out on every XML parser.
    if (String(kml, Charsets.ISO_8859_1).contains("<!DOCTYPE")) throw IOException("MOSMIX file had a DTD")
    val handler = MosmixHandler()
    val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
    factory.newSAXParser().parse(ByteArrayInputStream(kml), handler)
    return handler.result()
}

private fun unzipKml(bytes: ByteArray): ByteArray = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
    generateSequence { zip.nextEntry }.firstOrNull { it.name.endsWith(".kml") }
        ?: throw IOException("MOSMIX file held no KML")
    zip.readCapped(MAX_KML_BYTES)
}

private fun InputStream.readCapped(limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return output.toByteArray()
        if (output.size() + count > limit) throw IOException("MOSMIX file was too large")
        output.write(buffer, 0, count)
    }
}

private class MosmixHandler : DefaultHandler() {
    private var issuedAtMillis: Long? = null
    private val times = mutableListOf<Long>()
    private val elements = mutableMapOf<String, List<Double?>>()
    private var element: String? = null
    private var text: StringBuilder? = null

    override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))

    override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes) {
        when (localName) {
            "Forecast" -> element = (0 until attributes.length)
                .firstOrNull { attributes.getLocalName(it) == "elementName" }
                ?.let(attributes::getValue)
            "IssueTime", "TimeStep" -> text = StringBuilder()
            "value" -> if (element in NeededElements) text = StringBuilder()
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        text?.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String, qName: String?) {
        val content = text?.toString()?.trim() ?: return
        when (localName) {
            "IssueTime" -> issuedAtMillis = Instant.parse(content).toEpochMilli()
            "TimeStep" -> times += Instant.parse(content).toEpochMilli()
            "value" -> element?.let { name ->
                elements[name] = content.split(Regex("\\s+")).map { it.toDoubleOrNull() }
            }
        }
        text = null
    }

    fun result(): MosmixForecast {
        val issuedAt = issuedAtMillis ?: throw IOException("MOSMIX issue time was missing")
        if (times.isEmpty()) throw IOException("MOSMIX time steps were missing")
        // A list of another length cannot be matched to the times.
        val usable = elements.filterValues { it.size == times.size }
        fun value(name: String, index: Int): Double? = usable[name]?.get(index)?.takeIf { it.isFinite() }
        val steps = times.indices.associate { index ->
            times[index] to MosmixStep(
                temperatureC = value("TTT", index)?.minus(KELVIN_OFFSET),
                rainMm = value("RR1c", index),
                rainChancePercent = value("R101", index),
                weatherCode = value("ww", index)?.toInt(),
                cloudPercent = value("N", index),
            )
        }
        return MosmixForecast(issuedAt, steps)
    }
}
