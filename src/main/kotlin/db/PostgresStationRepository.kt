package org.example.db

import org.example.model.Connection
import org.example.model.Station
import org.example.service.KeyConnection
import org.example.service.StationKey
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction

class PostgresStationRepository : StationRepository {
    override suspend fun allStations(): List<Station> = suspendTransaction {
        MetroStations.selectAll()
            .map { it.toStation() }
    }

    override suspend fun getStationByNameAndCity(name: String, city: String): Station = suspendTransaction {
        val found = MetroStations.selectAll()
            .where {
                (MetroStations.name eq name) and
                (MetroStations.city eq city)
            }
            .map { it.toStation() }
        if (found.isEmpty()) {
            throw NoSuchElementException("Station $name $city not found.")
        }
        found.first()  // can be multiple lines
    }

    override suspend fun allConnections(): List<Connection> = suspendTransaction {
        StationConnections.selectAll()
            .map { it.toConnection() }
    }

    override suspend fun saveSchema(stations: List<Station>, connections: List<KeyConnection>) = suspendTransaction {
        try {
            val ids = MetroStations.batchInsert(stations) { station ->
                this[MetroStations.name] = station.name
                this[MetroStations.line] = station.line
                this[MetroStations.city] = station.city
                this[MetroStations.latitude] = station.lat.toBigDecimal()
                this[MetroStations.longitude] = station.lon.toBigDecimal()
            }

            val keyToId = stations.zip(ids).associate { (station, result) ->
                StationKey(
                    name = station.name,
                    line = station.line,
                    city = station.city,
                ) to result[MetroStations.id].value
            }

            StationConnections.batchInsert(connections) { connection ->
                this[StationConnections.fromStation] = keyToId[connection.fromKey]!!
                this[StationConnections.toStation] = keyToId[connection.toKey]!!
                this[StationConnections.timeSeconds] = connection.time
            }

            return@suspendTransaction
        } catch (ex: Exception) {
            println("Error while saving schema: ${ex.message}")
        }
    }
}