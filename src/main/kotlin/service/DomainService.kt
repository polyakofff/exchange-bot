package org.example.service

import org.example.db.DomainRepository
import org.example.model.City
import org.example.model.Currency

class DomainService(
    private val domainRepository: DomainRepository,
) {
    private var cities: List<City> = emptyList()
    private var currencies: List<Currency> = emptyList()

    suspend fun init() {
        cities = domainRepository.allCities()
        currencies = domainRepository.allCurrencies()
    }

    fun getAvailableCities(): List<City> {
        return cities
    }

    fun getAvailableCurrencies(): List<Currency> {
        return currencies
    }

    fun getCityByCode(code: String): City? {
        return cities.find { it.code == code }
    }

    fun getCurrencyByCode(code: String): Currency? {
        return currencies.find { it.code == code }
    }
}