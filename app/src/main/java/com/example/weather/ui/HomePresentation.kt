package com.example.weather.ui

internal object HomePresentation {
    /**
     * Municipality for the header ("渋谷区", "横浜市"). Falls back to finer, then coarser
     * address parts; null when the geocoder returned nothing usable.
     */
    fun placeLabel(locality: String?, subLocality: String?, subAdminArea: String?, adminArea: String?): String? =
        listOf(locality, subLocality, subAdminArea, adminArea)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()

    /** "DE" → 🇩🇪 (two regional indicator symbols). Null for anything that is not a 2-letter code. */
    fun flagEmoji(countryCode: String?): String? {
        val code = countryCode?.trim()?.uppercase() ?: return null
        if (code.length != 2 || code.any { it !in 'A'..'Z' }) return null
        val first = Character.toChars(0x1F1E6 + (code[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (code[1] - 'A'))
        return String(first) + String(second)
    }

}
