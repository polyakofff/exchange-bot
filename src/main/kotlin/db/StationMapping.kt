package org.example.db

import org.example.model.Connection
import org.example.model.Station
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable

object MetroStations : LongIdTable("metro_station") {
    val name = varchar("name", 255)
    val line = varchar("line", 255)
    val city = varchar("city", 255)
    val latitude = decimal("latitude", 9, 6)
    val longitude = decimal("longitude", 9, 6)

    init {
        uniqueIndex(city, line, name)
    }
}

fun ResultRow.toStation() = Station(
    id = this[MetroStations.id].value,
    name = this[MetroStations.name],
    line = this[MetroStations.line],
    city = this[MetroStations.city],
    lat = this[MetroStations.latitude].toDouble(),
    lon = this[MetroStations.longitude].toDouble(),
)

object StationConnections : LongIdTable("station_connection") {
    val fromStation = reference("from_station_id", MetroStations)
    val toStation = reference("to_station_id", MetroStations)
    val timeSeconds = integer("time_seconds")
}

fun ResultRow.toConnection() = Connection(
    fromStation = this[StationConnections.fromStation].value,
    toStation = this[StationConnections.toStation].value,
    timeSeconds = this[StationConnections.timeSeconds],
)
