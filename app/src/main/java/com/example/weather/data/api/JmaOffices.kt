package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.distanceKm

/** A JMA forecast office, which publishes the warnings of one prefecture or region. */
internal data class JmaOffice(
    val code: String,
    val name: String,
    val lat: Double,
    val lon: Double,
)

/** The part of an office's region whose warnings apply to a place. */
internal data class LocalWarningArea(
    val name: String,
    val exactCodes: Set<String>,
    val prefixes: List<String>,
) {
    fun matches(code: String?): Boolean {
        if (code == null) return false
        return code in exactCodes || prefixes.any { code.startsWith(it) }
    }
}

internal fun nearestJmaOffice(location: WeatherLocation): JmaOffice =
    Offices.minBy { distanceKm(location.latitude, location.longitude, it.lat, it.lon) }

/** Only Tokyo is narrowed down, so that the islands and the mainland do not show each other's warnings. */
internal fun localWarningArea(office: JmaOffice, location: WeatherLocation): LocalWarningArea? {
    if (office.code != "130000") return null
    val latitude = location.latitude
    val longitude = location.longitude
    return when {
        latitude < 28.5 && longitude > 140.0 -> LocalWarningArea(
            name = "小笠原諸島",
            exactCodes = setOf("130040"),
            prefixes = listOf("134"),
        )
        latitude < 34.2 -> LocalWarningArea(
            name = "伊豆諸島南部",
            exactCodes = setOf("130030", "130031", "130032"),
            prefixes = listOf("1338"),
        )
        latitude < 35.15 && longitude > 138.7 -> LocalWarningArea(
            name = "伊豆諸島北部",
            exactCodes = setOf("130020", "130021", "130022"),
            prefixes = listOf("1336", "1337"),
        )
        else -> LocalWarningArea(
            name = "東京地方",
            exactCodes = setOf("130010", "130011", "130012", "130013", "130014", "130015"),
            prefixes = listOf("131", "132"),
        )
    }
}

private val Offices = listOf(
    JmaOffice("016000", "石狩・空知・後志地方", 43.0618, 141.3545),
    JmaOffice("020000", "青森県", 40.8244, 140.7400),
    JmaOffice("030000", "岩手県", 39.7036, 141.1527),
    JmaOffice("040000", "宮城県", 38.2682, 140.8694),
    JmaOffice("050000", "秋田県", 39.7186, 140.1024),
    JmaOffice("060000", "山形県", 38.2404, 140.3633),
    JmaOffice("070000", "福島県", 37.7503, 140.4676),
    JmaOffice("080000", "茨城県", 36.3418, 140.4468),
    JmaOffice("090000", "栃木県", 36.5657, 139.8836),
    JmaOffice("100000", "群馬県", 36.3912, 139.0609),
    JmaOffice("110000", "埼玉県", 35.8569, 139.6489),
    JmaOffice("120000", "千葉県", 35.6074, 140.1065),
    JmaOffice("130000", "東京都", 35.6812, 139.7671),
    JmaOffice("140000", "神奈川県", 35.4437, 139.6380),
    JmaOffice("150000", "新潟県", 37.9026, 139.0232),
    JmaOffice("160000", "富山県", 36.6953, 137.2113),
    JmaOffice("170000", "石川県", 36.5947, 136.6256),
    JmaOffice("180000", "福井県", 36.0652, 136.2216),
    JmaOffice("190000", "山梨県", 35.6639, 138.5684),
    JmaOffice("200000", "長野県", 36.6486, 138.1948),
    JmaOffice("210000", "岐阜県", 35.4233, 136.7607),
    JmaOffice("220000", "静岡県", 34.9756, 138.3828),
    JmaOffice("230000", "愛知県", 35.1815, 136.9066),
    JmaOffice("240000", "三重県", 34.7303, 136.5086),
    JmaOffice("250000", "滋賀県", 35.0045, 135.8686),
    JmaOffice("260000", "京都府", 35.0116, 135.7681),
    JmaOffice("270000", "大阪府", 34.6937, 135.5023),
    JmaOffice("280000", "兵庫県", 34.6901, 135.1955),
    JmaOffice("290000", "奈良県", 34.6851, 135.8048),
    JmaOffice("300000", "和歌山県", 34.2260, 135.1675),
    JmaOffice("310000", "鳥取県", 35.5011, 134.2351),
    JmaOffice("320000", "島根県", 35.4723, 133.0505),
    JmaOffice("330000", "岡山県", 34.6618, 133.9350),
    JmaOffice("340000", "広島県", 34.3853, 132.4553),
    JmaOffice("350000", "山口県", 34.1785, 131.4737),
    JmaOffice("360000", "徳島県", 34.0703, 134.5548),
    JmaOffice("370000", "香川県", 34.3401, 134.0434),
    JmaOffice("380000", "愛媛県", 33.8416, 132.7657),
    JmaOffice("390000", "高知県", 33.5597, 133.5311),
    JmaOffice("400000", "福岡県", 33.5902, 130.4017),
    JmaOffice("410000", "佐賀県", 33.2494, 130.2988),
    JmaOffice("420000", "長崎県", 32.7448, 129.8737),
    JmaOffice("430000", "熊本県", 32.8031, 130.7079),
    JmaOffice("440000", "大分県", 33.2382, 131.6126),
    JmaOffice("450000", "宮崎県", 31.9077, 131.4202),
    JmaOffice("460100", "鹿児島県", 31.5966, 130.5571),
    JmaOffice("471000", "沖縄本島地方", 26.2124, 127.6809),
)
