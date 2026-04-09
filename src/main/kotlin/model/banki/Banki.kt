package org.example.model.banki

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.example.model.Money
import kotlin.time.Instant

@Serializable
data class BankPage(
    val list: List<Bank>,
    val offersCount: Int,
    val isNextPage: Boolean,
)

@Serializable
data class Bank(
    val name: String,
    val code: String,
    val exchange: Exchange,
    @SerialName("exchangeOffices") val offices: List<Office>,
)

@Serializable
data class Office(
    val name: String,
    @SerialName("contactInformation") val contactInfo: ContactInfo,
    val coordinates: Coordinates,
    val exchange: Exchange,
    val commissionComment: String? = null,
)

@Serializable
data class Exchange(
    val buy: Money,
    val sale: Money,
    val refreshDate: Instant,
)

@Serializable
data class ContactInfo(
    val address: String,
    val phone: String,
    val metroStation: String? = null,
)

@Serializable
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
)