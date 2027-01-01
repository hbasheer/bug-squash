package com.bugsquash

import java.io.DataInputStream

private const val TOP_LAT = 75f
private const val LAT_SPAN = 123f

data class City(val name: String, val lon: Float, val lat: Float, val big: Boolean = false) {
    val x: Float get() = projectX(lon)
    val y: Float get() = projectY(lat)
}

fun projectX(lon: Float) = (lon + 180f) / 360f * FIELD_W
fun projectY(lat: Float) = (TOP_LAT - lat) / LAT_SPAN * FIELD_H

val CITIES = listOf(
    City("Anchorage", -150f, 61f),
    City("Vancouver", -123f, 49f),
    City("New York", -74f, 40.7f, big = true),
    City("Los Angeles", -118.2f, 34f),
    City("Mexico City", -99f, 19.4f),
    City("Miami", -80.2f, 25.8f),
    City("Honolulu", -158f, 21.3f),
    City("Bogotá", -74f, 4.6f),
    City("Lima", -77f, -12f),
    City("São Paulo", -46.6f, -23.5f, big = true),
    City("Santiago", -70.6f, -33.4f),
    City("Reykjavik", -21.9f, 64.1f),
    City("London", -0.1f, 51.5f, big = true),
    City("Lisbon", -9.1f, 38.7f),
    City("Lagos", 3.4f, 6.5f),
    City("Cairo", 31.2f, 30f),
    City("Kinshasa", 15.3f, -4.3f),
    City("Nairobi", 36.8f, -1.3f),
    City("Cape Town", 18.4f, -33.9f),
    City("Moscow", 37.6f, 55.7f),
    City("Dubai", 55.3f, 25.2f, big = true),
    City("Mumbai", 72.9f, 19f),
    City("Novosibirsk", 82.9f, 55f),
    City("Beijing", 116.4f, 39.9f, big = true),
    City("Singapore", 103.8f, 1.3f),
    City("Manila", 121f, 14.6f),
    City("Tokyo", 139.7f, 35.7f, big = true),
    City("Yakutsk", 129.7f, 62f),
    City("Perth", 115.9f, -31.9f),
    City("Sydney", 151.2f, -33.9f),
    City("Auckland", 174.8f, -36.8f),
)

class CountryShape(val iso: String, val ring: FloatArray)

val COUNTRIES: List<CountryShape> by lazy {
    val stream = CountryShape::class.java.getResourceAsStream("/countries.bin")
        ?: error("countries.bin is missing from the core module resources")
    DataInputStream(stream.buffered()).use { input ->
        List(input.readInt()) {
            val iso = ByteArray(3).also(input::readFully).toString(Charsets.US_ASCII).trim()
            val ring = FloatArray(input.readUnsignedShort() * 2)
            for (i in ring.indices step 2) {
                ring[i] = projectX(input.readShort() / 10f)
                ring[i + 1] = projectY(input.readShort() / 10f)
            }
            CountryShape(iso, ring)
        }
    }
}
