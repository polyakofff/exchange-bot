package org.example.db

import org.example.model.City
import org.example.model.Currency
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table

object Cities : Table("city") {
    val code = varchar("code", 255)
    val name = varchar("name", 255)
    val bankiRegion = varchar("banki_region", 255)
}

fun ResultRow.toCity() = City(
    code = this[Cities.code],
    name = this[Cities.name],
    bankiRegion = this[Cities.bankiRegion],
)

object Currencies : Table("currency") {
    val code = varchar("code", 255)
    val name = varchar("name", 255)
    val bankiId = integer("banki_id")
}

fun ResultRow.toCurrency() = Currency(
    code = this[Currencies.code],
    name = this[Currencies.name],
    bankiId = this[Currencies.bankiId],
)