package org.example.model

data class Station(
    val id: Long,
    val name: String,
    val line: String,
    val city: String,
    val lat: Double,
    val lon: Double,
)

data class Connection(
    val fromStation: Long,
    val toStation: Long,
    val timeSeconds: Int,
)