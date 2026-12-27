package com.example.weather.data.model

import java.time.LocalDateTime
import java.time.ZoneId

internal val TokyoZone: ZoneId = ZoneId.of("Asia/Tokyo")

/** Forecast timestamps are local wall time without an offset; null when unreadable. */
internal fun parseForecastTime(value: String): LocalDateTime? = runCatching { LocalDateTime.parse(value) }.getOrNull()

internal fun zoneOrTokyo(id: String): ZoneId = runCatching { ZoneId.of(id) }.getOrDefault(TokyoZone)

internal fun LocalDateTime.startOfHour(): LocalDateTime = withMinute(0).withSecond(0).withNano(0)
