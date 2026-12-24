package com.longestpipe.tlp.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceNameTest {
    @Test fun aParkWinsOverThePathYoureOn() {
        val j = """{"category":"highway","type":"footway","name":"",
            "address":{"leisure":"Longford Park","road":"Edge Lane","suburb":"Stretford","city":"Manchester"}}"""
        assertEquals("Longford Park", PlaceName.fromNominatim(j))
    }

    @Test fun aNamedBuildingIsItsOwnName() {
        val j = """{"category":"amenity","type":"library","name":"Chorlton Library",
            "address":{"amenity":"Chorlton Library","road":"Manchester Road","suburb":"Chorlton"}}"""
        assertEquals("Chorlton Library", PlaceName.fromNominatim(j))
    }

    @Test fun onAStreetItIsTheStreet() {
        val j = """{"category":"highway","type":"residential","name":"Beech Road",
            "address":{"road":"Beech Road","suburb":"Chorlton","city":"Manchester"}}"""
        assertEquals("Beech Road", PlaceName.fromNominatim(j))
    }

    @Test fun aHouseNumberBuildingFallsBackToTheRoad() {
        val j = """{"category":"building","type":"house","name":"",
            "address":{"house_number":"12","road":"Wilbraham Road","suburb":"Chorlton"}}"""
        assertEquals("Wilbraham Road", PlaceName.fromNominatim(j))
    }

    @Test fun nothingFoundIsNull() {
        assertNull(PlaceName.fromNominatim("""{"error":"Unable to geocode"}"""))
    }
}
