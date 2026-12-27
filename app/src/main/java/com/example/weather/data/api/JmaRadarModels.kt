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
)
