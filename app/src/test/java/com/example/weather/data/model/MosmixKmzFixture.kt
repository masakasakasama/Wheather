package com.example.weather.data.model

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A MOSMIX_L station file in miniature. */
internal fun mosmixKmz(
    issuedAtMillis: Long,
    times: List<Long>,
    elements: Map<String, String>,
    padding: String = "",
): ByteArray {
    val steps = times.joinToString("") { "<dwd:TimeStep>${Instant.ofEpochMilli(it)}</dwd:TimeStep>" }
    val forecasts = elements.entries.joinToString("") { (name, values) ->
        """<dwd:Forecast dwd:elementName="$name"><dwd:value>  $values </dwd:value></dwd:Forecast>"""
    }
    val kml = """<?xml version="1.0" encoding="ISO-8859-1" standalone="yes"?>
        <kml:kml xmlns:dwd="https://opendata.dwd.de/x" xmlns:kml="http://www.opengis.net/kml/2.2">
        <kml:Document><kml:ExtendedData><dwd:ProductDefinition>
        <dwd:IssueTime>${Instant.ofEpochMilli(issuedAtMillis)}</dwd:IssueTime>
        <dwd:ForecastTimeSteps>$steps</dwd:ForecastTimeSteps>
        </dwd:ProductDefinition></kml:ExtendedData>
        <kml:Placemark><kml:description>MÜNCHEN</kml:description>
        <kml:ExtendedData>$forecasts</kml:ExtendedData></kml:Placemark>$padding</kml:Document></kml:kml>"""
    return zipped("MOSMIX_L.kml", kml.toByteArray(Charsets.ISO_8859_1))
}

internal fun zipped(name: String, content: ByteArray): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(content)
        zip.closeEntry()
    }
    return bytes.toByteArray()
}
