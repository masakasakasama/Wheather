package com.example.weather.data.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// Lenient readers: an unexpected shape is null, never an exception.
internal fun JsonElement.obj() = this as? JsonObject
internal fun JsonElement.text() = (this as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.string(key: String) = get(key)?.text()
internal fun JsonObject.array(key: String) = get(key) as? JsonArray
