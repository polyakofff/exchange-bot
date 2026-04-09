package org.example.db

import org.example.model.City
import org.example.model.Currency

interface DomainRepository {
    suspend fun allCities(): List<City>
    suspend fun allCurrencies(): List<Currency>
}