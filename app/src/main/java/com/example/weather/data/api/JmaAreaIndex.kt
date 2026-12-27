package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

internal data class JmaAreaKey(val areaCode: String, val officeCode: String)
private data class Point(val lon: Double, val lat: Double)
private enum class Position { OUTSIDE, INSIDE, EDGE }

private class Ring(private val points: List<Point>) {
    private val left = points.minOf { it.lon }
    private val right = points.maxOf { it.lon }
    private val bottom = points.minOf { it.lat }
    private val top = points.maxOf { it.lat }

    fun relation(p: Point): Position {
        if (p.lon !in left..right || p.lat !in bottom..top) return Position.OUTSIDE
        var inside = false
        var a = points.last()
        for (b in points) {
            val dx = b.lon - a.lon
            val dy = b.lat - a.lat
            val cross = (p.lon - a.lon) * dy - (p.lat - a.lat) * dx
            if (abs(cross) <= 1e-10 && p.lon in minOf(a.lon, b.lon)..maxOf(a.lon, b.lon) &&
                p.lat in minOf(a.lat, b.lat)..maxOf(a.lat, b.lat)
            ) return Position.EDGE
            if ((a.lat > p.lat) != (b.lat > p.lat) && p.lon < a.lon + dx * (p.lat - a.lat) / dy) inside = !inside
            a = b
        }
        return if (inside) Position.INSIDE else Position.OUTSIDE
    }
}

private class Polygon(private val outer: Ring, private val holes: List<Ring>) {
    fun relation(p: Point): Position = when (val land = outer.relation(p)) {
        Position.OUTSIDE, Position.EDGE -> land
        Position.INSIDE -> when {
            holes.any { it.relation(p) == Position.EDGE } -> Position.EDGE
            holes.any { it.relation(p) == Position.INSIDE } -> Position.OUTSIDE
            else -> Position.INSIDE
        }
    }
}

internal class JmaAreaIndex private constructor(private val areas: List<Pair<JmaAreaKey, List<Polygon>>>) {
    fun resolve(location: WeatherLocation): JmaAreaKey? {
        val point = Point(location.longitude, location.latitude)
        val matches = mutableSetOf<JmaAreaKey>()
        for ((key, polygons) in areas) {
            for (polygon in polygons) {
                when (polygon.relation(point)) {
                    Position.EDGE -> return null  // Do not guess the side of a shared boundary.
                    Position.INSIDE -> matches.add(key)
                    Position.OUTSIDE -> Unit
                }
            }
        }
        return matches.singleOrNull()
    }

    companion object {
        fun build(features: JsonObject, offices: JsonObject): JmaAreaIndex? {
            val regionCode = Regex("[0-9]{6}")
            val mappings = offices.flatMap { (office, entries) ->
                if (!regionCode.matches(office)) emptyList() else (entries as? JsonArray).orEmpty().mapNotNull { entry ->
                    entry.obj()?.string("class10")?.takeIf(regionCode::matches)?.let { it to office }
                }
            }.groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.distinct().singleOrNull() }
            val shapes = features.array("features").orEmpty().mapNotNull { item ->
                val feature = item.obj() ?: return@mapNotNull null
                val code = feature["properties"]?.obj()?.string("code") ?: return@mapNotNull null
                val office = mappings[code] ?: return@mapNotNull null
                val geometry = feature["geometry"]?.obj() ?: return@mapNotNull null
                val coordinates = geometry.array("coordinates") ?: return@mapNotNull null
                val polygons = when (geometry.string("type")) {
                    "Polygon" -> listOf(coordinates)
                    "MultiPolygon" -> coordinates.mapNotNull { it as? JsonArray }
                    else -> emptyList()
                }.mapNotNull(::readPolygon)
                if (polygons.isEmpty()) null else JmaAreaKey(code, office) to polygons
            }
            return shapes.takeIf { it.isNotEmpty() }?.let(::JmaAreaIndex)
        }

        private fun readPolygon(raw: JsonArray): Polygon? {
            val rings = raw.map { reading ->
                val coordinates = reading as? JsonArray ?: return null
                val points = coordinates.map { coordinate ->
                    val pair = coordinate as? JsonArray ?: return null
                    val x = (pair.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return null
                    val y = (pair.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return null
                    if (x !in -180.0..180.0 || y !in -90.0..90.0) return null
                    Point(x, y)
                }
                if (points.size < 4 || points.first() != points.last()) return null
                Ring(points)
            }
            return rings.firstOrNull()?.let { Polygon(it, rings.drop(1)) }
        }
    }
}
