package com.example.weather.data.api

import kotlinx.serialization.Serializable

@Serializable
internal data class RadarTargetTime(
    val basetime: String,
    val validtime: String,
    val elements: List<String> = emptyList(),
)

data class RadarFrame(
    val baseTime: String,
    val validTime: String,
    val tileTemplate: String,
) {
    internal fun tileUrl(zoom: Int, x: Int, y: Int): String = tileTemplate
        .replace("{z}", zoom.toString())
        .replace("{x}", x.toString())
        .replace("{y}", y.toString())
}
