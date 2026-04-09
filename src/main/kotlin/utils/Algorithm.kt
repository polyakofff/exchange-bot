package org.example.utils

import org.example.service.Edge
import java.util.PriorityQueue

/**
 * Dijkstra algorithm
 */
fun dijkstra(graph: Map<Long, List<Edge>>, from: Long): Map<Long, Int> {
    val dist = mutableMapOf<Long, Int>().withDefault { Int.MAX_VALUE }
    val visited = mutableSetOf<Long>()
    val pq = PriorityQueue(compareBy<Pair<Long, Int>> { it.second })

    dist[from] = 0
    pq.add(from to 0)

    while (!pq.isEmpty()) {
        val (node, currentDist) = pq.poll()

        if (node in visited) continue
        visited.add(node)

        for (edge in graph[node].orEmpty()) {
            val newDist = currentDist + edge.time
            if (newDist < dist.getValue(edge.to)) {
                dist[edge.to] = newDist
                pq.add(edge.to to newDist)
            }
        }
    }

    return dist
}