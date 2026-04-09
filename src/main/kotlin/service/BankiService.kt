package org.example.service

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.example.model.City
import org.example.model.Currency
import org.example.model.banki.Bank
import org.example.model.banki.BankPage
import org.example.model.Offer
import org.example.model.Operation
import org.example.utils.normalize
import java.time.Duration
import kotlin.time.toJavaInstant

class BankiService {

    private val timeout = Duration.ofSeconds(30)

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(timeout)
        .build()

    // TODO: to coroutine
    fun getOffers(
        city: City,
        currency: Currency,
        operation: Operation,
    ): List<Offer> {
        val setCookie = init(currency.code, city.bankiRegion)

        val banks: MutableList<Bank> = mutableListOf()
        var pageIndex = 1
        while (true) {
            val page = getBanksWithOffices(
                currencyId = currency.bankiId,
                regionUrl = city.bankiRegion,
                page = pageIndex,
                setCookie = setCookie,
            )

            banks += page.list

            if (!page.isNextPage) {
                break
            }
            pageIndex++
        }

        println(banks.size)

        val offers = banks
            .flatMap { bank -> bank.offices.map { bank to it } }
            .map { (bank, office) ->
                Offer(
                    officeName = office.name,
                    bankName = bank.name,
                    lat = office.coordinates.latitude,
                    lon = office.coordinates.longitude,
                    station = office.contactInfo.metroStation?.let { normalize(it).split(",")[0] },
                    buy = office.exchange.buy,
                    sell = office.exchange.sale,
                    refreshDate = office.exchange.refreshDate.toJavaInstant()
                )
            }

        println(offers.size)
        return offers
    }

    private fun init(currency: String, region: String): String? {
        val url = "https://www.banki.ru/products/currency/cash/${currency}/${region}/"

        val req = Request.Builder()
            .url(url)
            .build()

        var setCookie: String? = null

        client.newCall(req).execute().use { res ->
            println("Status: ${res.code}")

            if (res.isSuccessful) {
                val body = res.body.string()
                println(body.take(100))
                return null

            } else if (res.isRedirect) {
                setCookie = res.header("Set-Cookie")

            } else {
                throw Exception("Error: ${res.code}")
            }
        }

        setCookie = setCookie?.substringBefore(";")
        println("Cookie: $setCookie")

        val req2 = Request.Builder()
            .url(url)
            .let {
                if (setCookie != null) {
                    it.addHeader("Cookie", setCookie)
                } else {
                    it
                }
            }
            .build()

        client.newCall(req2).execute().use { res ->
            println("Status: ${res.code}")

            if (res.isSuccessful) {
                val body = res.body.string()
                println(body.take(100))

            } else {
                throw Exception("Error: ${res.code}")
            }
        }

        return setCookie
    }

    private fun getBanksWithOffices(
        currencyId: Int,
        regionUrl: String,
        isExchangeOffices: String = "0",
        sort: String = "buy",
        order: String = "desc",
        page: Int = 1,
        perPage: Int = 10,
        regionId: String = "4", // TODO
        operationType: String = "sale", // TODO
        setCookie: String?,
    ): BankPage {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("www.banki.ru")
            .addPathSegments("products/currencyNodejsApi/getBanksWithOffices/")
            .addQueryParameter("currencyId", currencyId.toString())
            .addQueryParameter("regionUrl", regionUrl)
            .addQueryParameter("isExchangeOffices", isExchangeOffices)
            .addQueryParameter("sortAttribute", sort)
            .addQueryParameter("order", order)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("pagePath", "currencyCashCodeCity")
            .addQueryParameter("isNewDesignOffersExpEnabled", "true")
//        .addQueryParameter("checkedAt", "2023-02-15+16:00:00")
            .addQueryParameter("regionId", regionId)
            .addQueryParameter("perPage", perPage.toString())
            .addQueryParameter("operationType", operationType)
            .build()

        val req = Request.Builder()
            .url(url)
            .addHeader("X-Requested-With", "XMLHttpRequest")
            .let {
                if (setCookie != null) {
                    it.addHeader("Cookie", setCookie)
                } else {
                    it
                }
            }
            .build()

        client.newCall(req).execute().use { res ->
            println("Status: ${res.code}")

            if (res.isSuccessful) {
                val body = res.body.string()
                return parse(body)

            } else {
                throw Exception("Error: ${res.code}")
            }
        }
    }

    private fun parse(banksStr: String): BankPage {
        val config = Json { ignoreUnknownKeys = true }
        return config.decodeFromString<BankPage>(banksStr)
    }
}