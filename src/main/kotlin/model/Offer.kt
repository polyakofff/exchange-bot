package org.example.model

import java.time.Instant

data class OfferKey(
    val officeName: String,
    val bankName: String,
)

data class Offer(
    val officeName: String,
    val bankName: String,
    val lat: Double,
    val lon: Double,
    val station: String?,
    val buy: Money,
    val sell: Money,
    val refreshDate: Instant,
    var distance: Double = -1.0,
    var time: Double = -1.0,
    var metroTime: Int? = null,
) {
    fun key(): OfferKey {
        return OfferKey(officeName = officeName, bankName = bankName)
    }
}

infix fun List<Offer>.equalsIgnoringRefreshDate(other: List<Offer>): Boolean {
    if (this.size != other.size) return false

    return this.zip(other).all { (a, b) ->
        a.officeName == b.officeName &&
        a.bankName == b.bankName &&
        a.lat == b.lat &&
        a.lon == b.lon &&
        a.station == b.station &&
        a.buy == b.buy &&
        a.sell == b.sell
    }
}