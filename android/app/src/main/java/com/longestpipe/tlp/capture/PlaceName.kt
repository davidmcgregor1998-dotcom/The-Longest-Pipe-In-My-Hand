package com.longestpipe.tlp.capture

import org.json.JSONObject

/**
 * Picks a voice memo's name from an OpenStreetMap (Nominatim) reverse lookup: the named place you're in
 * (park, library, museum, stadium, pub, station…) before the street, then the district or town.
 */
object PlaceName {
    // Named things worth calling a recording after, in the order they win.
    private val PLACES = listOf("amenity", "leisure", "tourism", "historic", "building", "shop", "craft", "office",
        "railway", "aeroway", "man_made", "club", "emergency")
    private val AREAS = listOf("road", "pedestrian", "footway", "path", "square", "neighbourhood", "suburb",
        "quarter", "village", "town", "city")

    fun fromNominatim(json: String): String? {
        val o = JSONObject(json)
        if (o.has("error")) return null
        val a = o.optJSONObject("address") ?: JSONObject()
        val name = o.optString("name").trim()
        val category = o.optString("category", o.optString("class"))
        // the object itself, when it's a named place rather than a road or a boundary
        if (name.isNotEmpty() && category !in setOf("highway", "boundary", "place", "landuse")) return name
        PLACES.firstNotNullOfOrNull { k -> a.optString(k).trim().takeIf { it.isNotEmpty() } }?.let { return it }
        if (name.isNotEmpty() && category == "highway") return name
        return AREAS.firstNotNullOfOrNull { k -> a.optString(k).trim().takeIf { it.isNotEmpty() } }
    }
}
