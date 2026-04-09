package org.example.utils

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Calculate distance between 2 geographical points (in meters)
 * Haversine formula (https://en.wikipedia.org/wiki/Haversine_formula)
 */
fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0

    val lat1Rad = Math.toRadians(lat1)
    val lon1Rad = Math.toRadians(lon1)
    val lat2Rad = Math.toRadians(lat2)
    val lon2Rad = Math.toRadians(lon2)

    val dLat = lat2Rad - lat1Rad
    val dLon = lon2Rad - lon1Rad

    val a = sin(dLat / 2).pow(2.0) +
            cos(lat1Rad) * cos(lat2Rad) * sin(dLon / 2).pow(2.0)

    return r * 2 * asin(sqrt(a))
}

/**
 * Calculate time to cover distance with velocity (in seconds)
 */
fun time(distance: Double, velocity: Double = 1.67): Double {
    return distance / velocity
}

/**
 * Calculate offer rank by rubles gotten and time spent if trade is rublesPerSecond
 */
fun getRankByRateAndTime(rubles: Double, time: Double, rublesPerSecond: Double): Double {
    return rubles - time * rublesPerSecond
}
