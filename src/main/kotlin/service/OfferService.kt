package org.example.service

import org.example.model.City
import org.example.model.Coords
import org.example.model.Currency
import org.example.model.Offer
import org.example.model.OfferKey
import org.example.model.Operation
import org.example.model.Station
import java.math.BigDecimal

class OfferService(
    private val bankiService: BankiService,
    private val offerRanker: OfferRanker,
) {

    suspend fun getOffers(
        city: City,
        currency: Currency,
        operation: Operation,
        amount: BigDecimal = BigDecimal.ONE,
        coords: Coords?,
        station: Station?,
        rankBy: RankBy,
        coef: Double,
    ): List<Offer> {
        val offers = bankiService.getOffers(
            city = city,
            currency = currency,
            operation = operation,
        )
        return offerRanker.rank(
            offers = offers,
            coords = coords,
            station = station,
            city = city,
            operation = operation,
            amount = amount,
            rankBy = rankBy,
            coef = coef,
        )
    }

    fun getTopOffersIncluding(
        offers: List<Offer>,
        offersToInclude: Set<OfferKey>,
        offersCount: Int,
        offersByBank: Int = 2,
    ): List<Offer> {
        val result = mutableListOf<Offer>()
        val count = mutableMapOf<String, Int>()
        for (offer in offers) {
            val value = count.getOrDefault(offer.bankName, 0)
            if (offer.key() in offersToInclude) {
                result.add(offer)
            } else if (value < offersByBank && result.size < offersCount) {
                result.add(offer)
            }
            count[offer.bankName] = value + 1
        }
        return result
    }
}