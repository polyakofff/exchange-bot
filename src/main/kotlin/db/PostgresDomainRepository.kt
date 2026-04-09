package org.example.db

import org.example.model.City
import org.example.model.Currency
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction

class PostgresDomainRepository : DomainRepository {
    override suspend fun allCities(): List<City> = suspendTransaction {
        Cities.selectAll()
            .map { it.toCity() }
    }

    override suspend fun allCurrencies(): List<Currency> = suspendTransaction {
        Currencies.selectAll()
            .map { it.toCurrency() }
    }
}