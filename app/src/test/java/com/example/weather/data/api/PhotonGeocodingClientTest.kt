package com.example.weather.data.api

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotonGeocodingClientTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun keepsSettlementsAndDropsPointsOfInterest() {
        val body = """
            {"type":"FeatureCollection","features":[
              {"geometry":{"type":"Point","coordinates":[8.6937,49.4093]},
               "properties":{"name":"Heidelberg","country":"Germany","countrycode":"DE","state":"Baden-Württemberg","osm_key":"place","osm_value":"city","type":"city"}},
              {"geometry":{"type":"Point","coordinates":[8.69,49.41]},
               "properties":{"name":"Hiderberg Bakery","countrycode":"DE","osm_key":"shop","osm_value":"bakery"}},
              {"geometry":{"type":"Point","coordinates":[28.3592,-26.5017]},
               "properties":{"name":"Heidelberg","countrycode":"ZA","state":"Gauteng","osm_key":"place","osm_value":"town"}}
            ]}
        """.trimIndent()

        val places = parsePhotonPlaces(json, body)

        assertEquals(listOf("DE", "ZA"), places.map { it.countryCode })
        assertEquals(49.4093, places.first().latitude)
        assertEquals(8.6937, places.first().longitude)
        assertEquals("Heidelberg", places.first().searchName)
        assertEquals("Baden-Württemberg", places.first().adminArea)
    }
}
