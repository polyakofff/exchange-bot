package org.example.service

import org.example.db.StationConnections
import org.example.db.StationRepository
import org.example.model.Station
import org.example.model.yandexmetro.SchemaDto
import org.example.utils.dijkstra
import org.example.utils.distance
import org.example.utils.normalize
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction

data class Edge(
    val to: Long,
    val time: Int,
)

data class Node(
    val nodeId: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val lineId: String,
)

data class Line(
    val lineId: String,
    val name: String,
    val shortName: String,
)

data class Link(
    val nodeId: String,
    val time: Int,
)

data class StationKey(
    val name: String,
    val line: String,
    val city: String,
)

data class KeyConnection(
    val fromKey: StationKey,
    val toKey: StationKey,
    val time: Int,
)

class StationService(
    private val stationRepository: StationRepository,
) {
    private val thresholdDistance = 1000.0
    private var dist: Map<Long, Int> = mutableMapOf()

    suspend fun findNearestStation(lat: Double, lon: Double): Station? {
        val stations = stationRepository.allStations()
        val nearest = stations.minBy { distance(lat, lon, it.lat, it.lon) }
        return if (distance(lat, lon, nearest.lat, nearest.lon) < thresholdDistance) {
            nearest
        } else {
            null
        }
    }

    suspend fun getStationByNameAndCity(name: String, city: String): Station {
        return stationRepository.getStationByNameAndCity(name, city)
    }

    suspend fun calcTimeFromStation(fromStation: Station) {
        val graph = loadGraph()
        dist = dijkstra(graph, fromStation.id)
    }

    fun getTimeToStation(toStation: Station): Int? {
        return dist[toStation.id]
    }

    private suspend fun loadGraph(): Map<Long, List<Edge>> = suspendTransaction {
        StationConnections.selectAll()
            .groupBy { it[StationConnections.fromStation].value }
            .mapValues { (_, rows) ->
                rows.map {
                    Edge(
                        to = it[StationConnections.toStation].value,
                        time = it[StationConnections.timeSeconds]
                    )
                }
            }
    }

    suspend fun saveSchema(schema: SchemaDto, city: String) {
        val lines = schema.schemeData.lines
            .map { line ->
                line.id to Line(
                    lineId = line.id,
                    name = line.service.attributes.name,
                    shortName = line.service.attributes.shortName,
                )
            }
            .toMap()

        val nodes = schema.schemeData.stations
            .flatMap { station ->
                station.stops.map { stop ->
                    stop.nodeId to Node(
                        nodeId = stop.nodeId,
                        name = normalize(station.name),
                        lat = station.coordinates[1],
                        lon = station.coordinates[0],
                        lineId = stop.lineId,
                    )
                }
            }
            .toMap()

        val graph = schema.schemeData.links
            .filter {
                if (it.fromNodeId !in nodes) {
                    println("Unknown node: ${it.fromNodeId}")
                    return@filter false
                }
                if (it.toNodeId !in nodes) {
                    println("Unknown node: ${it.toNodeId}")
                    return@filter false
                }
                true
            }
            .groupBy { it.fromNodeId }
            .mapValues { (_, rows) ->
                rows.map {
                    Link(
                        nodeId = it.toNodeId,
                        time = it.time,
                    )
                }
            }

        graph.entries.sortedBy { nodes[it.key]!!.lineId }
            .forEach { (nodeId, links) ->
                val v = nodes[nodeId]!!
                println("Станция: ${v.name}, ветка: ${lines[v.lineId]!!.shortName}, связана с: ${links.map { 
                    val u = nodes[it.nodeId]!!
                    "Станция: ${u.name}, ветка: ${lines[u.lineId]!!.shortName}"
                }}")
            }

        println("Ветки    : ${graph.keys.map { lines[nodes[it]!!.lineId]!!.shortName }.distinct()}")
        println("Все ветки: ${lines.values.map { it.shortName }}")

        val stations = nodes.values
            .map {
                Station(
                    id = -1,
                    name = it.name,
                    line = lines[it.lineId]!!.shortName,
                    city = city,
                    lat = it.lat,
                    lon = it.lon
                )
            }
            .distinctBy { StationKey(it.name, it.line, it.city) }  // in case of D3

        val connections = graph.flatMap { (nodeId, links) ->
            val v = nodes[nodeId]!!
            links.map { link ->
                val u = nodes[link.nodeId]!!
                KeyConnection(
                    fromKey = StationKey(v.name, lines[v.lineId]!!.shortName, city),
                    toKey = StationKey(u.name, lines[u.lineId]!!.shortName, city),
                    time = link.time,
                )
            }
        }
            .distinct()

        stationRepository.saveSchema(stations, connections)
    }
}