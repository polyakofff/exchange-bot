package org.example.service

import kotlinx.coroutines.runBlocking
import org.example.FeatureFlags
import org.example.model.City
import org.example.model.Coords
import org.example.model.Currency
import org.example.model.Offer
import org.example.model.Operation
import org.example.model.Station
import java.math.BigDecimal
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

typealias Key = Triple<City, Currency, Operation>

data class Subscription(
    val chatId: Long,
    val city: City,
    val currency: Currency,
    val operation: Operation,
    val amount: BigDecimal,
    val coords: Coords?,
    val station: Station?,
    var rankBy: RankBy,
    var coef: Double,
    val callback: (List<Offer>) -> Unit
)

class RatesManager(
    private val bankiService: BankiService,
    private val offerRanker: OfferRanker,
) {
    private val initialDelaySeconds = 60L
    private val intervalSeconds = 3 * 60L

    private val scheduler: ScheduledExecutorService = Executors.newScheduledThreadPool(4)
    private val futureRef = AtomicReference<ScheduledFuture<*>>()
    private val subscriptions: MutableMap<Long, Subscription> = mutableMapOf()

    fun start() {
        val f = scheduler.scheduleAtFixedRate(
            {
                runBlocking {
                    update()
                }
            }, initialDelaySeconds, intervalSeconds, TimeUnit.SECONDS
        )
        futureRef.set(f)
    }

    fun stop() {
        futureRef.get().cancel(true)
        scheduler.shutdownNow()
    }

    private suspend fun update() {
        if (!FeatureFlags.updateEnabled.get()) {
            println("update not enabled")
            return
        }

        println("update...")

        val keys = HashSet<Key>()
        subscriptions.forEach { (_, sub) ->
            keys.add(Key(sub.city, sub.currency, sub.operation))
        }

        val offersByKey = mutableMapOf<Key, List<Offer>>()
        keys.forEach { key ->
            val (city, currency, operation) = key
            offersByKey[key] = bankiService.getOffers(
                city = city,
                currency = currency,
                operation = operation
            )
        }

        subscriptions.forEach { (_, sub) ->
            val key = Key(sub.city, sub.currency, sub.operation)
            val offers = offersByKey[key] ?: throw Exception("Not found")
            val rankedOffers = offerRanker.rank(
                offers = offers,
                coords = sub.coords,
                station = sub.station,
                city = sub.city,
                operation = sub.operation,
                amount = sub.amount,
                rankBy = sub.rankBy,
                coef = sub.coef,
            )
            sub.callback(rankedOffers)
        }

        println("updated successfully")
    }

    fun subscribe(
        chatId: Long,
        city: City,
        currency: Currency,
        operation: Operation,
        amount: BigDecimal,
        coords: Coords?,
        station: Station?,
        rankBy: RankBy,
        coef: Double,
        callback: (List<Offer>) -> Unit
    ) {
        subscriptions[chatId] = Subscription(
            chatId = chatId,
            city = city,
            currency = currency,
            operation = operation,
            amount = amount,
            coords = coords,
            station = station,
            rankBy = rankBy,
            coef = coef,
            callback = callback,
        )
    }

    fun updateSubscription(
        chatId: Long,
        rankBy: RankBy? = null,
        coef: Double? = null,
    ) {
        val sub = subscriptions[chatId]!!
        subscriptions[chatId] = Subscription(
            chatId = chatId,
            city = sub.city,
            currency = sub.currency,
            operation = sub.operation,
            amount = sub.amount,
            coords = sub.coords,
            station = sub.station,
            rankBy = rankBy ?: sub.rankBy,
            coef = coef ?: sub.coef,
            callback = sub.callback,
        )
    }

    fun unsubscribe(chatId: Long) {
        subscriptions.remove(chatId)
    }
}