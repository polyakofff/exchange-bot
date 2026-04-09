package org.example.db

import org.example.model.Connection
import org.example.model.Station
import org.example.service.KeyConnection

interface StationRepository {
    suspend fun allStations(): List<Station>
    suspend fun getStationByNameAndCity(name: String, city: String): Station
    suspend fun allConnections(): List<Connection>
    suspend fun saveSchema(stations: List<Station>, connections: List<KeyConnection>)
}