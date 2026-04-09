package org.example.service

import org.example.model.City
import org.example.model.Coords
import org.example.utils.distance
import org.example.model.Offer
import org.example.model.Operation
import org.example.model.Station
import org.example.utils.getRankByRateAndTime
import org.example.utils.time
import java.math.BigDecimal
import kotlin.math.min

enum class RankBy {
    RATE, DISTANCE, TIME, RATE_TIME
}

class OfferRanker(
    private val stationService: StationService,
) {

    suspend fun rank(
        offers: List<Offer>,
        coords: Coords?,
        station: Station?,
        city: City,
        operation: Operation,
        amount: BigDecimal = BigDecimal.ONE,
        rankBy: RankBy = RankBy.RATE_TIME,
        coef: Double = 0.0
    ): List<Offer> {
        val offersCalculated = calculateOffers(offers, coords, station, city)
        return when (rankBy) {
            RankBy.RATE -> rankByRate(offers = offersCalculated, operation = operation)
            RankBy.DISTANCE -> rankByDistance(offers = offersCalculated)
            RankBy.TIME -> rankByTime(offers = offersCalculated)
            RankBy.RATE_TIME -> rankByRateAndTime(
                offers = offersCalculated,
                operation = operation,
                amount = amount,
                coef = coef
            )
        }
    }

    private fun rankByRate(
        offers: List<Offer>,
        operation: Operation,
    ): List<Offer> {
        println(offers.take(10))
        val result = when (operation) {
            Operation.BUY -> offers.sortedWith(compareByDescending<Offer> { it.buy }.thenBy { it.time })
            Operation.SELL -> offers.sortedWith(compareBy<Offer> { it.sell }.thenBy { it.time })
        }
        println(result.take(10))
        return result
    }

    private fun rankByDistance(
        offers: List<Offer>,
    ): List<Offer> {
        return offers.sortedBy { it.distance }
    }

    private fun rankByTime(
        offers: List<Offer>,
    ): List<Offer> {
        return offers.sortedBy { it.time }
    }

    private fun rankByRateAndTime(
        offers: List<Offer>,
        operation: Operation,
        amount: BigDecimal,
        coef: Double,
    ): List<Offer> {
        return offers.sortedByDescending {
            val plusRubles = when (operation) {
                Operation.BUY -> amount.multiply(it.buy).toDouble()
                Operation.SELL -> amount.multiply(it.sell).negate().toDouble()
            }
            getRankByRateAndTime(rubles = plusRubles, time = it.time, rublesPerSecond = coef)
        }
    }

    private suspend fun calculateOffers(
        offers: List<Offer>,
        coords: Coords?,
        station: Station?,
        city: City,
    ): List<Offer> {
        val (lat, lon) = coords?.let { it.lat to it.lon } ?: (station!!.lat to station.lon)
        val userStation = station ?: run { stationService.findNearestStation(lat, lon) }
        println("User station: $userStation")

        val timeUserToStation = userStation?.let { st ->
            stationService.calcTimeFromStation(st)
            val distToStation = coords?.let { distance(it.lat, it.lon, st.lat, st.lon) } ?: 0.0
            time(distToStation)
        }

        return offers.onEach {
            val dist = distance(lat, lon, it.lat, it.lon)
            val timeUserToOffer = time(dist)

            val time = if (userStation != null && it.station != null) {  // time between stations
                val offerStation = try {
                    stationService.getStationByNameAndCity(it.station, city.code)
                } catch (ex: NoSuchElementException) {
                    println(ex.message)
                    println("Finding nearest...")
                    stationService.findNearestStation(it.lat, it.lon)!!
                }

                val timeStationToStation = stationService.getTimeToStation(offerStation)
                if (timeStationToStation == null) {  // time between coords
                    println("Can not reach station $offerStation from $userStation")
                    timeUserToOffer
                } else {
                    it.metroTime = timeStationToStation

                    val distStationToOffer = distance(offerStation.lat, offerStation.lon, it.lat, it.lon)
                    val timeStationToOffer = time(distStationToOffer)

                    min(timeUserToStation!! + timeStationToStation + timeStationToOffer, timeUserToOffer)
                }
            } else {  // time between coords
                timeUserToOffer
            }
            it.distance = dist
            it.time = time
        }
    }
}